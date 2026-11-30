package com.group12.tvsearch.model;

import java.util.List;

/**
 * An AI-proposed series name that a fresh web search confirmed has results.
 * Shown apart from the formal results and always labelled as an AI guess.
 */
public record AiCandidateResult(String candidate, String label, List<ScoredSearchResult> results) {
    public AiCandidateResult {
        results = List.copyOf(results);
    }

    public static AiCandidateResult of(String candidate, List<ScoredSearchResult> results) {
        return new AiCandidateResult(candidate, "可能是：" + candidate + "（AI 推測）", results);
    }
}
