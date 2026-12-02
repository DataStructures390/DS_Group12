package com.group12.tvsearch.sources;

import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.model.WebSearchOutcome;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** Tavily Web Search adapter. Tavily allows at most 20 results per request; one request per search call. */
public final class TavilyWebSearchClient implements WebSearchClient {
    static final int MAX_COUNT = 20;
    private final TavilyTransport transport;
    private final TavilyResultMapper mapper;
    private final String sourceLabel;
    private final String notice;
    private final List<String> sampleQueries;
    private final Supplier<String> connectionNotice;

    public TavilyWebSearchClient(TavilyTransport transport, TavilyResultMapper mapper,
                                String sourceLabel, String notice, List<String> sampleQueries) {
        this(transport, mapper, sourceLabel, notice, sampleQueries, () -> "尚未接上即時網頁搜尋。");
    }

    public TavilyWebSearchClient(TavilyTransport transport, TavilyResultMapper mapper,
                                String sourceLabel, String notice, List<String> sampleQueries,
                                Supplier<String> connectionNotice) {
        this.transport = transport;
        this.mapper = mapper;
        this.sourceLabel = sourceLabel;
        this.notice = notice;
        this.sampleQueries = List.copyOf(sampleQueries);
        this.connectionNotice = connectionNotice;
    }

    @Override
    public List<SearchResult> search(String normalizedQuery, int limit) {
        return searchOutcome(normalizedQuery, limit).results();
    }

    @Override
    public WebSearchOutcome searchOutcome(String normalizedQuery, int limit) {
        int count = Math.max(1, Math.min(MAX_COUNT, limit));
        Optional<String> body;
        var requests = new java.util.concurrent.atomic.AtomicInteger();
        try {
            body = transport.fetchMeasured(normalizedQuery, count, requests::addAndGet);
        } catch (TavilySearchException e) {
            return new WebSearchOutcome(List.of(), e.getMessage(), requests.get(), false);
        } catch (RuntimeException e) {
            return new WebSearchOutcome(List.of(), "網頁搜尋暫時無法使用。", requests.get(), false);
        }
        if (body.isEmpty()) return WebSearchOutcome.ok(List.of());
        try {
            return new WebSearchOutcome(mapper.map(body.get(), normalizedQuery, sourceLabel)
                .stream().limit(count).toList(), null, requests.get(), false);
        } catch (TavilySearchException e) {
            return new WebSearchOutcome(List.of(), e.getMessage(), requests.get(), false);
        }
    }

    @Override
    public String resultNotice() {
        return notice;
    }

    @Override
    public String emptyNotice() {
        return sampleQueries.isEmpty() ? "網頁搜尋沒有找到結果。"
            : "Tavily 假資料只收錄示範查詢：" + String.join("、", sampleQueries) + "。";
    }

    @Override
    public List<String> sampleQueries() {
        return sampleQueries;
    }

    @Override
    public String connectionNotice() {
        return connectionNotice.get();
    }
}
