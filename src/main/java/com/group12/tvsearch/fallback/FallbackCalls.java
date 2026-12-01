package com.group12.tvsearch.fallback;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import static com.group12.tvsearch.fallback.FallbackTypes.Status;

/** Process-wide bounded pool: even interruption-ignoring adapters cannot spawn unlimited threads. */
final class FallbackCalls {
    private static final ThreadPoolExecutor WORKERS = new ThreadPoolExecutor(4, 4, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(4), task -> {
                Thread thread = new Thread(task, "dramaradar-fallback");
                thread.setDaemon(true);
                return thread;
            });
    static final class Stopped extends RuntimeException {
        final Status status;
        Stopped(Status status) { this.status = status; }
    }
    private FallbackCalls() {}

    static <T> T invoke(Callable<T> action, long nanos) {
        if (Thread.currentThread().isInterrupted()) throw new Stopped(Status.INTERRUPTED);
        if (nanos <= 0) throw new Stopped(Status.TIMEOUT);
        Future<T> future = null;
        try {
            future = WORKERS.submit(action);
            return future.get(nanos, TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            throw new Stopped(Status.TIMEOUT);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Stopped(Status.INTERRUPTED);
        } catch (ExecutionException | java.util.concurrent.RejectedExecutionException e) {
            // Never surface an adapter exception message that might contain credentials.
            throw new Stopped(Status.PROVIDER_ERROR);
        } finally {
            if (future != null && !future.isDone()) future.cancel(true);
            WORKERS.purge();
        }
    }
}
