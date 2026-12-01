package com.group12.tvsearch.sources;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Loopback-only fake TMDB; no external network. Responses are synthetic, in TMDB's documented shape. */
class TmdbTranslationsTest {
    @ParameterizedTest
    @ValueSource(strings = {"null", "5", "{\"iso_639_1\":7,\"data\":{\"name\":\"[假資料] title\"}}",
        "{\"iso_639_1\":\"zh\",\"iso_3166_1\":\"tw\",\"data\":{\"name\":\"[假資料] title\"}}"})
    void malformedRowsAreCountedWithoutFailingWholeResponse(String row) {
        bodies.put("/3/tv/1396/translations", "{\"id\":1396,\"translations\":[" + row + "]}");
        var result = client().translationRows(1396);
        assertTrue(result.rows().isEmpty());
        assertEquals(1, result.skippedRows());
    }
    @Test void wrongIdsAreDistinctFromMalformedResponses() {
        bodies.put("/3/tv/1396/translations", "{\"id\":999,\"translations\":[]}");
        bodies.put("/3/tv/1396/alternative_titles", "{\"id\":999,\"results\":[]}");
        assertEquals(TmdbAccessException.Reason.ID_MISMATCH,
            assertThrows(TmdbAccessException.class, () -> client().tvTranslations(1396)).reason());
        assertEquals(TmdbAccessException.Reason.ID_MISMATCH,
            assertThrows(TmdbAccessException.class, () -> client().tvAlternativeTitles(1396)).reason());
        assertEquals(2, requests.get());
    }

