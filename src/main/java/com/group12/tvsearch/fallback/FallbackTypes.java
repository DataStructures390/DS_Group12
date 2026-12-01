package com.group12.tvsearch.fallback;

import com.group12.tvsearch.model.ResultCategory;
import com.group12.tvsearch.model.ScoredSearchResult;
import java.util.List;

/** C-owned contracts; A adapts them to the public API without changing B's contracts. */
public final class FallbackTypes {
    private FallbackTypes() {}
    public enum Recognition { RECOGNIZED, UNRECOGNIZED, AMBIGUOUS, UNAVAILABLE }
    public enum Stage { ORIGINAL, ALIASES, ACTOR, RELATED_TERMS, AI_SUGGEST, VERIFY, DONE }
    public enum Status { RESULTS, AI_CANDIDATES, NO_RESULTS, AMBIGUOUS, EMPTY_QUERY,
        QUERY_TOO_LONG, LIMIT_REACHED, PROVIDER_ERROR, TIMEOUT, INTERRUPTED }
    public enum Participation {
        NOT_APPLICABLE(""), CONFIRMED("已確認參演"), UNCONFIRMED("未確認參演"), REJECTED("參演證據不符");
        private final String label;
        Participation(String label) { this.label = label; }
        public String label() { return label; }
    }
    public record Request(String query, ResultCategory category, boolean actorQuery, int limit) {}
    public record ActorWork(long tvId, String title) {
        public ActorWork {
            if (tvId <= 0 || title == null || title.isBlank()) throw new IllegalArgumentException("演員作品缺少有效 ID 或劇名。");
        }
    }
    public record ActorMatches(List<ActorWork> works, boolean ambiguous) {
        public ActorMatches { works = List.copyOf(works); }
    }
    public record VerificationQuery(String originalQuery, String query, Stage stage, Long expectedTvId) {}
    public record Candidate(String query, List<ScoredSearchResult> results, Participation participation) {
        public Candidate { results = List.copyOf(results); }
        public String label() { return "可能是：" + query + "（AI 推測）"; }
    }
    public record Trace(Stage stage, String query, int verifiedResults, String message) {}
    public record Outcome(Status status, String message, List<ScoredSearchResult> results,
            List<Candidate> aiCandidates, List<Trace> trace, List<String> suggestions,
            int searchCalls, int aiCalls, int verificationCalls) {
        public Outcome {
            results = List.copyOf(results);
            aiCandidates = List.copyOf(aiCandidates);
            trace = List.copyOf(trace);
            suggestions = List.copyOf(suggestions);
        }
    }
}
