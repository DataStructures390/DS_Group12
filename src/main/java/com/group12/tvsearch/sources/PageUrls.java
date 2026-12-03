package com.group12.tvsearch.sources;

import com.group12.tvsearch.ranking.ResultMerger;
import java.net.URI;
import java.util.*;

/** Only URL syntax/host checks; never resolves DNS or contacts a target site. */
final class PageUrls {
    static final int MAX_LINKS = 20;
    static Optional<String> normalize(String value) {
        try {
            var uri = URI.create(value.trim());
            if (uri.getHost() == null || uri.getRawUserInfo() != null
                    || !("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())))
                return Optional.empty();
            return Optional.of(ResultMerger.canonicalUrl(value));
        } catch (RuntimeException e) { return Optional.empty(); }
    }
    static List<String> children(String root, List<String> urls, int limit) {
        var result = new LinkedHashSet<String>();
        String host = URI.create(root).getHost();
        for (String raw : urls) {
            var normalized = normalize(raw);
            if (normalized.isEmpty()) continue;
            String url = normalized.get();
            if (URI.create(url).getHost().equalsIgnoreCase(host) && !url.equals(root)) result.add(url);
            if (result.size() >= Math.min(MAX_LINKS, limit)) break;
        }
        return List.copyOf(result);
    }
}
