package com.group12.tvsearch.ai;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/** Bounded process-memory TTL cache. Same-key misses share one load; failures never persist. */
public final class FallbackSearchCache<K,V> {
    public record Loaded<V>(V value, boolean hit) {}
    private record Entry<V>(V value, Instant expires) {}
    private final Map<K, Entry<V>> entries = new LinkedHashMap<>(16, .75f, true);
    private final Map<K, CompletableFuture<V>> flights = new HashMap<>();
    private final Clock clock;
    private final Duration ttl;
    private final int capacity;
    public FallbackSearchCache(Duration ttl, int capacity, Clock clock) {
        if (ttl.isNegative() || capacity < 1) throw new IllegalArgumentException("快取設定無效。");
        this.ttl=ttl; this.capacity=capacity; this.clock=clock;
    }
    /** Cache-only access for batch sources; never starts a load. */
    public synchronized Optional<V> peek(K key) {
        var entry=entries.get(key);
        if(entry==null) return Optional.empty();
        if(!clock.instant().isBefore(entry.expires())) { entries.remove(key); return Optional.empty(); }
        return Optional.of(entry.value());
    }
    public synchronized void put(K key,V value) {
        if(ttl.isZero()) return;
        if(!entries.containsKey(key)) while(entries.size()>=capacity) entries.remove(entries.keySet().iterator().next());
        entries.put(key,new Entry<>(value,clock.instant().plus(ttl)));
    }
    public Loaded<V> get(K key, Supplier<V> loader, Predicate<V> cacheable) {
        if (ttl.isZero()) return new Loaded<>(loader.get(), false);
        CompletableFuture<V> future;
        boolean owner;
        synchronized(this) {
            entries.values().removeIf(e -> !clock.instant().isBefore(e.expires()));
            var entry=entries.get(key);
            if (entry!=null) return new Loaded<>(entry.value(), true);
            future=flights.get(key); owner=future==null;
            if (owner) {
                if (flights.size()>=capacity) throw new IllegalStateException("搜尋快取忙碌，請稍後再試。");
                future=new CompletableFuture<>(); flights.put(key,future);
            }
        }
        if (owner) {
            try {
                V value=loader.get();
                synchronized(this) {
                    if (cacheable.test(value)) {
                        // A put() of this key during the load replaces it in place; evict only for a new key.
                        if(!entries.containsKey(key)) while(entries.size()>=capacity) entries.remove(entries.keySet().iterator().next());
                        entries.put(key,new Entry<>(value,clock.instant().plus(ttl)));
                    }
                    flights.remove(key); future.complete(value);
                }
                return new Loaded<>(value,false);
            } catch(RuntimeException | Error error) {
                synchronized(this) { flights.remove(key); future.completeExceptionally(error); }
                throw error;
            }
        }
        try { return new Loaded<>(future.get(),true); }
        catch(InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException("搜尋已中斷。"); }
        catch(ExecutionException e) { throw new IllegalStateException("搜尋暫時無法使用。"); }
    }
}
