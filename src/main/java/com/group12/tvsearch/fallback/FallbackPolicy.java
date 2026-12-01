package com.group12.tvsearch.fallback;

import java.time.Duration;
import java.util.Objects;

/** Explicit integration settings; A must choose values, there is no implicit live configuration. */
public record FallbackPolicy(int maxAliasQueries, int maxRelatedQueries, int maxSearchCalls,
        int maxVerificationCalls, int requiredResults, double minimumScore,
        Duration callTimeout, Duration totalTimeout) {
    public static final int MAX_ACTOR_TITLES = 3;
    public static final int MAX_QUERY_CHARS = 300;
    public FallbackPolicy {
        Objects.requireNonNull(callTimeout);
        Objects.requireNonNull(totalTimeout);
        if (maxAliasQueries < 0 || maxAliasQueries > 5 || maxRelatedQueries < 0 || maxRelatedQueries > 2
                || maxSearchCalls < 1 || maxSearchCalls > 20 || maxVerificationCalls < 1
                || maxVerificationCalls > 1_000 || requiredResults < 1 || requiredResults > 50
                || !Double.isFinite(minimumScore) || minimumScore < 0 || minimumScore > 100
                || callTimeout.isNegative() || callTimeout.isZero() || callTimeout.compareTo(Duration.ofMinutes(1)) > 0
                || totalTimeout.isNegative() || totalTimeout.isZero() || totalTimeout.compareTo(Duration.ofMinutes(5)) > 0)
            throw new IllegalArgumentException("補救流程的次數、分數或逾時設定無效。");
    }
}
