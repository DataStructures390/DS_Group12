package com.group12.tvsearch.fallback;

import com.group12.tvsearch.model.ResultCategory;
import com.group12.tvsearch.model.SearchResult;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiPredicate;
import org.junit.jupiter.api.Test;
import static com.group12.tvsearch.fallback.FallbackTypes.*;
import static org.junit.jupiter.api.Assertions.*;

class FallbackEngineTest {
    static FallbackPolicy policy(int searchLimit) {
        return new FallbackPolicy(2, 2, searchLimit, 100, 3, 45, Duration.ofSeconds(1), Duration.ofSeconds(10));
    }
    static List<SearchResult> rows(String prefix, int count) {
        return java.util.stream.IntStream.range(0, count).mapToObj(i -> new SearchResult(
                "https://search.example/" + prefix + i, "[假資料] Harbor Lights (TV series)", "",
                "TEST_FIXTURE", ResultCategory.SERIES_INFORMATION, 100, 100, 0, 0)).toList();
    }
    static SearchResult row(String url, String title, ResultCategory category) {
        return new SearchResult(url, "[假資料] " + title, "", "TEST_FIXTURE", category, 100, 100, 0, 0);
    }
    static final class Harness {
        Recognition recognition = Recognition.UNRECOGNIZED;
        ActorMatches actors = new ActorMatches(List.of(), false);
        Participation participation = Participation.UNCONFIRMED;
        List<String> aliases = List.of(), suggestions = List.of();
        final Map<String, List<SearchResult>> responses = new HashMap<>();
        final List<String> queries = new CopyOnWriteArrayList<>();
        final AtomicInteger ai = new AtomicInteger(), actorCalls = new AtomicInteger();
        BiPredicate<VerificationQuery, SearchResult> verifier = (query, row) -> true; // synthetic ground truth, never a live default
        FallbackPorts ports() {
            return new FallbackPorts((q, count) -> {
                queries.add(q);
                if (q.equals("fail")) throw new IllegalStateException("SECRET-TEST-KEY");
                return responses.getOrDefault(q, List.of());
            }, q -> aliases, q -> recognition, q -> { actorCalls.incrementAndGet(); return actors; },
                    (q, r) -> verifier.test(q, r), (actor, title) -> participation,
                    q -> { ai.incrementAndGet(); return suggestions; });
        }
        Outcome run(String query) { return run(new Request(query, null, false, 10), policy(11)); }
        Outcome run(Request request, FallbackPolicy policy) { return new FallbackEngine(policy, ports()).search(request); }
    }

    @Test void enoughOriginalResultsStopWithoutExpansionOrAi() {
        var h = new Harness(); h.responses.put("q", rows("original", 3));
        var out = h.run("q");
        assertEquals(Status.RESULTS, out.status());
        assertEquals(List.of("q"), h.queries);
        assertEquals(0, out.aiCalls()); assertEquals(0, h.actorCalls.get());
    }

    @Test void evidencedAliasCanResolveTheSearch() {
        var h = new Harness(); h.aliases = List.of("Breaking Bad");
        h.responses.put("breaking bad", rows("alias", 3));
        var out = h.run("絕命毒師");
        assertEquals(List.of("絕命毒師", "breaking bad"), h.queries);
        assertEquals(0, h.ai.get());
        assertTrue(out.trace().stream().anyMatch(t -> t.stage() == Stage.ALIASES && t.verifiedResults() == 3));
    }

    @Test void actorUsesAtMostThreeTitlesAndNeverInventsAFourthSearch() {
        var h = new Harness(); h.actors = new ActorMatches(List.of(new ActorWork(1, "one"), new ActorWork(2, "two"),
                new ActorWork(3, "three"), new ActorWork(4, "four")), false);
        h.responses.put("three", rows("actor", 3));
        var out = h.run(new Request("actor", null, true, 10), policy(11));
        assertEquals(Status.RESULTS, out.status());
        assertEquals(List.of("actor", "one", "two", "three"), h.queries);
        assertEquals(0, h.ai.get());
    }

    @Test void recognizedTitleHasPriorityOverActorLookupAndDoesNotUseAiWhenInsufficient() {
        var h = new Harness(); h.recognition = Recognition.RECOGNIZED;
        h.run("title");
        assertEquals(0, h.actorCalls.get()); assertEquals(0, h.ai.get());
    }

