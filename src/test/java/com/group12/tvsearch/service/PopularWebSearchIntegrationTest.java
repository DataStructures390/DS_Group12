package com.group12.tvsearch.service;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.ai.*;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.query.QueryProcessor;
import com.group12.tvsearch.ranking.*;
import com.group12.tvsearch.sources.*;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Temporary catalogs, synthetic pages and loopback HTTP only; never uses real keys or caches. */
class PopularWebSearchIntegrationTest {
    @TempDir Path temporary;

    private PopularSearchProvider popular() throws Exception {
        var store = new PopularCatalogStore(temporary.resolve("popular.sqlite"), 1, true, Clock.systemUTC());
        store.addPage(new TmdbCatalogSource.Page(1, 1, List.of(93405L)));
        store.finish(93405, Optional.of(new TmdbCatalogSource.Basic(
            new Series(93405, "Squid Game", "KR", "tmdb:tv:93405"), "Squid Game", "ko", "2021-09-17")));
        return new PopularSearchProvider(store);
    }

    private DefaultSearchService service(WebSearchClient web, boolean usePopular, int extra) throws Exception {
        return new DefaultSearchService(web, new QueryProcessor(), new ResultMerger(), new RankingAlgorithm(), null,
            usePopular ? Optional.empty() : Optional.of(new CuratedSearchProvider(temporary.resolve("curated.sqlite").toString())),
            usePopular ? Optional.of(popular()) : Optional.empty(), new NoOpAiSuggester(),
            q -> SeriesRecognizer.Recognition.RECOGNIZED, q -> List.of("[假資料] expanded"), extra);
    }

    private static SearchResult page() {
        return new SearchResult("https://forum.example/review", "[假資料] review", "", "BRAVE",
            ResultCategory.COMMUNITY_DISCUSSION, 100, 100, 0, 0);
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void bothCollectionsMixLocalAndWebBeforeCategoryAndTopK(boolean popular) throws Exception {
        var calls = new AtomicInteger();
        var service = service((q, limit) -> { calls.incrementAndGet(); return List.of(page()); }, popular, 0);
        String query = popular ? "Squid Game" : "Breaking Bad";
        var all = service.search(query, 10);
        assertTrue(all.results().stream().anyMatch(r -> r.result().source().equals(popular ? "TMDB_CATALOG" : "CURATED_LOCAL")));
        assertTrue(all.results().stream().anyMatch(r -> r.result().source().equals("BRAVE")));
        var discussion = service.search(query, 1, ResultCategory.COMMUNITY_DISCUSSION);
        assertEquals(List.of(page()), discussion.results().stream().map(ScoredSearchResult::result).toList());
        assertEquals(2, calls.get());
        assertFalse(all.message().contains("尚未接上即時網頁搜尋"));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void nonePreservesExistingCollectionResponse(boolean popular) throws Exception {
        var service = service(new NoOpWebSearchClient(), popular, 1);
        var response = service.search(popular ? "Squid Game" : "Breaking Bad", 2);
        assertEquals(popular ? "TMDB_CATALOG_RESULTS" : "CURATED_LOCAL_RESULTS", response.status());
        assertEquals(popular ? 1 : 2, response.results().size());
        assertNull(response.aiNotice());
        assertFalse(response.message().contains("額度已用完"));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void actualTransportCountsExpansionAndKeepsLocalWhenBudgetRunsOut(boolean popular) throws Exception {
        var requests = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/search", exchange -> {
            requests.incrementAndGet();
            byte[] bytes = """
                {"web":{"results":[{"title":"[假資料] review","url":"https://forum.example/review",
                "description":"[假資料] review"}]}}
                """.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.start();
        try {
            var budget = new CallBudget(2);
            var transport = new BraveHttpTransport(HttpClient.newHttpClient(),
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/search"),
                "synthetic-key", Duration.ofSeconds(2), budget);
            var web = new BraveWebSearchClient(transport, new BraveResultMapper(Clock.systemUTC()), "BRAVE", "網頁結果", List.of());
            var service = service(web, popular, 1);
            String query = popular ? "Squid Game" : "Breaking Bad";
            var first = service.search(query, 10);
            assertEquals(2, requests.get());
            assertEquals(2, budget.used()); // one primary + one expansion, never double charged
            assertTrue(first.results().stream().anyMatch(r -> r.result().source().equals("BRAVE")));
            var exhausted = service.search(query, 10);
            assertFalse(exhausted.results().isEmpty());
            assertTrue(exhausted.results().stream().allMatch(r -> r.result().source().equals(popular ? "TMDB_CATALOG" : "CURATED_LOCAL")));
            assertTrue(exhausted.message().contains("網頁搜尋額度已用完"));
            assertEquals(2, requests.get()); // no external request or retry after exhaustion
            assertEquals(2, budget.used());
        } finally { server.stop(0); }
    }
}
