package com.group12.tvsearch.sources;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class HttpTmdbClientTest {
    @Test void oversizedResponseReportsSizeWithoutPayloadAndKeepsExistingLimit() {
        searchBody = "x".repeat(1_000_001);
        var error = assertThrows(TmdbAccessException.class, () -> client().resolveSeries("Harbor"));
        assertEquals(TmdbAccessException.Reason.MALFORMED_RESPONSE, error.reason());
        assertEquals(1_000_001, error.responseSize());
        assertTrue(error.getMessage().contains("1000001"));
        assertFalse(error.getMessage().contains("xxx"));
        assertNull(error.getCause());
        assertEquals(1, requests.get());
    }
    private HttpServer server;
    private URI base;
    private int status = 200;
    private String searchBody;
    private String detailBody;
    private long delayMillis;
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicReference<String> lastQuery = new AtomicReference<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final ObjectMapper mapper = new ObjectMapper();
    private static final String TEST_TOKEN = "synthetic-test-token-not-a-real-key";

    @BeforeEach void start() throws Exception {
        detailBody = """
            {"id":123,"original_name":"Fictional original","type":"Scripted",
             "genres":[{"id":18,"name":"Drama"}],"origin_country":["US"]}
            """;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/3/", exchange -> {
            requests.incrementAndGet();
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastQuery.set(exchange.getRequestURI().getRawQuery());
            String body;
            if (searchBody != null) body = searchBody;
            else {
                String query = exchange.getRequestURI().getRawQuery();
                String title = query == null ? "" : URLDecoder.decode(
                    query.substring(query.indexOf("query=") + 6).split("&", 2)[0], StandardCharsets.UTF_8);
                body = mapper.writeValueAsString(Map.of("results", List.of(Map.of("id",123,"name",title)), "total_pages",1));
            }
            if (exchange.getRequestURI().getPath().startsWith("/3/tv/")
                    && !exchange.getRequestURI().getPath().equals("/3/tv/popular")) body = detailBody;
            if (delayMillis > 0) {
                try { Thread.sleep(delayMillis); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            try {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            } finally { exchange.close(); }
        });
        server.start();
        base = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/3/");
    }
    @AfterEach void stop() { server.stop(0); }
    private HttpTmdbClient client(Duration timeout) {
        return new HttpTmdbClient(HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build(), base, TEST_TOKEN, timeout);
    }
    private HttpTmdbClient client() { return client(Duration.ofSeconds(2)); }

    @Test void popularListingPreservesOrderAndValidatesPageWithoutFetchingDetails() {
        searchBody = "{\"page\":1,\"total_pages\":20,\"results\":[{\"id\":123},{\"id\":456},{\"id\":123}]}";
        var page = client().popular(1);
        assertEquals(List.of(123L,456L,123L), page.ids());
        assertEquals(20, page.totalPages());
        assertEquals(1, requests.get());
        assertThrows(IllegalArgumentException.class, () -> client().popular(101));
        assertEquals(1, requests.get());
    }

    @Test void countryListingSendsOneFilteredPopularityRequest() {
        searchBody = "{\"page\":3,\"total_pages\":40,\"results\":[{\"id\":789},{\"id\":456}]}";
        var page = client().discover("KR", 3);
        assertEquals(List.of(789L, 456L), page.ids());
        assertEquals(3, page.page());
        assertEquals(40, page.totalPages());
        assertEquals(1, requests.get());
        assertEquals(List.of("include_adult=false", "language=en-US", "sort_by=popularity.desc",
            "with_origin_country=KR", "page=3"), List.of(lastQuery.get().split("&")));
    }

    @Test void countryWithoutSeriesIsAnEmptyPage() {
        searchBody = "{\"page\":1,\"total_pages\":0,\"total_results\":0,\"results\":[]}";
        var page = client().discover("TW", 1);
        assertEquals(List.of(), page.ids());
        assertEquals(0, page.totalPages());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "kr", "KOR", "K1", "KR&page=2"})
    void invalidCountryOrPageMakesNoRequest(String country) {
        assertThrows(IllegalArgumentException.class, () -> client().discover(country, 1));
        assertThrows(IllegalArgumentException.class, () -> client().discover(null, 1));
        assertThrows(IllegalArgumentException.class, () -> client().discover("KR", 0));
        assertThrows(IllegalArgumentException.class, () -> client().discover("KR", HttpTmdbClient.MAX_DISCOVER_PAGE + 1));
        assertEquals(0, requests.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"page\":2,\"total_pages\":20,\"results\":[]}",
        "{\"page\":1,\"total_pages\":0,\"results\":[{\"id\":1}]}",
        "{\"page\":1,\"total_pages\":-1,\"results\":[]}",
        "{\"page\":1,\"total_pages\":20,\"results\":[{\"id\":-1}]}",
        "{\"page\":1,\"total_pages\":20,\"results\":[{\"id\":\"123\"}]}",
        "{\"page\":1,\"total_pages\":20,\"results\":{}}",
        "{\"page\":1,\"results\":[]}"
    })
    void malformedCountryListsFailSafely(String body) {
        searchBody = body;
        assertEquals(TmdbAccessException.Reason.MALFORMED_RESPONSE,
            assertThrows(TmdbAccessException.class, () -> client().discover("JP", 1)).reason());
    }

    @Test void otherSourcesRefuseCountryListing() {
        TmdbCatalogSource source = new TmdbCatalogSource() {
            public Page popular(int page) { return new Page(page, 1, List.of()); }
            public java.util.Optional<Basic> basic(long id) { return java.util.Optional.empty(); }
        };
        assertThrows(UnsupportedOperationException.class, () -> source.discover("KR", 1));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"page\":2,\"total_pages\":20,\"results\":[]}",
        "{\"page\":1,\"total_pages\":0,\"results\":[]}",
        "{\"page\":1,\"total_pages\":20,\"results\":[{\"id\":-1}]}",
        "{\"page\":1,\"total_pages\":20,\"results\":[{\"id\":\"123\"}]}",
        "{\"page\":1,\"total_pages\":20,\"results\":{}}"
    })
    void malformedPopularListsFailSafely(String body) {
        searchBody = body;
        assertEquals(TmdbAccessException.Reason.MALFORMED_RESPONSE,
            assertThrows(TmdbAccessException.class, () -> client().popular(1)).reason());
    }

    @Test void basicFieldsUseOneValidatedDetailsRequestAndNoSynopsis() {
        detailBody = detailBody.replace("\"type\":", "\"name\":\"Display title\",\"original_language\":\"en\",\"first_air_date\":\"2020-01-01\",\"type\":");
        var basic = client().basic(123).orElseThrow();
        assertEquals("Fictional original", basic.series().originalTitle());
        assertEquals("Display title", basic.displayTitle());
        assertEquals("2020-01-01", basic.firstAirDate());
        assertEquals(1, requests.get());
    }

    @Test void incompleteBasicFieldsAndImpossibleDatesAreNotImported() {
        assertEquals(TmdbAccessException.Reason.MALFORMED_RESPONSE,
            assertThrows(TmdbAccessException.class, () -> client().basic(123)).reason());
        detailBody = detailBody.replace("\"type\":", "\"name\":\"Display\",\"original_language\":\"en\",\"first_air_date\":\"2020-02-31\",\"type\":");
        assertEquals(TmdbAccessException.Reason.MALFORMED_RESPONSE,
            assertThrows(TmdbAccessException.class, () -> client().basic(123)).reason());
    }

    @Test void checkedIdUsesOneScopeValidatedDetailsRequest() {
        assertEquals(123, client().resolveSeriesById(123).orElseThrow().id());
        assertEquals(1, requests.get());
        assertEquals("Bearer " + TEST_TOKEN, authorization.get());
        assertEquals("language=en-US", lastQuery.get());
    }

    @Test void invalidCheckedIdMakesNoRequest() {
        assertThrows(IllegalArgumentException.class, () -> client().resolveSeriesById(0));
        assertThrows(IllegalArgumentException.class, () -> client().resolveSeriesById(-1));
        assertTrue(new NoOpTmdbClient().resolveSeriesById(123).isEmpty());
        assertEquals(0, requests.get());
    }

    @Test void checkedIdStillRejectsWrongIdentityAndAnimation() {
        detailBody = detailBody.replace("\"id\":123", "\"id\":999");
        assertEquals(TmdbAccessException.Reason.MALFORMED_RESPONSE,
                assertThrows(TmdbAccessException.class, () -> client().resolveSeriesById(123)).reason());
        detailBody = detailBody.replace("\"id\":999", "\"id\":123").replace("Drama", "Animation");
        assertTrue(client().resolveSeriesById(123).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Harbor Lights", "港灣燈火", "港湾灯火", "ハーバーライト", "항구의 빛"})
    void languageDoesNotRestrictOriginCountry(String title) {
        var series = client().resolveSeries(title).orElseThrow();
        assertEquals(123, series.id());
        assertEquals("tmdb:tv:123", series.externalId());
        assertEquals("US", series.originCountry());
        assertEquals("Fictional original", series.originalTitle());
        assertEquals(2, requests.get());
        assertEquals("Bearer " + TEST_TOKEN, authorization.get());
        assertFalse(lastQuery.get().contains(TEST_TOKEN));
    }

    @Test void emptyQueryAndNoOpDoNotUseNetwork() {
        assertTrue(client().resolveSeries(" ").isEmpty());
        assertTrue(client().resolveSeries(null).isEmpty());
        assertTrue(new NoOpTmdbClient().resolveSeries("any").isEmpty());
        assertEquals(0, requests.get());
    }

    @Test void apiKeyAuthenticatesBothRequestsWithoutAnAuthorizationHeader() {
        String key = "synthetickey";
        var client = new HttpTmdbClient(HttpClient.newHttpClient(), base, "", key, Duration.ofSeconds(2));
        assertTrue(client.resolveSeries("Harbor & garden").isPresent());
        assertEquals(2, requests.get());
        assertNull(authorization.get());
        assertEquals("language=en-US&api_key=" + key, lastQuery.get());
    }

    @Test void readTokenTakesPrecedenceWhenBothCredentialsAreConfigured() {
        var client = new HttpTmdbClient(HttpClient.newHttpClient(), base, TEST_TOKEN, "synthetickey", Duration.ofSeconds(2));
        assertTrue(client.resolveSeries("Harbor").isPresent());
        assertEquals("Bearer " + TEST_TOKEN, authorization.get());
        assertFalse(lastQuery.get().contains("api_key"));
    }

    @Test void apiKeyFailureDoesNotExposeCredentialsInDiagnostics() {
        String key = "synthetickey";
        status = 401;
        var client = new HttpTmdbClient(HttpClient.newHttpClient(), base, "", key, Duration.ofSeconds(2));
        var error = assertThrows(TmdbAccessException.class, () -> client.resolveSeries("Harbor"));
        assertEquals(TmdbAccessException.Reason.AUTHENTICATION, error.reason());
        assertFalse(error.toString().contains(key));
        assertNull(error.getCause());
    }

    @Test void queryIsEncodedAndTokenNeverAppearsInUrl() {
        // Search returns an exact match for the decoded query even with query syntax characters.
        assertTrue(client().resolveSeries("港灣 & garden? a=1").isPresent());
        assertEquals(2, requests.get());
        assertEquals("language=en-US", lastQuery.get());
    }

    @ParameterizedTest
    @CsvSource({"401,AUTHENTICATION", "403,AUTHENTICATION", "429,RATE_LIMITED", "500,HTTP_ERROR", "302,HTTP_ERROR"})
    void mapsHttpErrorsWithoutRetryOrLeakingResponse(int httpStatus, String reason) {
        status = httpStatus; searchBody = "Credentials: " + TEST_TOKEN;
        var error = assertThrows(TmdbAccessException.class, () -> client().resolveSeries("Harbor"));
        assertEquals(TmdbAccessException.Reason.valueOf(reason), error.reason());
        assertFalse(error.toString().contains(TEST_TOKEN));
        assertNull(error.getCause());
        assertEquals(1, requests.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json", "null", "[]", "{}", "{\"results\":null}", "{\"results\":[{\"name\":\"Harbor\",\"id\":-1}]}",
        "{\"results\":[{\"name\":\"Harbor\",\"id\":123.5}]}", "{\"results\":[null]}", "{\"results\":[{\"name\":123,\"id\":1}]}"})
    void rejectsMalformedResponses(String body) {
        searchBody = body;
        var error = assertThrows(TmdbAccessException.class, () -> client().resolveSeries("Harbor"));
        assertEquals(TmdbAccessException.Reason.MALFORMED_RESPONSE, error.reason());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"results\":[]}", "{\"results\":[{\"id\":1,\"name\":\"Different title\"}]}",
        "{\"results\":[{\"id\":1,\"name\":\"Harbor\"},{\"id\":2,\"name\":\"Harbor\"}]}",
        "{\"results\":[{\"id\":1,\"name\":\"Harbor\"}],\"total_pages\":2}"})
    void noMatchOrAmbiguityDoesNotGuessIdentity(String body) {
        searchBody = body;
        assertTrue(client().resolveSeries("Harbor").isEmpty());
        assertEquals(1, requests.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Animation", "Documentary", "Reality", "Talk", "News"})
    void rejectsOutOfScopeGenres(String genre) {
        detailBody = detailBody.replace("Drama", genre);
        assertTrue(client().resolveSeries("Harbor").isEmpty());
    }

    @Test void rejectsNonScriptedMissingGenresAndWrongIdentity() {
        String original = detailBody;
        detailBody = original.replace("Scripted", "Reality");
        assertTrue(client().resolveSeries("Harbor").isEmpty());
        detailBody = original.replace("[{\"id\":18,\"name\":\"Drama\"}]", "[]");
        assertTrue(client().resolveSeries("Harbor").isEmpty());
        detailBody = original.replace("123", "456");
        assertEquals(TmdbAccessException.Reason.MALFORMED_RESPONSE,
            assertThrows(TmdbAccessException.class, () -> client().resolveSeries("Harbor")).reason());
    }

    @Test void timesOutWithinBoundAndDoesNotRetry() {
        delayMillis = 800;
        assertEquals(TmdbAccessException.Reason.TIMEOUT,
            assertThrows(TmdbAccessException.class, () -> client(Duration.ofMillis(100)).resolveSeries("Harbor")).reason());
        assertEquals(1, requests.get());
    }

    @Test void connectionFailureHasSafeTypedError() {
        server.stop(0);
        assertEquals(TmdbAccessException.Reason.NETWORK,
            assertThrows(TmdbAccessException.class, () -> client().resolveSeries("Harbor")).reason());
    }

    @Test void rejectsMissingTokenAndInvalidTimeout() {
        assertThrows(IllegalArgumentException.class, () -> new HttpTmdbClient(""));
        assertThrows(IllegalArgumentException.class, () -> new HttpTmdbClient("bad\nheader"));
        assertThrows(IllegalArgumentException.class, () -> new HttpTmdbClient("secret\u0000control"));
        assertThrows(IllegalArgumentException.class, () -> new HttpTmdbClient(HttpClient.newHttpClient(), base, TEST_TOKEN, Duration.ZERO));
    }
    @Test void acceptsScriptedMiniseries() {
        detailBody = detailBody.replace("Scripted", "Miniseries");
        assertTrue(client().resolveSeries("Harbor").isPresent());
    }
    @ParameterizedTest
    @ValueSource(strings = {"fractional-id", "numeric-title", "invalid-country"})
    void rejectsMalformedDetailIdentityFields(String malformed) {
        if (malformed.equals("fractional-id")) detailBody = detailBody.replace("\"id\":123", "\"id\":123.5");
        if (malformed.equals("numeric-title")) detailBody = detailBody.replace("\"Fictional original\"", "123");
        if (malformed.equals("invalid-country")) detailBody = detailBody.replace("\"US\"", "\"not-a-country\"");
        assertEquals(TmdbAccessException.Reason.MALFORMED_RESPONSE,
            assertThrows(TmdbAccessException.class, () -> client().resolveSeries("Harbor")).reason());
    }
}