    @Test void countsSkippedRowsAndCommandDoesNotPrintPayload() {
        bodies.put("/3/tv/1396/translations", """
            {"id":1396,"translations":[null,5,
            {"iso_639_1":7,"data":{"name":"sensitive-response-text"}},
            {"iso_639_1":"en","data":{"name":"[假資料] retained"}},
            {"iso_639_1":"zh","data":{"name":""}}]}
            """);
        bodies.put("/3/tv/1396/alternative_titles", "{\"id\":1396,\"results\":[]}");
        var rows = client().translationRows(1396);
        assertEquals(1, rows.rows().size());
        assertEquals(4, rows.skippedRows());
        var out = new ByteArrayOutputStream();
        assertEquals(0, TmdbTranslationsCommand.run(client(), 1396, new PrintStream(out)));
        String text = out.toString(StandardCharsets.UTF_8);
        assertTrue(text.contains("TRANSLATIONS: 1"));
        assertTrue(text.contains("TRANSLATIONS_SKIPPED: 4"));
        assertFalse(text.contains("sensitive-response-text"));
        assertFalse(text.contains("retained"));
        assertFalse(text.contains(TOKEN));
    }
    @Test void invalidCodesDoNotDiscardValidRows() {
        bodies.put("/3/tv/1396/translations", """
            {"id":1396,"translations":[
              {"iso_639_1":"zh","iso_3166_1":123,"data":{"name":"[假資料] bad region"}},
              {"iso_639_1":"broken-code","data":{"name":"[假資料] bad language"}},
              {"iso_639_1":"zh","iso_3166_1":"TW","data":{"name":"[假資料] retained"}}]}
            """);
        assertEquals(List.of(new TmdbTranslation("zh", "TW", "[假資料] retained")), client().tvTranslations(1396));
        bodies.put("/3/tv/1396/alternative_titles", """
            {"id":1396,"results":[
              {"iso_3166_1":123,"title":"[假資料] bad region"},
              {"iso_3166_1":"TW","title":"[假資料] retained"}]}
            """);
        assertEquals(List.of(new TmdbAlternativeTitle("TW", "[假資料] retained", "")), client().tvAlternativeTitles(1396));
    }
    private static final String TOKEN = "synthetic-test-token-not-a-real-key";
    private HttpServer server;
    private URI base;
    private final Map<String, String> bodies = new ConcurrentHashMap<>();
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private volatile int status = 200;

    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/3/", exchange -> {
            requests.incrementAndGet();
            lastPath.set(exchange.getRequestURI().getPath());
            String body = bodies.getOrDefault(exchange.getRequestURI().getPath(), "{}");
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        base = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/3/");
    }

    @AfterEach void stop() { server.stop(0); }

    private HttpTmdbClient client() {
        return new HttpTmdbClient(HttpClient.newHttpClient(), base, TOKEN, Duration.ofSeconds(2));
    }

    @Test void parsesTranslationsSkippingBlankTitles() {
        bodies.put("/3/tv/1396/translations", """
            {"id":1396,"translations":[
              {"iso_3166_1":"US","iso_639_1":"en","name":"English","english_name":"English","data":{"name":"","overview":"x"}},
              {"iso_3166_1":"TW","iso_639_1":"zh","name":"普通话","english_name":"Mandarin","data":{"name":" [假資料] 絕命毒師 "}},
              {"iso_3166_1":"CN","iso_639_1":"zh","name":"普通话","english_name":"Mandarin","data":{"name":"[假資料] 绝命毒师"}},
              {"iso_3166_1":"KR","iso_639_1":"ko","data":{"name":"[假資料] 브레이킹 배드"}},
              {"iso_3166_1":"JP","iso_639_1":"ja","data":{}},
              {"iso_3166_1":"DE","iso_639_1":"de","data":{"name":null}}
            ]}""");
        List<TmdbTranslation> result = client().tvTranslations(1396);
        assertEquals(List.of(
            new TmdbTranslation("zh", "TW", "[假資料] 絕命毒師"),
            new TmdbTranslation("zh", "CN", "[假資料] 绝命毒师"),
            new TmdbTranslation("ko", "KR", "[假資料] 브레이킹 배드")), result);
        assertEquals("zh-TW", result.get(0).tag());
        assertEquals(1, requests.get());
        assertEquals("/3/tv/1396/translations", lastPath.get());
    }

    @Test void parsesAlternativeTitlesKeepingType() {
        bodies.put("/3/tv/1396/alternative_titles", """
            {"id":1396,"results":[
              {"iso_3166_1":"US","title":"[假資料] BB","type":"common abbreviation"},
              {"iso_3166_1":"TW","title":"[假資料] 絕命毒師","type":""},
              {"iso_3166_1":"BR","title":"   ","type":""},
              {"iso_3166_1":"KR","title":"[假資料] Beureikingbaedeu"}
            ]}""");
        assertEquals(List.of(
            new TmdbAlternativeTitle("US", "[假資料] BB", "common abbreviation"),
            new TmdbAlternativeTitle("TW", "[假資料] 絕命毒師", ""),
            new TmdbAlternativeTitle("KR", "[假資料] Beureikingbaedeu", "")), client().tvAlternativeTitles(1396));
        assertEquals(1, requests.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"id\":1396}",
        "{\"id\":1396,\"translations\":{}}",
        "[]"})
    void malformedTranslationsAreRejected(String body) {
        bodies.put("/3/tv/1396/translations", body);
        var e = assertThrows(TmdbAccessException.class, () -> client().tvTranslations(1396));
        assertEquals(TmdbAccessException.Reason.MALFORMED_RESPONSE, e.reason());
    }

    @Test void malformedAlternativeTitleRowIsSkippedAndCounted() {
        bodies.put("/3/tv/1396/alternative_titles", "{\"id\":1396,\"results\":[{\"iso_3166_1\":\"US\",\"title\":5}]}");
        var result = client().alternativeTitleRows(1396);
        assertTrue(result.rows().isEmpty());
        assertEquals(1, result.skippedRows());
    }

    @Test void errorsAreTypedAndNotRetried() {
        status = 401;
        assertEquals(TmdbAccessException.Reason.AUTHENTICATION,
            assertThrows(TmdbAccessException.class, () -> client().tvTranslations(1396)).reason());
        status = 429;
        assertEquals(TmdbAccessException.Reason.RATE_LIMITED,
            assertThrows(TmdbAccessException.class, () -> client().tvAlternativeTitles(1396)).reason());
        assertEquals(2, requests.get());
    }

    @Test void invalidIdsSendNothing() {
        assertThrows(IllegalArgumentException.class, () -> client().tvTranslations(0));
        assertThrows(IllegalArgumentException.class, () -> client().tvAlternativeTitles(-5));
        assertEquals(0, requests.get());
    }

    @Test void defaultClientsReturnEmpty() {
        TmdbClient noOp = new NoOpTmdbClient();
        assertTrue(noOp.tvTranslations(1396).isEmpty());
        assertTrue(noOp.tvAlternativeTitles(1396).isEmpty());
    }

    @Test void fixtureCoversMissingLanguageAndSharedTitle() {
        var fixture = new TmdbFixtureClient();
        for (long id : TmdbFixtureClient.ids()) {
            assertTrue(fixture.resolveSeriesById(id).isPresent());
            for (var t : fixture.tvTranslations(id)) assertTrue(t.title().startsWith("[假資料]"), t.title());
            for (var a : fixture.tvAlternativeTitles(id)) assertTrue(a.title().startsWith("[假資料]"), a.title());
        }
        assertTrue(fixture.tvTranslations(TmdbFixtureClient.NIGHT_WALKER).stream().noneMatch(t -> t.tag().equals("zh-TW")));
        long sharing = TmdbFixtureClient.ids().stream()
            .filter(id -> fixture.tvTranslations(id).stream().anyMatch(t -> t.title().equals(TmdbFixtureClient.SHARED_TITLE)))
            .count();
        assertEquals(2, sharing);
        assertTrue(fixture.tvTranslations(123).isEmpty());
        assertEquals(TmdbFixtureClient.CHEMISTRY, fixture.resolveSeries("[假資料] chemistry class").orElseThrow().id());
    }

    @Test void commandPrintsTitlesAndTypedFailures() {
        var out = new ByteArrayOutputStream();
        assertEquals(0, TmdbTranslationsCommand.run(new TmdbFixtureClient(), TmdbFixtureClient.CHEMISTRY,
            new PrintStream(out, true, StandardCharsets.UTF_8)));
        String text = out.toString(StandardCharsets.UTF_8);
        assertTrue(text.contains("TRANSLATIONS: 6"));
        assertTrue(text.contains("TRANSLATIONS_SKIPPED: 0"));
        assertFalse(text.contains("[假資料]"));
        assertFalse(text.contains("common abbreviation"));

        status = 429;
        var failed = new ByteArrayOutputStream();
        assertEquals(1, TmdbTranslationsCommand.run(client(), 1396, new PrintStream(failed, true, StandardCharsets.UTF_8)));
        assertTrue(failed.toString(StandardCharsets.UTF_8).contains("RATE_LIMITED"));
        assertFalse(failed.toString(StandardCharsets.UTF_8).contains(TOKEN));
    }
}
