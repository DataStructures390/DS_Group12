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

/** Loopback-only fake Brave server; no external network. The key below is synthetic. */
class BraveHttpTransportTest {
    private static final String KEY = "synthetic-brave-key";
    private HttpServer server;
    private URI base;
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicReference<String> lastToken = new AtomicReference<>();
    private final AtomicReference<String> lastQuery = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String body = "{\"web\":{\"results\":[{\"title\":\"[假資料] ok\",\"url\":\"https://www.ptt.example/a\",\"description\":\"d\"}]}}";
    private volatile long delayMillis = 0;

    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/res/v1/web/search", exchange -> {
            requests.incrementAndGet();
            lastToken.set(exchange.getRequestHeaders().getFirst("X-Subscription-Token"));
            lastQuery.set(URLDecoder.decode(exchange.getRequestURI().getRawQuery(), StandardCharsets.UTF_8));
            try { Thread.sleep(delayMillis); } catch (InterruptedException ignored) { }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        base = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/res/v1/web/search");
    }

    @AfterEach void stop() { server.stop(0); }

    private BraveHttpTransport transport(String key, int maxCalls, Duration timeout) {
        return new BraveHttpTransport(HttpClient.newHttpClient(), base, key, timeout, new CallBudget(maxCalls));
    }

    @Test void sendsKeyHeaderQueryAndBoundedCount() {
        var result = transport(KEY, 5, Duration.ofSeconds(2)).fetch("breaking bad 心得", 50);
        assertTrue(result.isPresent());
        assertEquals(1, requests.get());
        assertEquals(KEY, lastToken.get());
        assertEquals("q=breaking bad 心得&count=20", lastQuery.get());
    }

    @Test void missingOrUnsafeKeySendsNothing() {
        for (String key : new String[] {"", "   ", null, "bad key"}) {
            var t = transport(key, 5, Duration.ofSeconds(2));
            assertFalse(t.configured());
            var e = assertThrows(BraveSearchException.class, () -> t.fetch("q", 5));
            assertTrue(e.getMessage().contains("BRAVE_SEARCH_API_KEY"));
        }
        assertEquals(0, requests.get());
    }

    @Test void budgetStopsFurtherRequests() {
        var t = transport(KEY, 2, Duration.ofSeconds(2));
        t.fetch("a", 5);
        t.fetch("b", 5);
        var e = assertThrows(BraveSearchException.class, () -> t.fetch("c", 5));
        assertTrue(e.getMessage().contains("網頁搜尋額度已用完"));
        assertTrue(e.getMessage().contains("上限（2 次）"));
        assertEquals(2, requests.get());
    }

    @Test void errorStatusesAreHonestAndNotRetried() {
        int[][] cases = {{401}, {403}, {429}, {500}};
        String[] expected = {"金鑰未通過驗證", "金鑰未通過驗證", "429", "HTTP 500"};
        for (int i = 0; i < cases.length; i++) {
            status = cases[i][0];
            int before = requests.get();
            var e = assertThrows(BraveSearchException.class,
                () -> transport(KEY, 5, Duration.ofSeconds(2)).fetch("q", 5));
            assertTrue(e.getMessage().contains(expected[i]), e.getMessage());
            assertFalse(e.getMessage().contains(KEY));
            assertEquals(before + 1, requests.get());
        }
    }

    @Test void timeoutBecomesFailureAndLongQueryIsNotSent() {
        delayMillis = 1500;
        var e = assertThrows(BraveSearchException.class,
            () -> transport(KEY, 5, Duration.ofMillis(200)).fetch("q", 5));
        assertTrue(e.getMessage().contains("逾時"));
        int before = requests.get();
        assertThrows(BraveSearchException.class,
            () -> transport(KEY, 5, Duration.ofSeconds(2)).fetch("x".repeat(601), 5));
        assertEquals(before, requests.get());
    }

    @Test void clientTurnsFailuresIntoOutcomeProblems() {
        var client = new BraveWebSearchClient(transport("", 5, Duration.ofSeconds(2)),
            new BraveResultMapper(Clock.systemUTC()), "BRAVE", "notice", List.of());
        var outcome = client.searchOutcome("q", 10);
        assertTrue(outcome.failed());
        assertTrue(outcome.results().isEmpty());
        assertTrue(client.search("q", 10).isEmpty());

        var live = new BraveWebSearchClient(transport(KEY, 5, Duration.ofSeconds(2)),
            new BraveResultMapper(Clock.systemUTC()), "BRAVE", "notice", List.of());
        var ok = live.searchOutcome("ok", 10);
        assertFalse(ok.failed());
        assertEquals("BRAVE", ok.results().get(0).source());
    }
}
