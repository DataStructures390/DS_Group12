package com.group12.tvsearch.model;
/** This invocation's actual service requests, separate from the engine's logical lookups. */
public record SearchDiagnostics(int webRequests, int aiRequests, int tmdbRequests,
        int cacheHits, boolean snapshotHit, int logicalSearches) {
    public static SearchDiagnostics empty() { return new SearchDiagnostics(0,0,0,0,false,0); }
}
