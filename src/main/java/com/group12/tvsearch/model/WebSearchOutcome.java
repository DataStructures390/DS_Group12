package com.group12.tvsearch.model;

import java.util.List;

/** Web search results plus an honest, user-facing reason when the provider could not be used. */
public record WebSearchOutcome(List<SearchResult> results, String problem, int requests, boolean cacheHit) {
    public WebSearchOutcome(List<SearchResult> results, String problem) { this(results, problem, 0, false); }
    public WebSearchOutcome {
        results = List.copyOf(results);
    }

    public static WebSearchOutcome ok(List<SearchResult> results) {
        return new WebSearchOutcome(results, null);
    }

    public static WebSearchOutcome failed(String problem) {
        return new WebSearchOutcome(List.of(), problem);
    }

    public boolean failed() {
        return problem != null;
    }
}
