package com.group12.tvsearch.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class CallBudgetTest {
    @Test void stopsAtLimit() {
        CallBudget budget = new CallBudget(2);
        assertTrue(budget.tryAcquire());
        assertTrue(budget.tryAcquire());
        assertFalse(budget.tryAcquire());
        assertEquals(2, budget.used());
        assertEquals(2, budget.limit());
    }

    @Test void zeroDisablesAndNegativeIsRejected() {
        assertFalse(new CallBudget(0).tryAcquire());
        assertThrows(IllegalArgumentException.class, () -> new CallBudget(-1));
    }

    @Test void neverExceedsLimitUnderConcurrency() throws Exception {
        CallBudget budget = new CallBudget(30);
        AtomicInteger granted = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        for (int i = 0; i < 200; i++) pool.submit(() -> { if (budget.tryAcquire()) granted.incrementAndGet(); });
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals(30, granted.get());
        assertEquals(30, budget.used());
    }
}
