package com.group12.tvsearch.ai;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.person.*;
import com.group12.tvsearch.sources.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class AiAlwaysTest {
    private final List<String> lookups = new CopyOnWriteArrayList<>();
    private final AtomicInteger attempts = new AtomicInteger();

    private static List<SearchResult> pages(String title) {
        return java.util.stream.IntStream.range(0,3).mapToObj(i -> new SearchResult(
            "https://review.example/"+title.hashCode()+"/"+i, "[假資料] "+title,
            "[假資料] 真人影集評論", "TAVILY_FIXTURE", ResultCategory.SERIES_INFORMATION,100,100,80,0)).toList();
    }

    private FallbackIntegration service(boolean always, AiSuggester ai) throws Exception {
        WebSearchClient web = (term,limit) -> {
            lookups.add(term);
            return switch (term) {
                case "breaking bad", "絕命毒師" -> pages("Breaking Bad");
                case "stranger things" -> pages("Stranger Things");
                case "dark" -> pages("Dark [電影]");
                default -> List.of();
            };
        };
        return service(always,ai,web,10,6);
    }

    private FallbackIntegration service(boolean always, AiSuggester ai, WebSearchClient web, int timeout, int max) throws Exception {
        var people = new FixturePersonCreditsSource();
        var integration = new FallbackIntegration(web,new NoOpTmdbClient(),people,new ActorRecognizer(people,q -> false),
            new ActorSeriesFinder(people),q -> { attempts.incrementAndGet(); return ai.suggest(q); },
            q -> List.of(),Optional.empty(),Optional.empty(),null,"unused",300,256,1,2,max,3,45,timeout,timeout,60);
        if (always) integration.setAiAlways(true);
        return integration;
    }

    private static AiSuggestionOutcome suggestions(String... terms) {
        return new AiSuggestionOutcome(List.of(terms),null,true);
    }

    @Test void defaultSkipsRecognizedTitleAndEnabledKeepsFormalRankingAndVerifiesCandidates() throws Exception {
        AiSuggester ai = q -> suggestions("Dark","Stranger Things");
        var original = service(false,ai).search("Breaking Bad",2,null,null);
        assertEquals(2,original.results().size());
        assertEquals(0,attempts.get());
        var enabled = service(true,ai);
        var response = enabled.search("Breaking Bad",2,null,null);
        assertEquals(original.results(),response.results());
        assertEquals(original.status(),response.status());
        assertEquals(original.outOfScope(),response.outOfScope());
        assertEquals(1,attempts.get());
        assertEquals(1,response.diagnostics().aiRequests());
        assertEquals(List.of("breaking bad","breaking bad","dark","stranger things"),lookups);
        assertEquals(1,response.aiCandidates().size());
        assertEquals("Stranger Things",response.aiCandidates().get(0).candidate());
        assertTrue(response.aiCandidates().get(0).results().stream()
            .allMatch(row -> Long.valueOf(66732).equals(row.result().seriesId())));
        assertEquals(3,response.diagnostics().logicalSearches());
        var cached = enabled.search("breaking bad",1,ResultCategory.SERIES_INFORMATION,null);
        assertTrue(cached.diagnostics().snapshotHit());
        assertEquals(0,cached.diagnostics().aiRequests());
        assertEquals(1,attempts.get());
        assertEquals(response.aiCandidates(),cached.aiCandidates());
    }

    @Test void aPageForTheOriginalShowCannotVerifyAnUnrelatedAiGuess() throws Exception {
        var enabled = service(true,q -> suggestions("陌生候選"),(q,n) -> pages("Breaking Bad"),10,6);
        var response = enabled.search("Breaking Bad",10,null,null);
        assertTrue(response.aiCandidates().isEmpty());
        assertEquals(3,response.results().size());
        assertEquals(2,response.diagnostics().logicalSearches());
        assertEquals(1,attempts.get());
    }

    @Test void optionalFailureTimeoutAndExhaustedBudgetNeverReplaceResultsOrRetry() throws Exception {
        for (AiSuggester failure : List.<AiSuggester>of(
                q -> new AiSuggestionOutcome(List.of(),"AI 服務逾時或連線失敗，這次沒有重試。",true),
                q -> { throw new IllegalStateException("not-for-display"); },
                q -> AiSuggestionOutcome.skipped("本次啟動的 AI 呼叫次數已達上限"))) {
            attempts.set(0);
            var enabled = service(true,failure);
            var response = enabled.search("Breaking Bad",10,null,null);
            assertEquals("RESULTS",response.status());
            assertEquals(3,response.results().size());
            assertTrue(response.aiCandidates().isEmpty());
            assertFalse(response.toString().contains("not-for-display"));
            assertEquals(1,attempts.get());
            assertTrue(enabled.search("Breaking Bad",10,null,null).diagnostics().snapshotHit());
            assertEquals(1,attempts.get());
        }
    }

    @Test void ordinaryAiPathStillCallsOnlyOnceAndDoesNotFailTheSearchOnTimeout() throws Exception {
        var result = service(true,q -> suggestions("Breaking Bad")).search("線索",10,null,null);
        assertEquals(1,attempts.get());
        assertEquals(1,result.aiCandidates().size());
        assertTrue(result.results().isEmpty());
        var failed = service(true,q -> new AiSuggestionOutcome(List.of(),"AI 服務逾時。",true))
            .search("另一個線索",10,null,null);
        assertEquals("NO_RESULTS",failed.status());
        assertTrue(failed.aiCandidates().isEmpty());
        assertEquals(2,attempts.get());
    }

    @Test void localOnlyDoesNotInventResultsAndRespectsGeminiBudget() throws Exception {
        var noWeb = new NoOpWebSearchClient();
        var ai = new GeminiAiSuggester(java.net.http.HttpClient.newHttpClient(),
            java.net.URI.create("http://127.0.0.1:1/"),"fixture","fixture","low",
            java.time.Duration.ofSeconds(1),new CallBudget(0));
        var response = service(true,ai,noWeb,10,6).search("Breaking Bad",10,null,null);
        assertEquals(1,attempts.get());
        assertEquals(0,response.diagnostics().aiRequests());
        assertEquals(0,response.diagnostics().webRequests());
        assertTrue(response.aiNotice().contains("已達上限"));
        assertTrue(response.aiCandidates().isEmpty());
    }

    @Test void noExtraWebRequestsPastLimitAndCandidateLookupFailureIsOptional() throws Exception {
        WebSearchClient web = (q,limit) -> {
            lookups.add(q);
            if (q.equals("breaking bad")) return pages("Breaking Bad");
            throw new IllegalStateException("private");
        };
        AiSuggester ai = q -> suggestions("Stranger Things","Dark");
        var limited = service(true,ai,web,10,1).search("Breaking Bad",10,null,null);
        assertEquals(List.of("breaking bad"),lookups);
        var failed = service(true,ai,web,10,6).search("Breaking Bad",10,null,null);
        assertEquals(limited.results(),failed.results());
        assertEquals("RESULTS",failed.status());
        assertTrue(failed.aiCandidates().isEmpty());
        assertEquals(2,attempts.get());
        assertEquals(List.of("breaking bad","breaking bad","stranger things"),lookups);
        assertFalse(failed.toString().contains("private"));
    }

    @Test void engineTimeoutDuringAiDoesNotFailTheWholeSearch() throws Exception {
        AiSuggester slow = q -> {
            try { Thread.sleep(5000); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return suggestions("Breaking Bad");
        };
        var enabled = service(true,slow,(q,n) -> List.of(),1,6);
        var response = enabled.search("一個線索",10,null,null);
        assertEquals("NO_RESULTS",response.status());
        assertTrue(response.message().contains("逾時"));
        assertTrue(response.aiCandidates().isEmpty());
        assertTrue(enabled.search("一個線索",10,null,null).diagnostics().snapshotHit());
        assertEquals(1,attempts.get());
    }

    @Test void invalidAndAmbiguousQueriesSkipAiButActorsAndActorHintsUseItOnce() throws Exception {
        var enabled = service(true,q -> suggestions());
        for (String term : List.of(" ","🎬","x".repeat(301),FixturePersonCreditsSource.SAME_NAME))
            enabled.search(term,10,null,null);
        assertEquals(0,attempts.get());
        var actor = enabled.search("[假資料] 林雨晴",10,null,null);
        assertEquals("ONE_ACTOR",actor.actor().status());
        assertEquals(1,attempts.get());
        var hint = enabled.search("Bryan Cranston",10,null,null);
        assertEquals(3,hint.results().size());
        assertEquals(2,attempts.get());
    }
}
