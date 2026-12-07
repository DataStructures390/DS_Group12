package com.group12.tvsearch.sources;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;

/** Loopback fake API only. All website URLs and content are explicitly synthetic. */
class TavilyPageSourceTest {
    private HttpServer server;
    private java.util.concurrent.ExecutorService workers;
    private URI endpoint;
    private final AtomicInteger calls=new AtomicInteger();
    private final AtomicReference<JsonNode> payload=new AtomicReference<>();
    private final AtomicReference<String> authorization=new AtomicReference<>();
    private final AtomicReference<String> method=new AtomicReference<>(), contentType=new AtomicReference<>();
    private final ObjectMapper json=new ObjectMapper();
    private final List<Integer> batches=new java.util.concurrent.CopyOnWriteArrayList<>();
    private volatile int httpStatus=200;
    private volatile String responseBody=null;
    private volatile long headerDelay=0, bodyDelay=0;
    private static final String KEY="synthetic-page-key";
    private static final String ROOT="https://drama.example/";
    @BeforeEach void start() throws Exception {
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        workers=Executors.newCachedThreadPool(); server.setExecutor(workers);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            method.set(exchange.getRequestMethod()); contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            var input=json.readTree(exchange.getRequestBody()); payload.set(input);
            if(input.path("urls").isArray()) batches.add(input.path("urls").size());
            String body=responseBody;
            if (body==null) body=exchange.getRequestURI().getPath().equals("/extract")
                ? "{\"results\":[{\"url\":\""+input.path("urls").get(0).asText()+"\",\"raw_content\":\"[假資料] page text\"}]}"
                : "{\"results\":[\"https://drama.example/\",\"https://drama.example/a\",\"https://drama.example/a#part\",\"https://other.example/\",\"https://drama.example/b\"]}";
            try {
                Thread.sleep(headerDelay);
                if (httpStatus==302) exchange.getResponseHeaders().set("Location",endpoint+"other");
                byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(httpStatus,bytes.length);
                Thread.sleep(bodyDelay);
                exchange.getResponseBody().write(bytes);
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
              catch (java.io.IOException ignored) { /* Expected when a timeout cancels the client. */ }
            finally { exchange.close(); }
        });
        server.start(); endpoint=URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/");
    }
    @AfterEach void stop() { server.stop(0); workers.shutdownNow(); }
    private TavilyPageSource source(String key,int budget,Duration timeout,Duration ttl,Clock clock) {
        return new TavilyPageSource(HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build(),
            endpoint.resolve("extract"),endpoint.resolve("map"),key,timeout,budget,ttl,16,clock);
    }
    private TavilyPageSource source(int budget) { return source(KEY,budget,Duration.ofSeconds(2),Duration.ofSeconds(300),Clock.systemUTC()); }

    @Test void extractUsesBasicSingleUrlAndDoesNotInventMissingTitle() {
        responseBody="{\"results\":[{\"url\":\"https://drama.example/\",\"raw_content\":\"[假資料] page text\"}],\"usage\":{\"credits\":0}}";
        var source=source(3); var page=source.content(ROOT).orElseThrow();
        assertEquals(ROOT,page.url()); assertEquals("",page.title()); assertEquals("[假資料] page text",page.text());
        assertEquals("POST",method.get()); assertEquals("application/json",contentType.get());
        assertEquals("Bearer "+KEY,authorization.get()); assertEquals(1,calls.get());
        var body=payload.get(); assertEquals(ROOT,body.path("urls").get(0).asText());
        assertEquals(1,body.path("urls").size()); assertEquals("basic",body.path("extract_depth").asText());
        assertEquals("text",body.path("format").asText()); assertTrue(body.path("include_usage").asBoolean());
        assertFalse(body.has("query")); assertFalse(body.path("include_images").asBoolean());
        assertEquals(0,source.status().reservedCredits()); assertEquals(1,source.status().usageReports());
        assertEquals(0,source.status().reportedCredits().intValue());
    }
    @Test void mapIsOneLevelBoundedAndFiltersExternalDuplicateAndRootUrls() {
        var source=source(5);
        assertEquals(List.of(ROOT+"a",ROOT+"b"),source.childLinks(ROOT,50));
        var body=payload.get(); assertEquals(1,body.path("max_depth").asInt());
        assertEquals(20,body.path("limit").asInt()); assertEquals(20,body.path("max_breadth").asInt());
        assertFalse(body.path("allow_external").asBoolean()); assertFalse(body.has("instructions"));
        assertEquals("^drama[.]example$",body.path("select_domains").get(0).asText());
        assertEquals(2,source.status().reservedCredits()); assertEquals(1,calls.get());
    }
    @Test void budgetIsSharedByExtractAndMapAndUnknownUsageDoesNotRefundReservations() {
        var source=source(3);
        assertTrue(source.content(ROOT).isPresent()); // 1 reserved, no usage report
        source.childLinks(ROOT,20); // 2 reserved
        assertTrue(source.content(ROOT+"another").isEmpty());
        assertEquals(2,calls.get()); assertEquals(3,source.status().reservedCredits());
        assertTrue(source.status().problem().contains("額度已用完"));
        assertTrue(source.content(ROOT).isPresent()); assertEquals(2,calls.get()); // cached data remains readable
    }
    @Test void insufficientBudgetForLargeMapDoesNotSpendOrSend() {
        var source=source(1);
        assertTrue(source.childLinks(ROOT,20).isEmpty()); assertEquals(0,calls.get());
        assertEquals(0,source.status().reservedCredits()); assertTrue(source.status().problem().contains("額度不足"));
        assertTrue(source.content(ROOT).isPresent()); assertEquals(1,calls.get());
    }
    @Test void missingUnsafeKeyInvalidUrlsAndZeroLimitSendNothing() {
        for (String key:Arrays.asList(null,"","bad key","bad\nkey")) {
            var source=source(key,10,Duration.ofSeconds(2),Duration.ZERO,Clock.systemUTC());
            assertTrue(source.content(ROOT).isEmpty()); assertTrue(source.childLinks(ROOT,1).isEmpty());
            assertEquals(0,source.status().reservedCredits());
        }
        var source=source(10);
        for (String url:Arrays.asList(null,"","ftp://drama.example/","https://user:pass@drama.example/")) {
            assertTrue(source.content(url).isEmpty()); assertTrue(source.childLinks(url,2).isEmpty());
        }
        assertTrue(source.childLinks(ROOT,0).isEmpty()); assertTrue(source.childLinks(ROOT,-2).isEmpty());
        assertEquals(0,calls.get()); assertEquals(0,source.status().requests());
    }
    @Test void errorsDoNotRetryOrLeakBodiesAndAreNotCached() {
        for (int status:new int[]{401,403,429,500,302}) {
            httpStatus=status; responseBody="untrusted-body-"+KEY;
            var source=source(3); int before=calls.get();
            assertTrue(source.content(ROOT).isEmpty()); assertEquals(before+1,calls.get());
            assertFalse(source.status().problem().contains(KEY));
            assertFalse(source.status().problem().contains("untrusted-body"));
            assertTrue(source.content(ROOT).isEmpty()); assertEquals(before+2,calls.get());
        }
    }
    @Test void malformedAndOversizedBodiesReturnEmptyWithSafeReasons() {
        for (String body:List.of("not-json","null","{}","{\"results\":{}}"," ".repeat(2_000_001))) {
            responseBody=body; var source=source(2); int before=calls.get();
            assertTrue(source.content(ROOT).isEmpty()); assertEquals(before+1,calls.get());
            assertNotNull(source.status().problem()); assertEquals(1,source.status().requests());
        }
    }
    @Test void failedExtractAndWrongUrlNeverBecomeUsableContent() {
        for (String body:List.of("{\"results\":[],\"failed_results\":[{\"error\":\"secret\"}]}",
                "{\"results\":[{\"url\":\"https://else.example/\",\"raw_content\":\"[假資料] wrong page\"}]}")) {
            responseBody=body; var source=source(2);
            assertTrue(source.content(ROOT).isEmpty());
            assertNotNull(source.status().problem()); assertFalse(source.status().problem().contains("secret"));
        }
    }
    @Test void emptyMapIsSuccessfulAndCached() {
        responseBody="{\"results\":[]}"; var source=source(3);
        assertTrue(source.childLinks(ROOT,5).isEmpty()); assertTrue(source.childLinks(ROOT,5).isEmpty());
        assertEquals(1,calls.get()); assertNull(source.status().problem());
        assertEquals(0,source.status().usageReports());
    }
    @Test void cacheExpiresAtConfiguredTtlAndDoesNotSlide() {
        var clock=new CachedWebSearchClientTest.MutableClock();
        var source=source(KEY,5,Duration.ofSeconds(2),Duration.ofSeconds(300),clock);
        source.content(ROOT); clock.now=clock.now.plusSeconds(299); source.content(ROOT+"#part");
        assertEquals(1,calls.get()); clock.now=clock.now.plusSeconds(1); source.content(ROOT);
        assertEquals(2,calls.get());
    }
    @Test void concurrentSamePageSharesOneRequestAndConcurrentDifferentPagesRespectBudget() throws Exception {
        headerDelay=100; var source=source(1); var pool=Executors.newFixedThreadPool(4);
        try {
            var a=pool.submit(() -> source.content(ROOT)); var b=pool.submit(() -> source.content(ROOT));
            assertTrue(a.get().isPresent()); assertTrue(b.get().isPresent()); assertEquals(1,calls.get());
            var futures=List.of(pool.submit(() -> source.content(ROOT+"b")),pool.submit(() -> source.childLinks(ROOT,1)));
            for (var f:futures) f.get(); assertEquals(1,calls.get()); assertEquals(1,source.status().reservedCredits());
        } finally { pool.shutdownNow(); }
    }
    @Test void timeoutCoversHeadersAndResponseBodyAndDoesNotRetry() {
        for (boolean body:new boolean[]{false,true}) {
            headerDelay=body?0:600; bodyDelay=body?600:0;
            var source=source(KEY,2,Duration.ofMillis(150),Duration.ZERO,Clock.systemUTC());
            long start=System.nanoTime(); assertTrue(source.content(ROOT).isEmpty());
            assertTrue(Duration.ofNanos(System.nanoTime()-start).toMillis()<1500);
            assertTrue(source.status().problem().contains("逾時")); assertEquals(1,source.status().requests());
        }
    }
    @Test void interruptedCallerRetainsInterruptFlagWithoutThrowing() {
        var source=source(2); Thread.currentThread().interrupt();
        try { assertTrue(source.content(ROOT).isEmpty()); assertTrue(Thread.currentThread().isInterrupted()); }
        finally { Thread.interrupted(); }
    }

    @Test void concurrentDifferentPagesCannotReserveBeyondTheCreditLimit() throws Exception {
        var source=source(2); var pool=Executors.newFixedThreadPool(6); var go=new CountDownLatch(1);
        try {
            var futures=new ArrayList<Future<Optional<PageContent>>>();
            for (int i=0;i<6;i++) {
                String url=ROOT+"page"+i;
                futures.add(pool.submit(() -> { go.await(); return source.content(url); }));
            }
            go.countDown(); int successes=0;
            for (var f:futures) if (f.get().isPresent()) successes++;
            assertEquals(2,successes); assertEquals(2,calls.get()); assertEquals(2,source.status().reservedCredits());
        } finally { go.countDown(); pool.shutdownNow(); }
    }
    @Test void malformedMapItemsAreFailureNotACachedLeaf() {
        responseBody="{\"results\":[{\"url\":\"https://drama.example/a\"}]}";
        var source=source(3); assertTrue(source.childLinks(ROOT,1).isEmpty());
        assertNotNull(source.status().problem()); source.childLinks(ROOT,1); assertEquals(2,calls.get());
    }

    @Test void officialUsageRefundsTheExcessReservationAndAllowsAnotherRequest() {
        responseBody="{\"results\":[],\"usage\":{\"credits\":0}}";
        var source=source(1);
        source.childLinks(ROOT,10); source.childLinks(ROOT+"other",10);
        assertEquals(2,calls.get()); assertEquals(0,source.status().reservedCredits());
        assertEquals(2,source.status().usageReports());
    }
    @Test void batchExtractUsesOneRequestAndSharesSuccessfulPagesWithTheSinglePageCache() {
        responseBody="{\"results\":[{\"url\":\"https://drama.example/a\",\"raw_content\":\"[假資料] a\"},"
            +"{\"url\":\"https://drama.example/b\",\"raw_content\":\"[假資料] b\"}]}";
        var source=source(1);
        var pages=source.contents(List.of(ROOT+"a",ROOT+"b",ROOT+"a#duplicate"));
        assertEquals(2,pages.size()); assertEquals(1,calls.get());
        assertEquals(2,payload.get().path("urls").size());
        assertTrue(source.content(ROOT+"a").isPresent()); assertEquals(1,calls.get());
        assertEquals(2,source.contents(List.of(ROOT+"b",ROOT+"a")).size()); assertEquals(1,calls.get());
        assertTrue(source.contents(List.of(ROOT+"new")).isEmpty()); assertEquals(1,calls.get());
    }

    @Test void fractionalOfficialUsageIsSummedExactlyBeforeRoundingThePublicCounter() {
        responseBody="{\"results\":[],\"usage\":{\"credits\":0.2}}";
        var source=source(2); source.childLinks(ROOT,10); source.childLinks(ROOT+"b",10);
        assertEquals(2,calls.get()); assertEquals(1,source.status().reservedCredits());
        assertEquals(0,new java.math.BigDecimal("0.4").compareTo(source.status().reportedCredits()));
    }
    @Test void unexpectedlyHigherOfficialUsageIsAccountedAndBlocksTheNextRequest() {
        responseBody="{\"results\":[],\"usage\":{\"credits\":2}}";
        var source=source(1); source.childLinks(ROOT,10); source.childLinks(ROOT+"b",10);
        assertEquals(1,calls.get()); assertEquals(2,source.status().reservedCredits());
    }
    @Test void invalidUsageCannotRefundTheReservation() {
        for(String value:List.of("-1","\"0\"","null")) {
            responseBody="{\"results\":[],\"usage\":{\"credits\":"+value+"}}";
            var source=source(1); int before=calls.get();
            source.childLinks(ROOT,10); source.childLinks(ROOT+"b",10);
            assertEquals(before+1,calls.get()); assertEquals(1,source.status().reservedCredits());
            assertEquals(0,source.status().usageReports());
        }
    }
    @Test void batchReservationUsesFiveUrlsPerCreditAndChunksNeverExceedTwenty() {
        var source=source(1);
        var six=java.util.stream.IntStream.range(0,6).mapToObj(i -> ROOT+"p"+i).toList();
        assertTrue(source.contents(six).isEmpty()); assertEquals(0,calls.get());
        var large=source(10);
        large.contents(java.util.stream.IntStream.range(0,21).mapToObj(i -> ROOT+"p"+i).toList());
        assertEquals(List.of(20,1),batches); assertEquals(2,calls.get());
        assertEquals(5,large.status().reservedCredits());
    }
}