    @Test void ambiguousTitleOrActorRequiresAChoice() {
        var h = new Harness(); h.recognition = Recognition.AMBIGUOUS;
        assertEquals(Status.AMBIGUOUS, h.run("same name").status());
        assertTrue(h.queries.isEmpty());
        h.recognition = Recognition.UNRECOGNIZED; h.actors = new ActorMatches(List.of(), true);
        assertEquals(Status.AMBIGUOUS, h.run("actor").status());
        assertEquals(0, h.ai.get());
    }

    @Test void relatedTermsRunBeforeAiAndStopWhenEnough() {
        var h = new Harness(); h.responses.put("q 心得", rows("related", 3));
        assertEquals(Status.RESULTS, h.run("q").status());
        assertEquals(List.of("q", "q 心得"), h.queries); assertEquals(0, h.ai.get());
    }

    @Test void irrelevantFruitPagesDoNotSuppressAiAndAiResultsRemainSeparate() {
        var h = new Harness(); h.responses.put("芒果", rows("fruit", 20));
        h.verifier = (q, r) -> q.query().equals("breaking bad");
        h.suggestions = List.of("Breaking Bad"); h.responses.put("breaking bad", rows("candidate", 2));
        var out = h.run("芒果");
        assertEquals(Status.AI_CANDIDATES, out.status()); assertTrue(out.results().isEmpty());
        assertEquals(1, out.aiCalls()); assertEquals(1, out.aiCandidates().size());
        assertEquals("可能是：Breaking Bad（AI 推測）", out.aiCandidates().get(0).label());
    }

    @Test void nonexistentOrAnimatedAiSuggestionsDoNotBecomeResults() {
        var h = new Harness(); h.suggestions = List.of("不存在的劇", "動畫候選");
        h.responses.put("動畫候選", List.of(row("https://anime.example/1", "虛構作品（動畫）", ResultCategory.SERIES_INFORMATION)));
        var out = h.run("劇情描述");
        assertEquals(Status.NO_RESULTS, out.status()); assertTrue(out.aiCandidates().isEmpty());
        assertFalse(out.suggestions().isEmpty()); assertEquals(1, h.ai.get());
    }

    @Test void actorsAiCandidatesCarryUnconfirmedParticipationAndContradictedOnesAreRemoved() {
        var h = new Harness(); h.suggestions = List.of("候選"); h.responses.put("候選", rows("actorai", 1));
        var request = new Request("未辨識演員", null, true, 10);
        var out = h.run(request, policy(11));
        assertEquals("未確認參演", out.aiCandidates().get(0).participation().label());
        h.participation = Participation.REJECTED;
        assertTrue(h.run(request, policy(11)).aiCandidates().isEmpty());
        h.participation = Participation.CONFIRMED;
        assertEquals(Participation.CONFIRMED, h.run(request, policy(11)).aiCandidates().get(0).participation());
    }

    @Test void unavailableRecognitionSkipsAi() {
        var h = new Harness(); h.recognition = Recognition.UNAVAILABLE;
        assertEquals(Status.NO_RESULTS, h.run("q").status()); assertEquals(0, h.ai.get());
    }

    @Test void searchBudgetStopsBeforeSendingAnExtraRequest() {
        var h = new Harness(); h.suggestions = List.of("candidate");
        var out = h.run(new Request("q", null, false, 10), policy(1));
        assertEquals(Status.LIMIT_REACHED, out.status()); assertEquals(1, out.searchCalls());
        assertEquals(1, h.queries.size()); assertEquals(0, h.ai.get());
    }

    @Test void aiIsNotCalledWhenThereIsNoRemainingSearchBudgetToVerifyIt() {
        var h = new Harness(); h.suggestions = List.of("候選");
        var p = new FallbackPolicy(0, 0, 1, 100, 3, 45, Duration.ofSeconds(1), Duration.ofSeconds(10));
        var out = h.run(new Request("q", null, false, 10), p);
        assertEquals(Status.LIMIT_REACHED, out.status()); assertEquals(0, h.ai.get());
    }

    @Test void aKnownActorsWorksDoNotFallThroughToAiWhenWebResultsAreSparse() {
        var h = new Harness(); h.actors = new ActorMatches(List.of(new ActorWork(1, "known title")), false);
        assertEquals(Status.NO_RESULTS, h.run(new Request("actor", null, true, 10), policy(11)).status());
        assertEquals(0, h.ai.get());
    }

