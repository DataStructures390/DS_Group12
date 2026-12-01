package com.group12.tvsearch.service;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.model.ResultCategory;
import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.query.QueryProcessor;
import com.group12.tvsearch.ranking.RankingAlgorithm;
import com.group12.tvsearch.ranking.ResultMerger;
import com.group12.tvsearch.sources.NoOpWebSearchClient;
import java.util.List;
import org.junit.jupiter.api.Test;

class DefaultSearchServiceTest {
    private DefaultSearchService expanding(com.group12.tvsearch.sources.WebSearchClient web,
            com.group12.tvsearch.query.KeywordExpander expander, int extra) {
        return new DefaultSearchService(web, new QueryProcessor(), new ResultMerger(), new RankingAlgorithm(),
            null, java.util.Optional.empty(), java.util.Optional.empty(), new com.group12.tvsearch.ai.NoOpAiSuggester(),
            q -> com.group12.tvsearch.ai.SeriesRecognizer.Recognition.UNAVAILABLE, expander, extra);
    }

    @Test void expansionUsesCheckedBeanAndKeepsHigherScoringDuplicate() throws Exception {
        var calls = new java.util.ArrayList<String>();
        var original = new SearchResult("https://show.example/a", "[假資料] original", "", "BRAVE",
            ResultCategory.SERIES_INFORMATION, 10, 10, 0, 0);
        var expanded = new SearchResult("https://SHOW.example:443/a#cast", "[假資料] expanded", "", "BRAVE",
            ResultCategory.SERIES_INFORMATION, 100, 100, 0, 0);
        var service = expanding((q, limit) -> {
            calls.add(q); return List.of(q.equals("絕命毒師") ? original : expanded);
        }, new com.group12.tvsearch.alias.AliasKeywordExpander(com.group12.tvsearch.alias.AliasCatalog.fromClasspath()), 1);
        var response = service.search("絕命毒師", 10);
        assertEquals(List.of("絕命毒師", "breaking bad"), calls);
        assertEquals(List.of(expanded), response.results().stream().map(r -> r.result()).toList());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {0, 1, 2, 5})
    void expansionIsBoundedAndDoesNotRepeatOriginalOrDuplicateTerms(int extra) {
        var calls = new java.util.ArrayList<String>();
        var service = expanding((q, limit) -> { calls.add(q); return List.of(); },
            q -> List.of("q", " ", " A ", "a", "B", "C", "D", "E", "F"), extra);
        service.search("q", 10);
        assertEquals(1 + extra, calls.size());
        assertEquals(calls.size(), new java.util.HashSet<>(calls).size());
    }

    @Test void failedExpansionRetainsOriginalResultsAndDoesNotRetry() {
        var calls = new java.util.ArrayList<String>();
        var page = new SearchResult("https://show.example/a", "[假資料] original", "", "BRAVE",
            ResultCategory.SERIES_INFORMATION, 100, 100, 0, 0);
        com.group12.tvsearch.sources.WebSearchClient web = new com.group12.tvsearch.sources.WebSearchClient() {
            public List<SearchResult> search(String q, int limit) { throw new AssertionError(); }
            public com.group12.tvsearch.model.WebSearchOutcome searchOutcome(String q, int limit) {
                calls.add(q);
                return q.equals("q") ? com.group12.tvsearch.model.WebSearchOutcome.ok(List.of(page))
                    : com.group12.tvsearch.model.WebSearchOutcome.failed("網頁搜尋額度已用完");
            }
        };
        var response = expanding(web, q -> List.of("a", "b"), 2).search("q", 10);
        assertEquals(List.of("q", "a"), calls);
        assertEquals(page, response.results().get(0).result());
        assertTrue(response.message().contains("額外搜尋失敗"));
        assertTrue(response.message().contains("網頁搜尋額度已用完"));
    }

