package com.group12.tvsearch.service;

import static org.junit.jupiter.api.Assertions.*;

import com.group12.tvsearch.ai.AiSuggester;
import com.group12.tvsearch.ai.AiSuggestionOutcome;
import com.group12.tvsearch.ai.NoOpAiSuggester;
import com.group12.tvsearch.ai.SeriesRecognizer.Recognition;
import com.group12.tvsearch.model.ResultCategory;
import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.model.WebSearchOutcome;
import com.group12.tvsearch.query.QueryProcessor;
import com.group12.tvsearch.ranking.RankingAlgorithm;
import com.group12.tvsearch.ranking.ResultMerger;
import com.group12.tvsearch.sources.WebSearchClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** Minimal AI fallback with fake web search and fake AI; no network. */
class AiFallbackFlowTest {
    @Test void defaultExpansionPlusAiUsesAtMostFiveWebCalls() {
        var web = new FakeWeb(Map.of());
        var fakeAi = ai("A", "B", "C", "D");
        var service = new DefaultSearchService(web, new QueryProcessor(), new ResultMerger(), new RankingAlgorithm(),
            null, Optional.empty(), Optional.empty(), fakeAi, q -> Recognition.UNRECOGNIZED,
            q -> List.of("alias", "another alias"), 1);
        service.search("q", 10);
        assertEquals(List.of("q", "alias", "a", "b", "c"), web.calls);
        assertEquals(1, fakeAi.calls.get());
    }
    @Test void ambiguousSeriesDoesNotCallAi() {
        var web = new FakeWeb(Map.of());
        var ai = ai("Should Not Appear");
        var response = service(web, ai, Recognition.AMBIGUOUS).search("[假資料] 同名劇", 10);
        assertEquals(0, ai.calls.get());
        assertTrue(response.aiCandidates().isEmpty());
        assertTrue(response.aiNotice().contains("多個影集"));
        assertEquals(List.of("[假資料] 同名劇"), web.calls);
    }
    private static SearchResult page(String host, String title) {
        return new SearchResult("https://" + host + "/" + title.hashCode(), "[假資料] " + title, "", "BRAVE",
            ResultCategory.COMMUNITY_DISCUSSION, 100, 100, 70, 0);
    }

    /** Fake web: fixed outcomes per normalized query, records every call. */
    static final class FakeWeb implements WebSearchClient {
        final Map<String, WebSearchOutcome> outcomes;
        final List<String> calls = new ArrayList<>();
        FakeWeb(Map<String, WebSearchOutcome> outcomes) { this.outcomes = outcomes; }
        @Override public List<SearchResult> search(String q, int limit) { return searchOutcome(q, limit).results(); }
        @Override public WebSearchOutcome searchOutcome(String q, int limit) {
            calls.add(q);
            return outcomes.getOrDefault(q, WebSearchOutcome.ok(List.of()));
        }
    }

    static final class FakeAi implements AiSuggester {
        final AtomicInteger calls = new AtomicInteger();
        final AiSuggestionOutcome outcome;
        FakeAi(AiSuggestionOutcome outcome) { this.outcome = outcome; }
        @Override public AiSuggestionOutcome suggest(String q) { calls.incrementAndGet(); return outcome; }
    }

    private static FakeAi ai(String... candidates) {
        return new FakeAi(new AiSuggestionOutcome(List.of(candidates), null, true));
    }

    private static DefaultSearchService service(WebSearchClient web, AiSuggester ai, Recognition recognition) {
        return new DefaultSearchService(web, new QueryProcessor(), new ResultMerger(), new RankingAlgorithm(),
            null, Optional.empty(), Optional.empty(), ai, query -> recognition);
    }

    @Test void recognizedSeriesNeverCallsAi() {
        var web = new FakeWeb(Map.of("breaking bad", WebSearchOutcome.ok(List.of(page("www.ptt.example", "bb")))));
        var fakeAi = ai("Should Not Appear");
        var response = service(web, fakeAi, Recognition.RECOGNIZED).search("Breaking Bad", 10);
        assertEquals("RESULTS_FROM_PROVIDER", response.status());
        assertEquals(0, fakeAi.calls.get());
        assertTrue(response.aiCandidates().isEmpty());
        assertNull(response.aiNotice());
        assertEquals(List.of("breaking bad"), web.calls);
    }