    @Test void aMissingParticipationStatusIsExplicitlyUnconfirmed() {
        var h = new Harness(); h.participation = Participation.NOT_APPLICABLE;
        h.suggestions = List.of("候選"); h.responses.put("候選", rows("cast", 1));
        var out = h.run(new Request("actor", null, true, 10), policy(11));
        assertEquals(Participation.UNCONFIRMED, out.aiCandidates().get(0).participation());
    }

    @Test void aiSuggestionsAreClampedToThreeAndEachHasAtMostThreeResults() {
        var h = new Harness(); h.suggestions = List.of("one", "two", "three", "four");
        for (String q : h.suggestions) h.responses.put(q, rows(q, 1));
        var out = h.run("q");
        assertEquals(3, out.aiCandidates().size()); assertEquals(1, out.aiCalls());
        assertTrue(out.aiCandidates().stream().allMatch(c -> c.results().size() == 1));
        assertFalse(h.queries.contains("four"));
    }

    @Test void enoughVerifiedResultsForOneAiCandidateStopRemainingCandidateSearches() {
        var h = new Harness(); h.suggestions = List.of("one", "two"); h.responses.put("one", rows("one", 5));
        var out = h.run("q");
        assertEquals(1, out.aiCandidates().size()); assertEquals(3, out.aiCandidates().get(0).results().size());
        assertFalse(h.queries.contains("two"));
    }

    @Test void scoreThresholdPreventsWeakMatchesFromSatisfyingTheSearch() {
        var h = new Harness(); h.recognition = Recognition.RECOGNIZED;
        h.responses.put("q", List.of(new SearchResult("https://weak.example/a", "[假資料] 真人影集",
                "", "TEST_FIXTURE", ResultCategory.SERIES_INFORMATION, 0, 0, 0, 0)));
        var out = h.run("q");
        assertEquals(Status.NO_RESULTS, out.status()); assertEquals(0, out.verificationCalls());
    }

    @Test void invalidPolicyCannotSilentlyEnableUnlimitedCalls() {
        assertThrows(IllegalArgumentException.class, () -> policy(0));
        assertThrows(IllegalArgumentException.class, () -> new FallbackPolicy(2, 3, 11, 100, 3, 45,
                Duration.ofSeconds(1), Duration.ofSeconds(10)));
        assertThrows(IllegalArgumentException.class, () -> new FallbackPolicy(2, 2, 11, 100, 3, Double.NaN,
                Duration.ofSeconds(1), Duration.ofSeconds(10)));
    }

    @Test void duplicateQueriesIncludingOriginalAndAiAreNeverSentTwice() {
        var h = new Harness(); h.aliases = List.of("Ｑ", "q", "alias"); h.suggestions = List.of("ALIAS", "alias", "q");
        h.run("q");
        assertEquals(h.queries.size(), new java.util.HashSet<>(h.queries).size());
        assertEquals(1, h.ai.get());
    }

    @Test void categoryFilteringAndDeduplicationHappenBeforeEnoughAndTopK() {
        var h = new Harness();
        h.responses.put("q", List.of(
                row("https://discussion.example/a", "Harbor Lights (TV series)", ResultCategory.COMMUNITY_DISCUSSION),
                row("https://wiki.example/a#first", "Harbor Lights (TV series)", ResultCategory.SERIES_INFORMATION),
                row("https://wiki.example/a#second", "Harbor Lights (TV series)", ResultCategory.SERIES_INFORMATION)));
        var out = h.run(new Request("q", ResultCategory.SERIES_INFORMATION, false, 1), policy(11));
        assertEquals(1, out.results().size()); assertEquals(1, out.searchCalls());
        assertEquals(1, out.verificationCalls()); assertEquals(0, out.aiCalls());
    }

    @Test void duplicatePagesCannotMeetTheSufficiencyThreshold() {
        var h = new Harness(); h.recognition = Recognition.RECOGNIZED;
        SearchResult same = rows("same", 1).get(0); h.responses.put("q", List.of(same, same, same));
        var out = h.run("q");
        assertEquals(1, out.results().size()); assertTrue(out.searchCalls() > 1);
    }

