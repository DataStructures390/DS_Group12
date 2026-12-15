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
        List<AiCandidateResult> aiCandidates, String aiNotice,
        List<com.group12.tvsearch.fallback.FallbackTypes.Trace> trace,
        com.group12.tvsearch.model.ActorSearchResult actor,
        com.group12.tvsearch.model.SearchDiagnostics diagnostics,
        List<com.group12.tvsearch.model.SeriesCandidate> seriesCandidates,
        List<com.group12.tvsearch.model.RelatedKeyword> relatedKeywords,
        List<com.group12.tvsearch.model.OutOfScopeResult> outOfScope,
        List<com.group12.tvsearch.model.CharacterHint> characterHints) {
    public SearchResponse(String query,String status,String message,List<ScoredSearchResult> results,
            List<AiCandidateResult> aiCandidates,String aiNotice,List<com.group12.tvsearch.fallback.FallbackTypes.Trace> trace,
            com.group12.tvsearch.model.ActorSearchResult actor,com.group12.tvsearch.model.SearchDiagnostics diagnostics,
            List<com.group12.tvsearch.model.SeriesCandidate> seriesCandidates,List<com.group12.tvsearch.model.RelatedKeyword> relatedKeywords,
            List<com.group12.tvsearch.model.OutOfScopeResult> outOfScope) {
        this(query,status,message,results,aiCandidates,aiNotice,trace,actor,diagnostics,seriesCandidates,relatedKeywords,outOfScope,List.of());
    }
    public SearchResponse(String query,String status,String message,List<ScoredSearchResult> results,
            List<AiCandidateResult> aiCandidates,String aiNotice,List<com.group12.tvsearch.fallback.FallbackTypes.Trace> trace,
            com.group12.tvsearch.model.ActorSearchResult actor,com.group12.tvsearch.model.SearchDiagnostics diagnostics,
            List<com.group12.tvsearch.model.SeriesCandidate> seriesCandidates,List<com.group12.tvsearch.model.RelatedKeyword> relatedKeywords) {
        this(query,status,message,results,aiCandidates,aiNotice,trace,actor,diagnostics,seriesCandidates,relatedKeywords,List.of());
    }
    public SearchResponse(String query,String status,String message,List<ScoredSearchResult> results,
            List<AiCandidateResult> aiCandidates,String aiNotice,List<com.group12.tvsearch.fallback.FallbackTypes.Trace> trace,
            com.group12.tvsearch.model.ActorSearchResult actor,com.group12.tvsearch.model.SearchDiagnostics diagnostics,
            List<com.group12.tvsearch.model.SeriesCandidate> seriesCandidates) {
        this(query,status,message,results,aiCandidates,aiNotice,trace,actor,diagnostics,seriesCandidates,List.of());
    }
    public SearchResponse(String query,String status,String message,List<ScoredSearchResult> results,
            List<AiCandidateResult> aiCandidates,String aiNotice,List<com.group12.tvsearch.fallback.FallbackTypes.Trace> trace,
            com.group12.tvsearch.model.ActorSearchResult actor,com.group12.tvsearch.model.SearchDiagnostics diagnostics) {
        this(query,status,message,results,aiCandidates,aiNotice,trace,actor,diagnostics,List.of());
    }
    public SearchResponse(String query, String status, String message, List<ScoredSearchResult> results,
            List<AiCandidateResult> aiCandidates, String aiNotice) {
        this(query,status,message,results,aiCandidates,aiNotice,List.of(),
            com.group12.tvsearch.model.ActorSearchResult.empty(),com.group12.tvsearch.model.SearchDiagnostics.empty());
    }
    public SearchResponse {
        aiCandidates = aiCandidates == null ? List.of() : List.copyOf(aiCandidates);
        results = List.copyOf(results);
        trace = List.copyOf(trace);
        seriesCandidates=List.copyOf(seriesCandidates);
        relatedKeywords=List.copyOf(relatedKeywords);
        characterHints=characterHints==null?List.of():List.copyOf(characterHints);
        outOfScope=outOfScope==null?List.of():List.copyOf(outOfScope);
    }

    public SearchResponse(String query, String status, String message, List<ScoredSearchResult> results) {
        this(query, status, message, results, List.of(), null);
    }
}
