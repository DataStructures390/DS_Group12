package com.group12.tvsearch.fallback;

import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.ranking.ResultMerger;
import java.net.URI;
import java.util.*;
import static com.group12.tvsearch.fallback.FallbackTypes.*;

/** One deterministic media-oriented query; no second AI call or identity inference. */
final class BroadenScope {
    static final String SUFFIX = " 動畫 電影 影視作品";
    static final int MAX_RESULTS = 5;
    private BroadenScope() {}

    static Optional<String> query(String original) {
        String term = original + SUFFIX;
        return term.length() <= FallbackPolicy.MAX_QUERY_CHARS ? Optional.of(term) : Optional.empty();
    }

    static List<Extension> collect(List<SearchResult> raw, int limit) {
        var scope = new ScopeFilter();
        var found = new LinkedHashMap<String, Extension>();
        for (SearchResult row : raw.stream().limit(50).toList()) {
            if (!safe(row)) continue;
            var reason = scope.evaluate(row).reason();
            // A known product or game page is not an "other audiovisual work".
            if (Set.of(ScopeFilter.Reason.GAME_LABEL, ScopeFilter.Reason.SUMMARY_GAME,
                    ScopeFilter.Reason.PRODUCT_LABEL, ScopeFilter.Reason.SUMMARY_PRODUCT).contains(reason)) continue;
            MediaType type = switch (reason) {
                case ANIMATION_LABEL, SUMMARY_ANIMATION -> MediaType.ANIMATION;
                case MOVIE_LABEL, SUMMARY_MOVIE -> MediaType.MOVIE;
                case VARIETY_LABEL, SUMMARY_VARIETY -> MediaType.VARIETY;
                case REALITY_LABEL, SUMMARY_REALITY -> MediaType.REALITY;
                default -> MediaType.OTHER;
            };
            String url = ResultMerger.canonicalUrl(row.url());
            var next = new Extension(row.title(), url, Objects.toString(row.snippet(), ""), type,
                    Objects.toString(row.source(), ""));
            var previous = found.get(url);
            if (previous == null || previous.mediaType() == MediaType.OTHER && type != MediaType.OTHER)
                found.put(url, next);
        }
        return found.values().stream().limit(Math.min(MAX_RESULTS, limit)).toList();
    }

    private static boolean safe(SearchResult row) {
        if (row == null || row.title() == null || row.title().isBlank() || row.url() == null) return false;
        try {
            var url = URI.create(row.url().trim());
            return url.getHost() != null && url.getRawUserInfo() == null
                    && ("https".equalsIgnoreCase(url.getScheme()) || "http".equalsIgnoreCase(url.getScheme()));
        } catch (IllegalArgumentException e) { return false; }
    }
}