    @Test void scopeReviewCanBeRetainedOnlyAfterIndependentVerification() {
        var h = new Harness(); h.responses.put("q", List.of(row("https://ptt.example/a", "老白的選擇",
                ResultCategory.COMMUNITY_DISCUSSION)));
        assertEquals(1, h.run("q").results().size());
        h.verifier = (q, r) -> false;
        assertTrue(h.run("q").results().isEmpty());
    }

    @Test void verificationBudgetAndInvalidUrlsAreHandledBeforeExtraCalls() {
        var h = new Harness(); h.responses.put("q", rows("many", 3));
        var p = new FallbackPolicy(2, 2, 11, 1, 3, 45, Duration.ofSeconds(1), Duration.ofSeconds(10));
        assertEquals(Status.LIMIT_REACHED, h.run(new Request("q", null, false, 10), p).status());
        h.responses.put("q", List.of(row("javascript:alert(1)", "真人影集", ResultCategory.SERIES_INFORMATION)));
        assertEquals(0, h.run("q").verificationCalls());
    }

    @Test void failuresConsumeBudgetStopRetriesAndDoNotLeakExceptions() {
        var h = new Harness(); var out = h.run("fail");
        assertEquals(Status.PROVIDER_ERROR, out.status()); assertEquals(1, out.searchCalls());
        assertEquals(List.of("fail"), h.queries); assertEquals(0, h.ai.get());
        assertFalse(out.toString().contains("SECRET-TEST-KEY"));
    }

    @Test void blankAndLongQueriesDoNotCallAnySource() {
        var h = new Harness();
        assertEquals(Status.EMPTY_QUERY, h.run(" ").status());
        assertEquals(Status.QUERY_TOO_LONG, h.run("x".repeat(301)).status());
        assertTrue(h.queries.isEmpty()); assertEquals(0, h.ai.get());
    }

    @Test void aBlockingAdapterTimesOutAndIsInterrupted() {
        var released = new CountDownLatch(1);
        var h = new Harness(); var base = h.ports();
        var ports = new FallbackPorts((q, n) -> {
            try { new CountDownLatch(1).await(); }
            catch (InterruptedException e) { released.countDown(); Thread.currentThread().interrupt(); }
            return List.of();
        }, base.aliases(), base.recognition(), base.actors(), base.verifyResult(), base.participation(), base.ai());
        var p = new FallbackPolicy(2, 2, 11, 100, 3, 45, Duration.ofMillis(100), Duration.ofSeconds(2));
        var out = assertTimeoutPreemptively(Duration.ofSeconds(3),
                () -> new FallbackEngine(p, ports).search(new Request("q", null, false, 10)));
        assertEquals(Status.TIMEOUT, out.status()); assertEquals(1, out.searchCalls());
        assertDoesNotThrow(() -> assertTrue(released.await(1, java.util.concurrent.TimeUnit.SECONDS)));
    }

    @Test void totalDeadlineAndCallerInterruptionStopWithoutUnboundedWaiting() {
        var h = new Harness();
        var p = new FallbackPolicy(2, 2, 11, 100, 3, 45, Duration.ofSeconds(1), Duration.ofNanos(1));
        assertEquals(Status.TIMEOUT, h.run(new Request("q", null, false, 10), p).status());
        Thread.currentThread().interrupt();
        try { assertEquals(Status.INTERRUPTED, h.run("q").status()); }
        finally { assertTrue(Thread.interrupted()); }
    }

    @Test void outcomeIsImmutableAndCountersResetForEachUserSearch() {
        var h = new Harness(); h.responses.put("q", rows("one", 3)); var engine = new FallbackEngine(policy(11), h.ports());
        var request = new Request("q", null, false, 10);
        var first = engine.search(request); var second = engine.search(request);
        assertEquals(1, first.searchCalls()); assertEquals(1, second.searchCalls());
        assertThrows(UnsupportedOperationException.class, () -> first.results().clear());
        assertThrows(UnsupportedOperationException.class, () -> first.trace().clear());
    }

