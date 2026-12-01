package com.group12.tvsearch.ai;

/** Whether the query names a known series. Only UNRECOGNIZED may trigger the AI fallback. */
@FunctionalInterface
public interface SeriesRecognizer {
    enum Recognition { RECOGNIZED, UNRECOGNIZED, AMBIGUOUS, UNAVAILABLE }

    Recognition recognize(String query);
}
