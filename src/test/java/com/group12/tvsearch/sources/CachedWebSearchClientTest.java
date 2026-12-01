package com.group12.tvsearch.sources;
import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.model.WebSearchOutcome;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.Test;
class CachedWebSearchClientTest {
    static class MutableClock extends Clock {
        Instant now=Instant.parse("2026-12-02T00:00:00Z");
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId z) { return this; }
        public Instant instant() { return now; }
    }
    @Test void normalizedQueryHitsUntilExactExpiryAndDoesNotSlide() {
        var clock=new MutableClock(); var calls=new AtomicInteger();
        var cache=new CachedWebSearchClient((q,n) -> { calls.incrementAndGet(); return List.of(); },Duration.ofSeconds(300),2,clock);
        assertFalse(cache.searchOutcome("  Breaking  Bad ",50).cacheHit());
        clock.now=clock.now.plusSeconds(299);
        assertTrue(cache.searchOutcome("breaking bad",50).cacheHit());
        assertEquals(1,calls.get());
        clock.now=clock.now.plusSeconds(1);
        assertFalse(cache.searchOutcome("breaking bad",50).cacheHit());
        assertEquals(2,calls.get());
    }
    @Test void failuresNeverCacheAndZeroDisablesCache() {
        var calls=new AtomicInteger();
        WebSearchClient failed=new WebSearchClient() {
            public List<com.group12.tvsearch.model.SearchResult> search(String q,int n) { return List.of(); }
            public WebSearchOutcome searchOutcome(String q,int n) { calls.incrementAndGet(); return WebSearchOutcome.failed("429"); }
        };
        var cache=new CachedWebSearchClient(failed,Duration.ofSeconds(300),2,Clock.systemUTC());
        assertTrue(cache.searchOutcome("q",50).failed()); cache.searchOutcome("q",50);
        assertEquals(2,calls.get());
        var disabled=new CachedWebSearchClient((q,n) -> { calls.incrementAndGet(); return List.of(); },Duration.ZERO,2,Clock.systemUTC());
        disabled.search("q",50); disabled.search("q",50); assertEquals(4,calls.get());
    }
    @Test void boundedCapacityEvictsLeastRecentlyUsed() {
        var calls=new AtomicInteger();
        var cache=new CachedWebSearchClient((q,n) -> { calls.incrementAndGet(); return List.of(); },Duration.ofSeconds(300),1,Clock.systemUTC());
        cache.search("a",50); cache.search("b",50); cache.search("a",50); assertEquals(3,calls.get());
    }
    @Test void concurrentSameQuerySharesOneRequest() throws Exception {
        var calls=new AtomicInteger(); var started=new CountDownLatch(1); var release=new CountDownLatch(1);
        var cache=new CachedWebSearchClient((q,n) -> {
            calls.incrementAndGet(); started.countDown();
            try { assertTrue(release.await(3,TimeUnit.SECONDS)); } catch(InterruptedException e) { throw new AssertionError(e); }
            return List.of();
        },Duration.ofSeconds(300),2,Clock.systemUTC());
        var pool=Executors.newFixedThreadPool(2);
        try {
            var first=pool.submit(() -> cache.searchOutcome("q",50));
            assertTrue(started.await(3,TimeUnit.SECONDS));
            var second=pool.submit(() -> cache.searchOutcome("q",50)); release.countDown();
            assertFalse(first.get().cacheHit()); assertTrue(second.get().cacheHit()); assertEquals(1,calls.get());
        } finally { release.countDown(); pool.shutdownNow(); }
    }
}
