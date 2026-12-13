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
import org.junit.jupiter.api.Test;

/**
 * Direct tests of the shared TTL / LRU / single-flight cache used by the web search, Tavily page
 * and site ranking caches. The wrappers have their own tests; these pin the cache's own rules.
 */
class FallbackSearchCacheTest {
    static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-13T00:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private static FallbackSearchCache<String, String> cache(int capacity, MutableClock clock) {
        return new FallbackSearchCache<>(Duration.ofSeconds(300), capacity, clock);
    }

    @Test void rejectsNegativeTtlAndCapacityBelowOne() {
        var clock = new MutableClock();
        assertThrows(IllegalArgumentException.class, () -> new FallbackSearchCache<String, String>(Duration.ofSeconds(-1), 2, clock));
        assertThrows(IllegalArgumentException.class, () -> new FallbackSearchCache<String, String>(Duration.ofSeconds(300), 0, clock));
    }

    @Test void secondGetIsAHitAndDoesNotCallTheLoader() {
        var cache = cache(2, new MutableClock());
        var calls = new AtomicInteger();
        var first = cache.get("q", () -> "v" + calls.incrementAndGet(), v -> true);
        var second = cache.get("q", () -> "v" + calls.incrementAndGet(), v -> true);
        assertEquals("v1", first.value());
        assertFalse(first.hit());
        assertEquals("v1", second.value());
        assertTrue(second.hit());
        assertEquals(1, calls.get());
    }

    @Test void entryExpiresAtExactTtlForGetAndPeek() {
        var clock = new MutableClock();
        var cache = cache(2, clock);
        cache.get("q", () -> "v", v -> true);
        clock.now = clock.now.plusSeconds(299);
        assertEquals(Optional.of("v"), cache.peek("q"));
        assertTrue(cache.get("q", () -> "new", v -> true).hit());
        clock.now = clock.now.plusSeconds(1);
        assertEquals(Optional.empty(), cache.peek("q"));
        var reloaded = cache.get("q", () -> "new", v -> true);
        assertFalse(reloaded.hit());
        assertEquals("new", reloaded.value());
    }

    @Test void peekNeverStartsALoad() {
        var cache = cache(2, new MutableClock());
        assertEquals(Optional.empty(), cache.peek("missing"));
        var calls = new AtomicInteger();
        cache.get("missing", () -> "v" + calls.incrementAndGet(), v -> true);
        assertEquals(1, calls.get());
    }

    @Test void valuesThatAreNotCacheableAreReturnedButNotStored() {
        var cache = cache(2, new MutableClock());
        var calls = new AtomicInteger();
        var first = cache.get("q", () -> "failed" + calls.incrementAndGet(), v -> !v.startsWith("failed"));
        assertEquals("failed1", first.value());
        assertFalse(first.hit());
        assertEquals(Optional.empty(), cache.peek("q"));
        assertFalse(cache.get("q", () -> "failed" + calls.incrementAndGet(), v -> !v.startsWith("failed")).hit());
        assertEquals(2, calls.get());
    }

    @Test void zeroTtlCallsTheLoaderEveryTimeAndIgnoresPut() {
        var cache = new FallbackSearchCache<String, String>(Duration.ZERO, 2, new MutableClock());
        var calls = new AtomicInteger();
        assertFalse(cache.get("q", () -> "v" + calls.incrementAndGet(), v -> true).hit());
        assertFalse(cache.get("q", () -> "v" + calls.incrementAndGet(), v -> true).hit());
        assertEquals(2, calls.get());
        cache.put("q", "stored");
        assertEquals(Optional.empty(), cache.peek("q"));
    }

    @Test void capacityEvictsLeastRecentlyUsedNotOldestInserted() {
        var cache = cache(2, new MutableClock());
        cache.get("a", () -> "A", v -> true);
        cache.get("b", () -> "B", v -> true);
        assertTrue(cache.get("a", () -> "A2", v -> true).hit()); // a is now the most recently used
        cache.get("c", () -> "C", v -> true);
        assertEquals(Optional.of("A"), cache.peek("a"));
        assertEquals(Optional.empty(), cache.peek("b"));
        assertEquals(Optional.of("C"), cache.peek("c"));
    }

    @Test void putReplacesAnExistingKeyWithoutEvictingOthers() {
        var clock = new MutableClock();
        var cache = cache(2, clock);
        cache.put("a", "A");
        cache.put("b", "B");
        cache.put("b", "B2");
        assertEquals(Optional.of("A"), cache.peek("a"));
        assertEquals(Optional.of("B2"), cache.peek("b"));
        // Replacing restarts the TTL for that key only.
        clock.now = clock.now.plusSeconds(200);
        cache.put("b", "B3");
        clock.now = clock.now.plusSeconds(100);
        assertEquals(Optional.empty(), cache.peek("a"));
        assertEquals(Optional.of("B3"), cache.peek("b"));
    }

