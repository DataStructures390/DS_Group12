package com.group12.tvsearch.service;

import com.group12.tvsearch.ai.FallbackSearchCache;
import com.group12.tvsearch.model.ScoredSearchResult;
import com.group12.tvsearch.model.SiteRanking;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** On-demand only; same-query concurrent calls share a bounded TTL load, including NoOp results. */
@Service
public final class SiteRankingService {
    private final SearchService search;
    private final SiteRankingSource source;
    private final FallbackSearchCache<String,List<SiteRanking>> cache;

    public SiteRankingService(SearchService search, SiteRankingSource source,
            @Value("${search.page.cache-seconds:300}") int seconds,
            @Value("${search.page.cache-capacity:256}") int capacity) {
        this.search=search; this.source=source;
        cache=new FallbackSearchCache<>(Duration.ofSeconds(seconds),capacity,Clock.systemUTC());
    }

    public List<SiteRanking> rankSites(String query) {
        String normalized=query == null ? "" : query.strip();
        if (normalized.isEmpty() || normalized.length()>DefaultSearchService.MAX_QUERY_LENGTH) return List.of();
        return cache.get(normalized, () -> {
            var response=search.search(normalized,DefaultSearchService.MAX_LIMIT);
            var top=response.results().stream().limit(3).map(ScoredSearchResult::result).toList();
            return List.copyOf(source.rankSites(normalized,top));
        }, value -> true).value();
    }
}
