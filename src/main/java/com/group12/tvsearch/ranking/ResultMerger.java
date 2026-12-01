package com.group12.tvsearch.ranking;

import com.group12.tvsearch.model.SearchResult;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.net.URI;
import java.util.Locale;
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
            String url = canonicalUrl(candidate.url());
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
