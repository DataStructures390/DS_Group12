package com.group12.tvsearch.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * Direct contract tests for the shared in-memory cache used by fallback snapshots, the web search
 * cache, site ranking and Tavily page contents. Values are plain strings; nothing touches the network.
 */
class FallbackSearchCacheTest {
    static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-09T00:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private static Supplier<String> counting(AtomicInteger calls, String value) {
        return () -> { calls.incrementAndGet(); return value; };
    }

    @Test void rejectsNegativeTtlAndCapacityBelowOne() {
        assertThrows(IllegalArgumentException.class,
                () -> new FallbackSearchCache<String, String>(Duration.ofSeconds(-1), 1, Clock.systemUTC()));
        assertThrows(IllegalArgumentException.class,
                () -> new FallbackSearchCache<String, String>(Duration.ofSeconds(10), 0, Clock.systemUTC()));
        assertDoesNotThrow(() -> new FallbackSearchCache<String, String>(Duration.ZERO, 1, Clock.systemUTC()));
    }

    @Test void getHitsUntilTheExactExpiryInstant() {
        var clock = new MutableClock();
        var cache = new FallbackSearchCache<String, String>(Duration.ofSeconds(300), 4, clock);
        var calls = new AtomicInteger();
        var first = cache.get("q", counting(calls, "v1"), v -> true);
        assertEquals(new FallbackSearchCache.Loaded<>("v1", false), first);

        clock.now = clock.now.plusSeconds(299);
        assertEquals(new FallbackSearchCache.Loaded<>("v1", true), cache.get("q", counting(calls, "v2"), v -> true));
        assertEquals(1, calls.get());

        clock.now = clock.now.plusSeconds(1);
        assertEquals(new FallbackSearchCache.Loaded<>("v2", false), cache.get("q", counting(calls, "v2"), v -> true));
        assertEquals(2, calls.get());
    }

    @Test void valuesRejectedByTheCacheablePredicateAreReturnedButNotStored() {
        var cache = new FallbackSearchCache<String, String>(Duration.ofSeconds(300), 4, new MutableClock());
        var calls = new AtomicInteger();
        assertEquals("failed", cache.get("q", counting(calls, "failed"), v -> !v.equals("failed")).value());
        assertTrue(cache.peek("q").isEmpty());
        assertFalse(cache.get("q", counting(calls, "ok"), v -> !v.equals("failed")).hit());
        assertEquals(2, calls.get());
        assertEquals(Optional.of("ok"), cache.peek("q"));
    }

    @Test void loaderFailureIsRethrownAndNeverCached() {
        var cache = new FallbackSearchCache<String, String>(Duration.ofSeconds(300), 1, new MutableClock());
        var boom = new IllegalStateException("429");
        var thrown = assertThrows(IllegalStateException.class, () -> cache.get("q", () -> { throw boom; }, v -> true));
        assertSame(boom, thrown);
        assertTrue(cache.peek("q").isEmpty());
        // The failed load left no in-flight marker: with capacity 1 a new load still starts.
        var calls = new AtomicInteger();
        assertFalse(cache.get("q", counting(calls, "v"), v -> true).hit());
        assertEquals(1, calls.get());
    }

    @Test void zeroTtlDisablesCachingForGetAndPut() {
        var cache = new FallbackSearchCache<String, String>(Duration.ZERO, 2, new MutableClock());
        var calls = new AtomicInteger();
        assertFalse(cache.get("q", counting(calls, "v"), v -> true).hit());
        assertFalse(cache.get("q", counting(calls, "v"), v -> true).hit());
        assertEquals(2, calls.get());
        cache.put("q", "v");
        assertTrue(cache.peek("q").isEmpty());
    }

    @Test void peekNeverLoadsAndTreatsTheExpiryInstantAsGone() {
        var clock = new MutableClock();
        var cache = new FallbackSearchCache<String, String>(Duration.ofSeconds(60), 2, clock);
        assertTrue(cache.peek("missing").isEmpty());
        cache.put("a", "page");
        clock.now = clock.now.plusSeconds(59);
        assertEquals(Optional.of("page"), cache.peek("a"));
        clock.now = clock.now.plusSeconds(1);
        assertTrue(cache.peek("a").isEmpty());
    }

    @Test void putEntriesAreServedByGetWithoutLoading() {
        var cache = new FallbackSearchCache<String, String>(Duration.ofSeconds(60), 2, new MutableClock());
        cache.put("a", "batch");
        var calls = new AtomicInteger();
        assertEquals(new FallbackSearchCache.Loaded<>("batch", true), cache.get("a", counting(calls, "single"), v -> true));
        assertEquals(0, calls.get());
    }

