package com.group12.tvsearch.ai;

import java.util.List;

/**
 * Candidate series names or keywords from the AI, never URLs or rankings.
 * problem is a user-facing reason when no request was made or it failed; requested says
 * whether an HTTP request was actually sent.
 */
public record AiSuggestionOutcome(List<String> candidates, String problem, boolean requested) {
    public AiSuggestionOutcome {
        candidates = List.copyOf(candidates);
    }

    public static AiSuggestionOutcome skipped(String problem) {
        return new AiSuggestionOutcome(List.of(), problem, false);
    }
}
