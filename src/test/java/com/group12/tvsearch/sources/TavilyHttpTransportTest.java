package com.group12.tvsearch.sources;

import static org.junit.jupiter.api.Assertions.*;

import com.group12.tvsearch.ai.CallBudget;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Loopback-only fake Tavily server; no external network. The key below is synthetic. */
class TavilyHttpTransportTest {
    private static final String KEY = "synthetic-tavily-key";
    private HttpServer server;
    private URI base;
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicReference<String> lastToken = new AtomicReference<>();
    private final AtomicReference<String> lastQuery = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String body = "{\"results\":[{\"title\":\"[假資料] ok\",\"url\":\"https://www.ptt.example/a\",\"content\":\"d\"}]}";
    private volatile long delayMillis = 0;

    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/search", exchange -> {
            requests.incrementAndGet();
            lastToken.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastQuery.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            assertEquals("POST", exchange.getRequestMethod());
            try { Thread.sleep(delayMillis); } catch (InterruptedException ignored) { }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        base = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/search");
    }

    @AfterEach void stop() { server.stop(0); }

    private TavilyHttpTransport transport(String key, int maxCalls, Duration timeout) {
        return new TavilyHttpTransport(HttpClient.newHttpClient(), base, key, timeout, new CallBudget(maxCalls), List.of("ptt.cc", "dcard.tw"));
    }

    @Test void sendsKeyHeaderQueryAndBoundedCount() {
        var result = transport(KEY, 5, Duration.ofSeconds(2)).fetch("breaking bad 心得", 50);
        assertTrue(result.isPresent());
        assertEquals(1, requests.get());
        assertEquals("Bearer " + KEY, lastToken.get());
        try {
            var payload = new com.fasterxml.jackson.databind.ObjectMapper().readTree(lastQuery.get());
            assertEquals("breaking bad 心得", payload.path("query").asText());
            assertEquals(20, payload.path("max_results").asInt());
            assertEquals("basic", payload.path("search_depth").asText());
            assertEquals("prefer", payload.path("include_domains_mode").asText());
            assertEquals("ptt.cc", payload.path("include_domains").get(0).asText());
            assertEquals("dcard.tw", payload.path("include_domains").get(1).asText());
            assertFalse(payload.path("auto_parameters").asBoolean());
            assertFalse(payload.path("include_answer").asBoolean());
            assertFalse(payload.path("include_raw_content").asBoolean());
        } catch (java.io.IOException e) { fail(e); }
    }

    @Test void missingOrUnsafeKeySendsNothing() {
        for (String key : new String[] {"", "   ", null, "bad key"}) {
            var t = transport(key, 5, Duration.ofSeconds(2));
            assertFalse(t.configured());
            var e = assertThrows(TavilySearchException.class, () -> t.fetch("q", 5));
            assertTrue(e.getMessage().contains("TAVILY_API_KEY"));
        }
        assertEquals(0, requests.get());
    }

    @Test void budgetStopsFurtherRequests() {
        var t = transport(KEY, 2, Duration.ofSeconds(2));
        t.fetch("a", 5);
        t.fetch("b", 5);
        var e = assertThrows(TavilySearchException.class, () -> t.fetch("c", 5));
        assertTrue(e.getMessage().contains("網頁搜尋額度已用完"));
        assertTrue(e.getMessage().contains("上限（2 次）"));
        assertEquals(2, requests.get());
    }

    @Test void errorStatusesAreHonestAndNotRetried() {
        int[][] cases = {{401}, {403}, {429}, {500}, {432}};
        String[] expected = {"金鑰未通過驗證", "金鑰未通過驗證", "429", "HTTP 500", "HTTP 432"};
        for (int i = 0; i < cases.length; i++) {
            status = cases[i][0];
            body = "untrusted-body-" + KEY;
            int before = requests.get();
            var e = assertThrows(TavilySearchException.class,
                () -> transport(KEY, 5, Duration.ofSeconds(2)).fetch("q", 5));
            assertTrue(e.getMessage().contains(expected[i]), e.getMessage());
            assertFalse(e.getMessage().contains(KEY));
            assertFalse(e.getMessage().contains("untrusted-body"));
            assertEquals(before + 1, requests.get());
        }
    }

    @Test void timeoutBecomesFailureAndLongQueryIsNotSent() {
        delayMillis = 1500;
        var e = assertThrows(TavilySearchException.class,
            () -> transport(KEY, 5, Duration.ofMillis(200)).fetch("q", 5));
        assertTrue(e.getMessage().contains("逾時"));
        int before = requests.get();
        assertThrows(TavilySearchException.class,
            () -> transport(KEY, 5, Duration.ofSeconds(2)).fetch("x".repeat(601), 5));
        assertEquals(before, requests.get());
    }

    @Test void clientTurnsFailuresIntoOutcomeProblems() {
        var client = new TavilyWebSearchClient(transport("", 5, Duration.ofSeconds(2)),
            new TavilyResultMapper(Clock.systemUTC()), "TAVILY", "notice", List.of());
        var outcome = client.searchOutcome("q", 10);
        assertTrue(outcome.failed());
        assertTrue(outcome.results().isEmpty());
        assertTrue(client.search("q", 10).isEmpty());

        var live = new TavilyWebSearchClient(transport(KEY, 5, Duration.ofSeconds(2)),
            new TavilyResultMapper(Clock.systemUTC()), "TAVILY", "notice", List.of());
        var ok = live.searchOutcome("ok", 10);
        assertFalse(ok.failed());
        assertEquals("TAVILY", ok.results().get(0).source());
    }

    @Test void emptyDomainsOmitModeAndBlankQueriesConsumeNoBudget() throws Exception {
        var budget = new CallBudget(2);
        var t = new TavilyHttpTransport(HttpClient.newHttpClient(), base, KEY, Duration.ofSeconds(2), budget, List.of());
        assertTrue(t.fetch(" ", 2).isEmpty());
        assertEquals(0, budget.used());
        t.fetch("q", 2);
        var json = new com.fasterxml.jackson.databind.ObjectMapper().readTree(lastQuery.get());
        assertFalse(json.has("include_domains_mode"));
        assertFalse(json.has("include_domains"));
    }

    @Test void cacheHitsHaveNoRequestsAndBudgetIsSharedAcrossQueries() {
        var t = transport(KEY, 1, Duration.ofSeconds(2));
        var live = new TavilyWebSearchClient(t, new TavilyResultMapper(Clock.systemUTC()), "TAVILY", "notice", List.of());
        var cache = new CachedWebSearchClient(live, Duration.ofSeconds(300), 16, Clock.systemUTC());
        assertEquals(1, cache.searchOutcome("ok", 20).requests());
        var warm = cache.searchOutcome(" OK ", 20);
        assertTrue(warm.cacheHit()); assertEquals(0, warm.requests());
        var exhausted = cache.searchOutcome("another", 20);
        assertTrue(exhausted.failed()); assertEquals(0, exhausted.requests());
        assertTrue(exhausted.problem().contains("網頁搜尋額度已用完"));
        assertEquals(1, requests.get());
    }

    @Test void malformedSuccessfulBodyIsFailureWithOneActualRequest() {
        body = "not-json";
        var live = new TavilyWebSearchClient(transport(KEY, 2, Duration.ofSeconds(2)),
            new TavilyResultMapper(Clock.systemUTC()), "TAVILY", "notice", List.of());
        var result = live.searchOutcome("q", 10);
        assertTrue(result.failed()); assertEquals(1, result.requests());
        assertFalse(result.problem().contains(body)); assertEquals(1, requests.get());
    }

    @Test void fullTextIsAnExplicitSingleSearchRequestSetting() throws Exception {
        var transport=new TavilyHttpTransport(HttpClient.newHttpClient(),base,KEY,Duration.ofSeconds(2),new CallBudget(1),List.of(),true);
        transport.fetch("dark",5);
        var sent=new com.fasterxml.jackson.databind.ObjectMapper().readTree(lastQuery.get());
        assertTrue(sent.path("include_raw_content").asBoolean());
        assertEquals("basic",sent.path("search_depth").asText());
        assertFalse(sent.path("include_answer").asBoolean()); assertEquals(1,requests.get());
    }
}
