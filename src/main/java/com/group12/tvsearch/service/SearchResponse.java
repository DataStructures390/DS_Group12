package com.group12.tvsearch.service;

import com.group12.tvsearch.model.AiCandidateResult;
import com.group12.tvsearch.model.ScoredSearchResult;
import java.util.List;

/**
 * results are the formal ranked results. aiCandidates are separate "可能是" guesses from the AI
 * fallback, each re-confirmed by web search; aiNotice explains whether and why the AI was used.
 */
public record SearchResponse(
        String query, String status, String message, List<ScoredSearchResult> results,
        List<AiCandidateResult> aiCandidates, String aiNotice) {
    public SearchResponse {
        aiCandidates = aiCandidates == null ? List.of() : List.copyOf(aiCandidates);
    }

    public SearchResponse(String query, String status, String message, List<ScoredSearchResult> results) {
        this(query, status, message, results, List.of(), null);
    }
}
