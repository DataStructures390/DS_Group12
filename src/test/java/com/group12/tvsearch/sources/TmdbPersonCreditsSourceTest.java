package com.group12.tvsearch.sources;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Loopback-only fake TMDB; no external network. Response bodies are synthetic, in TMDB's documented shape. */
class TmdbPersonCreditsSourceTest {
    private static final String TOKEN = "synthetic-test-token-not-a-real-key";
    private HttpServer server;
    private URI base;
    private final Map<String, String> bodies = new ConcurrentHashMap<>();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private volatile int status = 200;

    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/3/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getRawQuery();
            requests.add(path + (query == null ? "" : "?" + URLDecoder.decode(query, StandardCharsets.UTF_8)));
            byte[] bytes = bodies.getOrDefault(path, "{}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        base = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/3/");
    }

    @AfterEach void stop() { server.stop(0); }

    private TmdbPersonCreditsSource source() {
        return new TmdbPersonCreditsSource(new HttpTmdbClient(HttpClient.newHttpClient(), base, TOKEN, Duration.ofSeconds(2)));
    }

    private void person(long id, String... aka) {
        StringBuilder names = new StringBuilder();
        for (String a : aka) names.append(names.length() == 0 ? "" : ",").append('"').append(a).append('"');
        bodies.put("/3/person/" + id, "{\"id\":" + id + ",\"also_known_as\":[" + names + "]}");
    }

    @Test void searchReturnsCandidatesWithAlsoKnownAsWithinRequestCeiling() {
        bodies.put("/3/search/person", """
            {"page":1,"results":[
              {"id":17419,"name":"[假資料] Bryan Cranston","known_for_department":"Acting","popularity":30.5},
              {"id":2,"name":"[假資料] Other","known_for_department":"Directing","popularity":1},
              {"id":3,"name":"  ","known_for_department":"Acting","popularity":1},
              {"id":4,"name":"[假資料] Third","popularity":null},
              {"id":5,"name":"[假資料] Fourth","known_for_department":"Acting","popularity":9}
            ],"total_pages":1}""");
        person(17419, "[假資料] 布萊恩·克蘭斯頓", " ", "[假資料] 布萊恩·克蘭斯頓", "[假資料] 브라이언 크랜스턴");
        person(2);
        person(4);
        var candidates = source().searchPerson("  Bryan Cranston ");
        assertEquals(List.of(17419L, 2L, 4L), candidates.stream().map(PersonCreditsSource.PersonCandidate::personId).toList());
        assertEquals(List.of("[假資料] 布萊恩·克蘭斯頓", "[假資料] 브라이언 크랜스턴"), candidates.get(0).alsoKnownAs());
        assertEquals("Acting", candidates.get(0).knownForDepartment());
        assertEquals(30.5, candidates.get(0).popularity());
        assertEquals("", candidates.get(2).knownForDepartment());
        assertEquals(TmdbPersonCreditsSource.MAX_REQUESTS_PER_SEARCH, requests.size());
        assertTrue(requests.get(0).contains("query=Bryan Cranston"), requests.get(0));
        assertTrue(requests.get(0).contains("include_adult=false"));
    }

    @Test void chineseNamesAreEncodedAndBlankQueriesSendNothing() {
        bodies.put("/3/search/person", "{\"results\":[]}");
        assertTrue(source().searchPerson("郁方").isEmpty());
        assertTrue(requests.get(0).contains("query=郁方"), requests.get(0));
        assertTrue(source().searchPerson("   ").isEmpty());
        assertTrue(source().searchPerson(null).isEmpty());
        assertTrue(source().searchPerson("x".repeat(301)).isEmpty());
        assertEquals(1, requests.size());
    }

    @Test void tvCreditsCarryEpisodeCountAndMergeDuplicateRoles() {
        bodies.put("/3/person/17419/tv_credits", """
            {"id":17419,"cast":[
              {"id":1396,"name":"[假資料] Breaking Bad","original_name":"[假資料] Breaking Bad","genre_ids":[18,80],
               "first_air_date":"2008-01-20","character":"[假資料] Walter White","episode_count":62},
              {"id":2316,"name":"[假資料] The Office","original_name":"[假資料] The Office","genre_ids":[35],
               "first_air_date":"2005-03-24","character":"[假資料] Guest","episode_count":1},
              {"id":2316,"name":"[假資料] The Office","genre_ids":[35],"first_air_date":"2005-03-24",
               "character":"[假資料] Himself","episode_count":2},
              {"id":999,"name":"[假資料] No Date","genre_ids":[],"first_air_date":"","character":null},
              {"id":998,"name":"","genre_ids":[18]}
            ],"crew":[{"id":1396,"name":"[假資料] Breaking Bad","job":"Producer"}]}""");
        var credits = source().tvCredits(17419);
        assertEquals(List.of(1396L, 2316L, 999L), credits.stream().map(PersonCreditsSource.TvCredit::tvId).toList());
        var bb = credits.get(0);
        assertEquals(62, bb.episodeCount());
        assertEquals(List.of(18, 80), bb.genreIds());
        assertEquals("2008-01-20", bb.firstAirDate());
        assertEquals("[假資料] Walter White", bb.character());
        var office = credits.get(1);
        assertEquals(2, office.episodeCount());
        assertEquals("[假資料] Guest / [假資料] Himself", office.character());
        assertEquals(0, credits.get(2).episodeCount());
        assertEquals("", credits.get(2).firstAirDate());
        assertEquals(1, requests.size());
        assertTrue(requests.get(0).endsWith("language=en-US"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"id\":1,\"cast\":[]}",
        "{\"id\":17419}",
        "{\"id\":17419,\"cast\":[{\"id\":\"x\",\"name\":\"a\"}]}",
        "{\"id\":17419,\"cast\":[{\"id\":5,\"name\":\"a\",\"episode_count\":\"3\"}]}",
        "{\"id\":17419,\"cast\":[{\"id\":5,\"name\":\"a\",\"genre_ids\":[\"18\"]}]}",
        "{\"id\":17419,\"cast\":[{\"id\":5,\"name\":\"a\",\"first_air_date\":\"2008\"}]}"})
    void malformedCreditsAreRejected(String body) {
        bodies.put("/3/person/17419/tv_credits", body);
        assertEquals(TmdbAccessException.Reason.MALFORMED_RESPONSE,
            assertThrows(TmdbAccessException.class, () -> source().tvCredits(17419)).reason());
    }

    @Test void errorsAreTypedAndNotRetried() {
        status = 429;
        assertEquals(TmdbAccessException.Reason.RATE_LIMITED,
            assertThrows(TmdbAccessException.class, () -> source().searchPerson("a")).reason());
        status = 401;
        assertEquals(TmdbAccessException.Reason.AUTHENTICATION,
            assertThrows(TmdbAccessException.class, () -> source().tvCredits(1)).reason());
        assertEquals(2, requests.size());
        assertThrows(IllegalArgumentException.class, () -> source().tvCredits(0));
        assertEquals(2, requests.size());
    }

    @Test void languageIsValidated() {
        var client = new HttpTmdbClient(HttpClient.newHttpClient(), base, TOKEN, Duration.ofSeconds(2));
        assertThrows(IllegalArgumentException.class, () -> new TmdbPersonCreditsSource(client, "zh_TW&x=1"));
        new TmdbPersonCreditsSource(client, "zh-TW");
    }

    @Test void fixtureCoversGuestSameNameAndFilmOnly() {
        var fixture = new FixturePersonCreditsSource();
        assertEquals(2, fixture.searchPerson(FixturePersonCreditsSource.SAME_NAME).size());
        assertEquals(List.of(FixturePersonCreditsSource.LEAD_ACTOR),
            fixture.searchPerson("[假資料] lin yu-ching").stream().map(PersonCreditsSource.PersonCandidate::personId).toList());
        assertTrue(fixture.searchPerson("nobody").isEmpty());
        assertTrue(fixture.tvCredits(FixturePersonCreditsSource.FILM_ONLY).isEmpty());
        var lead = fixture.tvCredits(FixturePersonCreditsSource.LEAD_ACTOR);
        assertTrue(lead.stream().anyMatch(c -> c.episodeCount() == 1));
        assertTrue(lead.stream().anyMatch(c -> c.episodeCount() == 2));
        assertTrue(lead.stream().anyMatch(c -> c.genreIds().contains(16)));
        for (var c : lead) assertTrue(c.name().startsWith("[假資料]"));
    }

    @Test void commandPrintsCandidatesAndCredits() {
        var out = new ByteArrayOutputStream();
        assertEquals(0, TmdbPersonCreditsCommand.run(new FixturePersonCreditsSource(), "[假資料] 林雨晴",
            new PrintStream(out, true, StandardCharsets.UTF_8)));
        String text = out.toString(StandardCharsets.UTF_8);
        assertTrue(text.contains("CANDIDATES: 1"));
        assertTrue(text.contains("TV_CREDITS: 6"));
        assertTrue(text.contains("episodes=1"));
        var none = new ByteArrayOutputStream();
        assertEquals(3, TmdbPersonCreditsCommand.run(new FixturePersonCreditsSource(), "nobody",
            new PrintStream(none, true, StandardCharsets.UTF_8)));
    }
}
