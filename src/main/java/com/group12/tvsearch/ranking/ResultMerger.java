package com.group12.tvsearch.ranking;

import com.group12.tvsearch.model.SearchResult;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.net.URI;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Component;

/** Highest weighted score wins; ties and URL positions retain first occurrence order. */
@Component
public class ResultMerger {
    public List<SearchResult> deduplicate(List<SearchResult> candidates) {
        var seen = new HashSet<String>();
        var positions = new HashMap<String, Integer>();
        var unique = new ArrayList<SearchResult>();
        var ranking = new RankingAlgorithm();
        for (SearchResult candidate : candidates) {
            String url = articleKey(candidate.url());
            if (seen.add(url)) {
                positions.put(url, unique.size());
                unique.add(candidate);
            } else {
                int position = positions.get(url);
                if (ranking.score(candidate) > ranking.score(unique.get(position))) unique.set(position, candidate);
            }
        }
        return unique;
    }

    // Identity only. Keep the winning result's original, navigable URL.
    public static String articleKey(String url) {
        String canonical = canonicalUrl(url);
        try {
            URI uri = URI.create(canonical);
            if (!List.of("zh.wikipedia.org","zh.m.wikipedia.org").contains(Objects.toString(uri.getHost(),""))
                    || uri.getUserInfo() != null || uri.getPort() != -1) return canonical;
            String path = uri.getPath();
            if (!path.matches("(?i)/(wiki|zh(?:-hant|-hans|-cn|-tw|-hk|-mo|-my|-sg)?)/.+")) return canonical;
            if (uri.getRawQuery() != null && !uri.getRawQuery().matches("(?i)variant=zh-(?:hant|hans|cn|tw|hk|mo|my|sg)"))
                return canonical; // Keep specific revisions and other query parameters distinct.
            String article = path.substring(path.indexOf('/',1)+1).replace(' ','_');
            return "zh-wiki:" + ChineseTitles.simplify(article);
        } catch (IllegalArgumentException e) {
            return canonical;
        }
    }

    private static final class ChineseTitles {
        private static final com.ibm.icu.text.Transliterator TO_SIMPLIFIED =
            com.ibm.icu.text.Transliterator.getInstance("Traditional-Simplified");
        static synchronized String simplify(String title) {
            return TO_SIMPLIFIED.transliterate(title);
        }
    }

    public static String canonicalUrl(String url) {
        String trimmed = url.trim();
        try {
            URI uri = URI.create(trimmed).normalize();
            if (!uri.isAbsolute() || uri.getHost() == null) return trimmed;
            String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https")) return trimmed;
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            int port = uri.getPort();
            String authority = (uri.getRawUserInfo() == null ? "" : uri.getRawUserInfo() + "@") + host;
            if (port != -1 && !(scheme.equals("http") && port == 80)
                    && !(scheme.equals("https") && port == 443)) authority += ":" + port;
            String path = uri.getRawPath();
            if (path == null || path.isEmpty()) path = "/";
            return scheme + "://" + authority + path
                    + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
        } catch (IllegalArgumentException e) {
            return trimmed;
        }
    }
}
