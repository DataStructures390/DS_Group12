package com.group12.tvsearch.ai;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Per-process call ceiling for a paid external service. Counted before each request is sent,
 * so failed or timed-out requests also count. Resets only when the application restarts.
 */
public final class CallBudget {
    private final int limit;
    private final AtomicInteger used = new AtomicInteger();

    public CallBudget(int limit) {
        if (limit < 0) throw new IllegalArgumentException("limit must not be negative");
        this.limit = limit;
    }

    /** Reserves one call; false once the ceiling is reached. Safe under concurrent searches. */
    public boolean tryAcquire() {
        while (true) {
            int current = used.get();
            if (current >= limit) return false;
            if (used.compareAndSet(current, current + 1)) return true;
        }
    }

    public int limit() { return limit; }
    public int used() { return used.get(); }
}
