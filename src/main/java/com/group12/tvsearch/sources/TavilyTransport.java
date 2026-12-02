package com.group12.tvsearch.sources;

import java.util.Optional;
import java.util.function.IntConsumer;

@FunctionalInterface
public interface TavilyTransport {
    Optional<String> fetch(String normalizedQuery, int count);

    default Optional<String> fetchMeasured(String query, int count, IntConsumer onRequest) {
        return fetch(query, count);
    }
}