    @Test void unrelatedWebResultsDoNotBlockAiForUnrecognizedQuery() {
        // 芒果: many fruit pages come back, but no series is recognized, so the AI still runs once.
        List<SearchResult> fruit = new ArrayList<>();
        for (int i = 0; i < 15; i++) fruit.add(page("fruit.example", "芒果" + i));
        var web = new FakeWeb(Map.of(
            "芒果", WebSearchOutcome.ok(fruit),
            "mango tv drama", WebSearchOutcome.ok(List.of(page("www.dcard.example", "drama")))));
        var fakeAi = ai("Mango TV Drama", "Nonexistent Show");
        var response = service(web, fakeAi, Recognition.UNRECOGNIZED).search("芒果", 10);
        assertEquals(1, fakeAi.calls.get());
        assertEquals(10, response.results().size());
        assertEquals(1, response.aiCandidates().size());
        assertEquals("可能是：Mango TV Drama（AI 推測）", response.aiCandidates().get(0).label());
        assertTrue(response.aiNotice().contains("不是正式結果"));
        assertEquals(List.of("芒果", "mango tv drama", "nonexistent show"), web.calls);
    }

    @Test void candidatesWithoutResultsAreHiddenAndExplained() {
        var web = new FakeWeb(Map.of());
        var fakeAi = ai("Ghost Show");
        var response = service(web, fakeAi, Recognition.UNRECOGNIZED).search("獄方", 10);
        assertEquals("NO_LIVE_SEARCH", response.status());
        assertTrue(response.aiCandidates().isEmpty());
        assertTrue(response.aiNotice().contains("Ghost Show"));
        assertTrue(response.aiNotice().contains("都沒有找到結果"));
    }

    @Test void candidateResultsAreCappedAndDeduplicated() {
        List<SearchResult> many = new ArrayList<>();
        for (int i = 0; i < 8; i++) many.add(page("www.ptt.example", "pb" + i));
        many.add(many.get(0));
        var web = new FakeWeb(Map.of("prison break", WebSearchOutcome.ok(many)));
        var response = service(web, ai("Prison Break"), Recognition.UNRECOGNIZED).search("獄方", 10);
        assertEquals(DefaultSearchService.MAX_AI_CANDIDATE_RESULTS, response.aiCandidates().get(0).results().size());
    }

    @Test void webFailureSkipsAiAndShowsReason() {
        var web = new FakeWeb(Map.of("獄方", WebSearchOutcome.failed("尚未設定 Brave 金鑰（BRAVE_SEARCH_API_KEY），網頁搜尋未連接。")));
        var fakeAi = ai("Prison Break");
        var response = service(web, fakeAi, Recognition.UNRECOGNIZED).search("獄方", 10);
        assertEquals("NO_LIVE_SEARCH", response.status());
        assertTrue(response.message().contains("BRAVE_SEARCH_API_KEY"));
        assertEquals(0, fakeAi.calls.get());
        assertTrue(response.aiNotice().contains("略過 AI 補救"));
    }

    @Test void budgetFailureDuringCandidateSearchStopsTheLoop() {
        var web = new FakeWeb(Map.of(
            "a", WebSearchOutcome.ok(List.of(page("www.ptt.example", "a"))),
            "b", WebSearchOutcome.failed("本次啟動的 Brave 查詢次數已達上限（30 次）")));
        var response = service(web, ai("A", "B", "C"), Recognition.UNRECOGNIZED).search("q", 10);
        assertEquals(1, response.aiCandidates().size());
        assertTrue(response.aiNotice().contains("上限"));
        assertEquals(List.of("q", "a", "b"), web.calls);
    }

    @Test void unavailableRecognitionCategoryAndDisabledAiDoNotCallAi() {
        var web = new FakeWeb(Map.of());
        var fakeAi = ai("X");
        var unavailable = service(web, fakeAi, Recognition.UNAVAILABLE).search("獄方", 10);
        assertTrue(unavailable.aiNotice().contains("TMDB"));
        var category = service(web, fakeAi, Recognition.UNRECOGNIZED)
            .search("獄方", 10, ResultCategory.PROFESSIONAL_REVIEW);
        assertTrue(category.aiNotice().contains("全部"));
        assertEquals(0, fakeAi.calls.get());
        var disabled = service(web, new NoOpAiSuggester(), Recognition.UNRECOGNIZED).search("獄方", 10);
        assertNull(disabled.aiNotice());
        assertTrue(disabled.aiCandidates().isEmpty());
    }

    @Test void aiProblemIsReportedWithoutCandidates() {
        var fakeAi = new FakeAi(new AiSuggestionOutcome(List.of(), "AI 服務回應請求過多或額度用盡（429）；系統不會自動重試。", true));
        var response = service(new FakeWeb(Map.of()), fakeAi, Recognition.UNRECOGNIZED).search("獄方", 10);
        assertTrue(response.aiNotice().contains("429"));
        assertEquals(1, fakeAi.calls.get());
    }
}