    @Test void putEvictsTheLeastRecentlyUsedEntryButReplacingAKeyEvictsNothing() {
        var cache = new FallbackSearchCache<String, String>(Duration.ofSeconds(60), 2, new MutableClock());
        cache.put("a", "1");
        cache.put("b", "2");
        cache.put("b", "2b");                       // same key: no eviction
        assertEquals(Optional.of("1"), cache.peek("a")); // touching "a" makes "b" the oldest
        cache.put("c", "3");
        assertTrue(cache.peek("b").isEmpty());
        assertEquals(Optional.of("1"), cache.peek("a"));
        assertEquals(Optional.of("3"), cache.peek("c"));
    }

    @Test void putRestartsTheTtlOfAnExistingKey() {
        var clock = new MutableClock();
        var cache = new FallbackSearchCache<String, String>(Duration.ofSeconds(60), 2, clock);
        cache.put("a", "old");
        clock.now = clock.now.plusSeconds(50);
        cache.put("a", "new");
        clock.now = clock.now.plusSeconds(50);
        assertEquals(Optional.of("new"), cache.peek("a"));
    }

    @Test void getEvictsTheLeastRecentlyUsedEntryAtCapacity() {
        var cache = new FallbackSearchCache<String, String>(Duration.ofSeconds(60), 2, new MutableClock());
        var calls = new AtomicInteger();
        cache.get("a", counting(calls, "A"), v -> true);
        cache.get("b", counting(calls, "B"), v -> true);
        assertTrue(cache.get("a", counting(calls, "A"), v -> true).hit()); // "b" is now the oldest
        cache.get("c", counting(calls, "C"), v -> true);
        assertEquals(List.of(true, false, true),
                List.of(cache.peek("a").isPresent(), cache.peek("b").isPresent(), cache.peek("c").isPresent()));
        assertEquals(3, calls.get());
    }

    @Test void concurrentCallersOfOneKeyShareASingleLoad() throws Exception {
        var cache = new FallbackSearchCache<String, String>(Duration.ofSeconds(60), 2, Clock.systemUTC());
        var calls = new AtomicInteger();
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        Supplier<String> slow = () -> {
            calls.incrementAndGet();
            started.countDown();
            await(release);
            return "v";
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<FallbackSearchCache.Loaded<String>> owner = pool.submit(() -> cache.get("q", slow, v -> true));
            assertTrue(started.await(3, TimeUnit.SECONDS));
            Future<FallbackSearchCache.Loaded<String>> waiter = pool.submit(() -> cache.get("q", slow, v -> true));
            waitUntilBlocked(waiter);
            release.countDown();
            assertEquals(new FallbackSearchCache.Loaded<>("v", false), owner.get(3, TimeUnit.SECONDS));
            assertEquals(new FallbackSearchCache.Loaded<>("v", true), waiter.get(3, TimeUnit.SECONDS));
            assertEquals(1, calls.get());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test void waitersOfAFailedSharedLoadGetAGenericErrorAndNothingIsCached() throws Exception {
        var cache = new FallbackSearchCache<String, String>(Duration.ofSeconds(60), 2, Clock.systemUTC());
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        Supplier<String> failing = () -> {
            started.countDown();
            await(release);
            throw new IllegalStateException("upstream 500");
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var owner = pool.submit(() -> cache.get("q", failing, v -> true));
            assertTrue(started.await(3, TimeUnit.SECONDS));
            var waiter = pool.submit(() -> cache.get("q", failing, v -> true));
            waitUntilBlocked(waiter);
            release.countDown();
            var ownerError = assertThrows(ExecutionException.class, () -> owner.get(3, TimeUnit.SECONDS));
            assertEquals("upstream 500", ownerError.getCause().getMessage());
            var waiterError = assertThrows(ExecutionException.class, () -> waiter.get(3, TimeUnit.SECONDS));
            assertInstanceOf(IllegalStateException.class, waiterError.getCause());
            assertEquals("搜尋暫時無法使用。", waiterError.getCause().getMessage());
            assertTrue(cache.peek("q").isEmpty());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test void refusesNewKeysWhileCapacityManyLoadsAreInFlight() throws Exception {
        var cache = new FallbackSearchCache<String, String>(Duration.ofSeconds(60), 1, Clock.systemUTC());
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            var owner = pool.submit(() -> cache.get("a", () -> { started.countDown(); await(release); return "A"; }, v -> true));
            assertTrue(started.await(3, TimeUnit.SECONDS));
            var calls = new AtomicInteger();
            var busy = assertThrows(IllegalStateException.class, () -> cache.get("b", counting(calls, "B"), v -> true));
            assertEquals("搜尋快取忙碌，請稍後再試。", busy.getMessage());
            assertEquals(0, calls.get());
            release.countDown();
            assertEquals("A", owner.get(3, TimeUnit.SECONDS).value());
            // Once the load finishes the slot is free again.
            assertEquals("B", cache.get("b", counting(calls, "B"), v -> true).value());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(3, TimeUnit.SECONDS)) throw new AssertionError("test latch timed out");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    /** Gives the second caller time to reach the shared future; it cannot finish before release. */
    private static void waitUntilBlocked(Future<?> waiter) throws InterruptedException {
        Thread.sleep(100);
        assertFalse(waiter.isDone());
    }
}