    @Test void simultaneousUsersDoNotShareResultsOrBudgets() throws Exception {
        var h = new Harness(); h.responses.put("one", rows("one", 3)); h.responses.put("two", rows("two", 3));
        var engine = new FallbackEngine(policy(11), h.ports());
        var callers = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var one = callers.submit(() -> engine.search(new Request("one", null, false, 10)));
            var two = callers.submit(() -> engine.search(new Request("two", null, false, 10)));
            var first = one.get(3, java.util.concurrent.TimeUnit.SECONDS);
            var second = two.get(3, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(1, first.searchCalls()); assertEquals(1, second.searchCalls());
            assertTrue(first.results().stream().allMatch(r -> r.result().url().contains("/one")));
            assertTrue(second.results().stream().allMatch(r -> r.result().url().contains("/two")));
        } finally { callers.shutdownNow(); }
    }

    @Test void actorWorksRetainTvIdsForPerPageEvidenceAndDoNotGuessHomonyms() {
        var h = new Harness(); h.actors = new ActorMatches(List.of(new ActorWork(1396, "known")), false);
        h.responses.put("known", rows("known", 3));
        h.verifier = (q, row) -> q.stage() == Stage.ACTOR && Long.valueOf(1396).equals(q.expectedTvId())
                && q.originalQuery().equals("actor");
        assertEquals(3, h.run("actor").results().size());
        h.actors = new ActorMatches(List.of(new ActorWork(1, "same"), new ActorWork(2, "SAME")), false);
        assertEquals(Status.AMBIGUOUS, h.run("actor").status());
        assertFalse(h.queries.contains("same"));
    }

    @Test void actorIdentityIsAlsoRetainedWhenAddingRelatedTerms() {
        var h = new Harness(); h.actors = new ActorMatches(List.of(new ActorWork(1396, "known")), false);
        h.responses.put("known 心得", rows("relatedactor", 3));
        h.verifier = (q, row) -> q.stage() == Stage.RELATED_TERMS && Long.valueOf(1396).equals(q.expectedTvId());
        var out = h.run("actor");
        assertEquals(Status.RESULTS, out.status()); assertEquals(3, out.results().size());
    }

    @Test void rejectedAiCandidateReportsWhichGateRejectedThePagesWithoutRelaxingVerification() {
        var h = new Harness(); h.suggestions = List.of("候選");
        h.verifier = (q, r) -> false;
        var duplicate = row("https://dup.example/a", "真人影集", ResultCategory.SERIES_INFORMATION);
        h.responses.put("候選", List.of(
                row("javascript:alert(1)", "真人影集", ResultCategory.SERIES_INFORMATION),
                row("https://anime.example/a", "虛構作品（動畫）", ResultCategory.SERIES_INFORMATION),
                row("https://discussion.example/a", "真人影集", ResultCategory.COMMUNITY_DISCUSSION),
                duplicate, duplicate,
                new SearchResult("https://low.example/a", "[假資料] 真人影集", "", "TEST_FIXTURE",
                        ResultCategory.SERIES_INFORMATION, 0, 0, 0, 0)));
        var result = h.run(new Request("獄方", ResultCategory.SERIES_INFORMATION, false, 10), policy(11));
        assertEquals(Status.NO_RESULTS, result.status());
        String details = result.trace().stream().filter(t -> t.stage() == Stage.VERIFY)
                .map(Trace::message).collect(java.util.stream.Collectors.joining("\n"));
        assertTrue(details.contains("無效網址 1")); assertTrue(details.contains("範圍排除 1"));
        assertTrue(details.contains("分類不符 1"));
        assertTrue(details.contains("重複 1")); assertTrue(details.contains("低於分數門檻 1"));
        assertTrue(details.contains("身分／相關性未通過 1")); assertTrue(details.contains("通過 0"));
        assertTrue(result.aiCandidates().isEmpty()); assertEquals(1, result.aiCalls());
    }

    @Test void tracesDistinguishNoAiCandidatesFromCandidatesWithNoSearchResults() {
        var empty = new Harness().run("郁方");
        assertTrue(empty.trace().stream().anyMatch(t -> t.message().contains("清理後候選 0 個")));
        var h = new Harness(); h.suggestions = List.of("候選"); var noPages = h.run("獄方");
        assertTrue(noPages.trace().stream().anyMatch(t -> t.message().contains("清理後候選 1 個")));
        assertTrue(noPages.trace().stream().anyMatch(t -> t.stage() == Stage.VERIFY && t.query().equals("候選")
                && t.message().contains("檢查 0 筆")));
    }
}
