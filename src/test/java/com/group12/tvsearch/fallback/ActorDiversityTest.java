package com.group12.tvsearch.fallback;

import com.group12.tvsearch.model.ResultCategory;
import com.group12.tvsearch.model.SearchResult;
import java.util.List;
import org.junit.jupiter.api.Test;
import static com.group12.tvsearch.fallback.FallbackEngineTest.*;
import static com.group12.tvsearch.fallback.FallbackTypes.*;
import static org.junit.jupiter.api.Assertions.*;

class ActorDiversityTest {
    private Harness actor() {
        var h = new Harness();
        // Order is supplied by B (main roles first, then year); C must not reorder it.
        h.actors = new ActorMatches(List.of(new ActorWork(1, "one"), new ActorWork(2, "two"),
                new ActorWork(3, "three"), new ActorWork(4, "four")), false);
        return h;
    }
    private Outcome run(Harness h, int budget, int limit) {
        return h.run(new Request("actor", null, true, limit), policy(budget));
    }
    private SearchResult page(String path, double score) {
        return new SearchResult("https://search.example/" + path, "[假資料] 真人影集", "",
                "TEST_FIXTURE", ResultCategory.SERIES_INFORMATION, score, score, score, score);
    }
    private List<String> paths(Outcome out) {
        return out.results().stream().map(r -> r.result().url().replace("https://search.example/", "")).toList();
    }

    @Test void searchesAllThreeWorksBeforeStoppingAndPromotesOnePerWorkThenFillsByScore() {
        var h = actor();
        h.responses.put("one", List.of(page("one-low", 60), page("one-best", 65), page("one-extra", 62)));
        h.responses.put("two", List.of(page("two-best", 95), page("two-extra", 90)));
        h.responses.put("three", List.of(page("three", 80)));
        var out = run(h, 6, 5);
        assertEquals(List.of("actor", "one", "two", "three"), h.queries);
        assertEquals(List.of("one-best", "two-best", "three", "two-extra", "one-extra"), paths(out));
        assertEquals(List.of(65d, 95d, 80d, 90d, 62d), out.results().stream().map(r -> r.score()).toList());
        assertEquals(Status.RESULTS, out.status()); assertEquals(0, out.aiCalls());
    }

    @Test void originalResultsCannotPrematurelyStopAnActorQuery() {
        var h = actor(); h.responses.put("actor", rows("original", 3));
        h.responses.put("one", List.of(page("one", 50)));
        h.responses.put("two", List.of(page("two", 55)));
        h.responses.put("three", List.of(page("three", 60)));
        var out = run(h, 6, 4);
        assertEquals(List.of("actor", "one", "two", "three"), h.queries);
        assertEquals(List.of("one", "two", "three", "original0"), paths(out));
    }

    @Test void emptyWorksAreSkippedAndInsufficientBudgetReturnsOnlyActualPages() {
        var h = actor(); h.responses.put("one", rows("one", 2));
        h.responses.put("three", rows("three", 2));
        var out = run(h, 4, 10);
        assertEquals(List.of("one0", "three0", "one1", "three1"), paths(out));
        assertEquals(4, out.searchCalls()); assertFalse(h.queries.contains("four"));
    }

    @Test void lowerBudgetPreservesFirstWorkWithoutSearchingSecond() {
        var h = actor(); h.responses.put("one", rows("one", 3));
        var out = run(h, 2, 10);
        assertEquals(Status.LIMIT_REACHED, out.status());
        assertEquals(List.of("actor", "one"), h.queries);
        assertEquals(3, out.results().size()); assertEquals(0, out.aiCalls());
    }

    @Test void actorSearchesShareAHardSixCallCapEvenIfGeneralPolicyAllowsMore() {
        var h = actor(); h.aliases = List.of("alias-one", "alias-two");
        h.responses.put("three", List.of(page("three", 80)));
        var out = run(h, 20, 10);
        assertEquals(List.of("actor", "alias-one", "alias-two", "one", "two", "three"), h.queries);
        assertEquals(6, out.searchCalls()); assertEquals(Status.LIMIT_REACHED, out.status());
        assertEquals(List.of("three"), paths(out)); assertEquals(0, out.aiCalls());
    }

    @Test void repeatedUrlsAppearOnceAndRetainHighestScoringVersion() {
        var h = actor();
        h.responses.put("one", List.of(page("shared#first", 60), page("one", 55)));
        h.responses.put("two", List.of(page("shared#second", 95), page("two", 90)));
        h.responses.put("three", List.of(page("three", 80)));
        var out = run(h, 6, 10);
        assertEquals(List.of("shared#second", "two", "three", "one"), paths(out));
        assertEquals(95d, out.results().get(0).score());
    }

    @Test void oneResultLimitStillSearchesThreeWorksAndHonorsBOrder() {
        var h = actor(); h.responses.put("one", List.of(page("one", 50)));
        h.responses.put("two", List.of(page("two", 95)));
        h.responses.put("three", List.of(page("three", 80)));
        var out = run(h, 6, 1);
        assertEquals(List.of("one"), paths(out)); assertEquals(4, out.searchCalls());
    }

    @Test void onlyPagesVerifiedAgainstExpectedTvIdEnterEachGroup() {
        var h = actor();
        h.responses.put("one", List.of(page("one", 60), page("unrelated", 99)));
        h.responses.put("two", List.of(page("two", 90)));
        h.responses.put("three", List.of(page("three", 80)));
        h.verifier = (q, row) -> q.expectedTvId() != null
                && row.url().endsWith(switch (q.expectedTvId().intValue()) {
                    case 1 -> "one"; case 2 -> "two"; default -> "three";
                });
        assertEquals(List.of("one", "two", "three"), paths(run(h, 6, 10)));
    }

    @Test void providerFailureKeepsPreviouslyVerifiedWorkPages() {
        var h = actor(); h.actors = new ActorMatches(List.of(new ActorWork(1, "one"), new ActorWork(2, "fail")), false);
        h.responses.put("one", rows("one", 3));
        var out = run(h, 6, 10);
        assertEquals(Status.PROVIDER_ERROR, out.status()); assertEquals(3, out.results().size());
        assertEquals(3, out.searchCalls()); assertEquals(0, out.aiCalls());
    }

    @Test void nonActorQueriesKeepExistingScoreOrderAndEarlyStop() {
        var h = actor(); h.recognition = Recognition.RECOGNIZED;
        h.responses.put("actor", List.of(page("low", 60), page("high", 95), page("middle", 80)));
        var out = run(h, 6, 10);
        assertEquals(List.of("high", "middle", "low"), paths(out));
        assertEquals(1, out.searchCalls()); assertEquals(0, h.actorCalls.get());
    }

    @Test void chineseNameWithoutActorEvidenceKeepsAiGuessesSeparateAndUnconfirmed() {
        var h = new Harness(); h.suggestions = List.of("候選");
        h.responses.put("候選", rows("guess", 3));
        var out = h.run(new Request("郁方", null, true, 10), policy(6));
        assertEquals(Status.AI_CANDIDATES, out.status()); assertTrue(out.results().isEmpty());
        assertEquals(Participation.UNCONFIRMED, out.aiCandidates().get(0).participation());
        assertTrue(out.aiCandidates().get(0).label().contains("AI 推測"));
    }
}
