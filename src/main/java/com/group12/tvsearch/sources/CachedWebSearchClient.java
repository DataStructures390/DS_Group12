package com.group12.tvsearch.sources;

import com.group12.tvsearch.ai.FallbackSearchCache;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.query.QueryProcessor;
import java.time.*;
import java.util.List;

/** Cache the full candidate pool, never category-filtered results or raw provider bodies. */
public final class CachedWebSearchClient implements WebSearchClient {
    private record Key(String query, int limit) {}
    private final WebSearchClient delegate;
    private final FallbackSearchCache<Key,WebSearchOutcome> cache;
    private final QueryProcessor processor=new QueryProcessor();
    public CachedWebSearchClient(WebSearchClient delegate, Duration ttl, int capacity, Clock clock) {
        this.delegate=delegate; cache=new FallbackSearchCache<>(ttl,capacity,clock);
    }
    public List<SearchResult> search(String q,int limit) { return searchOutcome(q,limit).results(); }
    public WebSearchOutcome searchOutcome(String q,int limit) {
        var loaded=cache.get(new Key(processor.normalize(q),limit),
            () -> delegate.searchOutcome(processor.normalize(q),limit), o -> !o.failed());
        var outcome=loaded.value();
        return loaded.hit() ? new WebSearchOutcome(outcome.results(),outcome.problem(),0,true) : outcome;
    }
    public String resultNotice() { return delegate.resultNotice(); }
    public String emptyNotice() { return delegate.emptyNotice(); }
    public String connectionNotice() { return delegate.connectionNotice(); }
    public List<String> sampleQueries() { return delegate.sampleQueries(); }
}