    @Test void unknownAndAmbiguousAliasesUseOriginalQueryOnly() throws Exception {
        var calls = new java.util.ArrayList<String>();
        var service = expanding((q, limit) -> { calls.add(q); return List.of(); },
            new com.group12.tvsearch.alias.AliasKeywordExpander(com.group12.tvsearch.alias.AliasCatalog.fromClasspath()), 1);
        service.search("[假資料] unknown name", 10);
        assertEquals(List.of("[假資料] unknown name"), calls);
        calls.clear();
        expanding((q, limit) -> { calls.add(q); return List.of(); }, q -> List.of(), 1).search("[假資料] 同名劇", 10);
        assertEquals(List.of("[假資料] 同名劇"), calls);
    }
    @Test void curatedResultsSurviveWebBudgetExhaustionWithExplicitNotice() {
        var curated = org.mockito.Mockito.mock(com.group12.tvsearch.sources.CuratedSearchProvider.class);
        var local = new SearchResult("https://catalog.example/a", "[假資料] local", "", "CURATED_LOCAL",
            ResultCategory.SERIES_INFORMATION, 100, 100, 0, 0);
        org.mockito.Mockito.when(curated.search(org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.isNull())).thenReturn(
                new SearchResponse("q", "CURATED_LOCAL_RESULTS", "本地資料", new RankingAlgorithm().rank(List.of(local), 50)));
        com.group12.tvsearch.sources.WebSearchClient web = new com.group12.tvsearch.sources.WebSearchClient() {
            public List<SearchResult> search(String q, int limit) { return List.of(); }
            public com.group12.tvsearch.model.WebSearchOutcome searchOutcome(String q, int limit) {
                return com.group12.tvsearch.model.WebSearchOutcome.failed("網頁搜尋額度已用完");
            }
        };
        var service = new DefaultSearchService(web, new QueryProcessor(), new ResultMerger(), new RankingAlgorithm(),
            null, java.util.Optional.of(curated), java.util.Optional.empty(), new com.group12.tvsearch.ai.NoOpAiSuggester(),
            q -> com.group12.tvsearch.ai.SeriesRecognizer.Recognition.UNAVAILABLE, q -> List.of(), 1);
        var response = service.search("q", 10);
        assertEquals(List.of(local), response.results().stream().map(r -> r.result()).toList());
        assertTrue(response.message().contains("網頁搜尋額度已用完"));
    }
    @Test
    void overlongQueryIsRejectedBeforeAnyProviderRequest() {
        int[] calls = {0};
        SearchService service = new DefaultSearchService((query, limit) -> {
            calls[0]++;
            return List.of();
        }, new QueryProcessor(), new ResultMerger(), new RankingAlgorithm());

        SearchResponse tooLong = service.search("a".repeat(DefaultSearchService.MAX_QUERY_LENGTH + 1), 10);
        assertEquals("QUERY_TOO_LONG", tooLong.status());
        assertTrue(tooLong.results().isEmpty());
        assertEquals(0, calls[0]);

        SearchResponse atLimit = service.search("a".repeat(DefaultSearchService.MAX_QUERY_LENGTH), 10);
        assertEquals("NO_LIVE_SEARCH", atLimit.status());
        assertEquals(1, calls[0]);
    }

    @Test
    void noWebProviderMeansNoFabricatedResults() {
        SearchService service = new DefaultSearchService(
                new NoOpWebSearchClient(), new QueryProcessor(),
                new ResultMerger(), new RankingAlgorithm());
        SearchResponse response = service.search("絕命毒師", 10);
        assertEquals("NO_LIVE_SEARCH", response.status());
        assertTrue(response.results().isEmpty());
    }

    @Test
    void ranksProviderResultsWithSchemeRelativeUrls() {
        SearchResult relative = new SearchResult("//example.org/series", "Series guide", "", "example.org",
                ResultCategory.SERIES_INFORMATION, 100, 100, 0, 0);
        SearchResult absolute = new SearchResult("https://example.org/review", "Series review", "", "example.org",
                ResultCategory.PROFESSIONAL_REVIEW, 50, 100, 0, 0);
        SearchService service = new DefaultSearchService(
                (query, limit) -> List.of(absolute, relative, relative), new QueryProcessor(),
                new ResultMerger(), new RankingAlgorithm());

        SearchResponse response = service.search("series", 10);

        assertEquals("RESULTS_FROM_PROVIDER", response.status());
        assertEquals(List.of(relative, absolute), response.results().stream().map(result -> result.result()).toList());
    }

    @Test
    void providerCategoryFilterAndDeduplicationHappenBeforeTopK() {
        SearchResult discussion = new SearchResult("https://forum.example/a", "Series talk", "", "forum.example",
                ResultCategory.COMMUNITY_DISCUSSION, 100, 100, 0, 0);
        SearchResult duplicate = new SearchResult("https://FORUM.example:443/a#c", "Series talk", "", "forum.example",
                ResultCategory.COMMUNITY_DISCUSSION, 100, 100, 0, 0);
        SearchResult review = new SearchResult("https://review.example/b", "Series review", "", "review.example",
                ResultCategory.PROFESSIONAL_REVIEW, 50, 50, 0, 0);
        List<SearchResult> raw = List.of(discussion, duplicate, review);
        int[] requested = {0};
        SearchService service = new DefaultSearchService((query, limit) -> {
            requested[0] = limit;
            return raw.subList(0, Math.min(limit, raw.size()));
        }, new QueryProcessor(), new ResultMerger(), new RankingAlgorithm());

        SearchResponse filtered = service.search("series", 1, ResultCategory.PROFESSIONAL_REVIEW);
        assertEquals("RESULTS_FROM_PROVIDER", filtered.status());
        assertEquals(List.of(review), filtered.results().stream().map(result -> result.result()).toList());
        assertEquals(DefaultSearchService.MAX_LIMIT, requested[0]);

        SearchResponse topTwo = service.search("series", 2);
        assertEquals(List.of(discussion, review), topTwo.results().stream().map(result -> result.result()).toList());
    }
}