    @Test void putDuringALoadOfTheSameKeyDoesNotEvictAnotherEntry() {
        // TavilyPageSource shares batch results through put() while a single-page load may be running.
        var cache = cache(2, new MutableClock());
        cache.get("a", () -> "A", v -> true);
        var loaded = cache.get("b", () -> { cache.put("b", "from batch"); return "from load"; }, v -> true);
        assertEquals("from load", loaded.value());
        assertEquals(Optional.of("A"), cache.peek("a"));
        assertEquals(Optional.of("from load"), cache.peek("b"));
    }

    @Test void loaderFailureIsRethrownAndNotCached() {
        var cache = cache(2, new MutableClock());
        var boom = new IllegalStateException("boom");
        assertSame(boom, assertThrows(IllegalStateException.class, () -> cache.get("q", () -> { throw boom; }, v -> true)));
        assertEquals(Optional.empty(), cache.peek("q"));
        var retry = cache.get("q", () -> "v", v -> true);
        assertFalse(retry.hit());
        assertEquals("v", retry.value());
    }

    @Test void waiterOnAFailedLoadGetsAGenericErrorAndTheNextCallLoadsAgain() throws Exception {
        var cache = cache(2, new MutableClock());
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var calls = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> owner = pool.submit(() -> cache.get("q", () -> {
                calls.incrementAndGet();
                started.countDown();
                await(release);
                throw new IllegalStateException("secret upstream detail");
            }, v -> true));
            assertTrue(started.await(3, TimeUnit.SECONDS));
            Future<?> waiter = pool.submit(() -> cache.get("q", () -> "never", v -> true));
            waitForWaiter();
            release.countDown();
            var ownerError = assertThrows(ExecutionException.class, owner::get).getCause();
            assertEquals("secret upstream detail", ownerError.getMessage());
            var waiterError = assertThrows(ExecutionException.class, waiter::get).getCause();
            assertInstanceOf(IllegalStateException.class, waiterError);
            assertEquals("搜尋暫時無法使用。", waiterError.getMessage());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertEquals(1, calls.get());
        assertFalse(cache.get("q", () -> "v" + calls.incrementAndGet(), v -> true).hit());
        assertEquals(2, calls.get());
    }

    @Test void tooManyDifferentLoadsInFlightAreRefusedWithoutCallingTheLoader() throws Exception {
        var cache = cache(1, new MutableClock());
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var calls = new AtomicInteger();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<FallbackSearchCache.Loaded<String>> first = pool.submit(() -> cache.get("x", () -> {
                started.countDown();
                await(release);
                return "X";
            }, v -> true));
            assertTrue(started.await(3, TimeUnit.SECONDS));
            var busy = assertThrows(IllegalStateException.class,
                    () -> cache.get("y", () -> "Y" + calls.incrementAndGet(), v -> true));
            assertEquals("搜尋快取忙碌，請稍後再試。", busy.getMessage());
            assertEquals(0, calls.get());
            release.countDown();
            assertEquals("X", first.get(3, TimeUnit.SECONDS).value());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        // Once the flight finishes, a different key can load again.
        assertEquals("Y1", cache.get("y", () -> "Y" + calls.incrementAndGet(), v -> true).value());
    }

    @Test void concurrentCallersOfOneKeyShareASingleLoad() throws Exception {
        var cache = cache(4, new MutableClock());
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var calls = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            Future<FallbackSearchCache.Loaded<String>> owner = pool.submit(() -> cache.get("q", () -> {
                calls.incrementAndGet();
                started.countDown();
                await(release);
                return "shared";
            }, v -> true));
            assertTrue(started.await(3, TimeUnit.SECONDS));
            var waiters = List.of(
                    pool.submit(() -> cache.get("q", () -> "other" + calls.incrementAndGet(), v -> true)),
                    pool.submit(() -> cache.get("q", () -> "other" + calls.incrementAndGet(), v -> true)));
            waitForWaiter();
            release.countDown();
            assertFalse(owner.get(3, TimeUnit.SECONDS).hit());
            for (var waiter : waiters) {
                var loaded = waiter.get(3, TimeUnit.SECONDS);
                assertEquals("shared", loaded.value());
                assertTrue(loaded.hit()); // waiters made no request of their own
            }
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
        assertEquals(1, calls.get());
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(3, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    /**
     * Gives submitted waiters time to reach the shared future. If one is late it simply finds the
     * completed value or loads again, which the call-count assertions would catch.
     */
    private static void waitForWaiter() throws InterruptedException {
        Thread.sleep(200);
    }
}
