package com.group12.tvsearch.ai;
import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.person.*;
import com.group12.tvsearch.sources.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
class FallbackIntegrationTest {
    @Test void ordinaryStagesShareSixLogicalSearchesAndOneAiCall() throws Exception {
        var calls=new AtomicInteger(); var aiCalls=new AtomicInteger();
        var source=new FixturePersonCreditsSource();
        var integration=new FallbackIntegration((q,n) -> {
            calls.incrementAndGet(); return pages(q).subList(0,1);
        },new NoOpTmdbClient(),source,new ActorRecognizer(source,q -> false),new ActorSeriesFinder(source),
            q -> { aiCalls.incrementAndGet(); return new AiSuggestionOutcome(List.of("Breaking Bad","Dark","Stranger Things"),null,true); },
            q -> List.of("[假資料] alias"),Optional.empty(),Optional.empty(),null,"unused",0,256,1,2,6,3,45,5,10,60);
        integration.configureHints(false,true);
        var response=integration.search("[假資料] unknown",10,null,null);
        assertEquals("LIMIT_REACHED",response.status());
        assertEquals(6,calls.get()); assertEquals(6,response.diagnostics().logicalSearches());
        assertEquals(1,aiCalls.get()); assertEquals(1,response.diagnostics().aiRequests());
    }
    @org.junit.jupiter.api.io.TempDir java.nio.file.Path temporary;
    @Test void providerBudgetFailurePreservesLocalResultsAndIsNotCached() throws Exception {
        var calls=new AtomicInteger();
        WebSearchClient web=new WebSearchClient() {
            public List<SearchResult> search(String q,int n) { return List.of(); }
            public WebSearchOutcome searchOutcome(String q,int n) {
                calls.incrementAndGet(); return new WebSearchOutcome(List.of(),"網頁搜尋額度已用完",0,false);
            }
        };
        var source=new FixturePersonCreditsSource();
        var integration=new FallbackIntegration(web,new NoOpTmdbClient(),source,new ActorRecognizer(source,q -> false),
            new ActorSeriesFinder(source),new NoOpAiSuggester(),q -> List.of(),Optional.empty(),
            Optional.of(new CuratedSearchProvider(temporary.resolve("curated.sqlite").toString())),null,"unused",300,256,1,2,6,3,45,5,10,60);
        var first=integration.search("Breaking Bad",10,null,null);
        assertEquals("PROVIDER_ERROR",first.status()); assertEquals(4,first.results().size());
        assertEquals(1,first.results().stream().filter(r -> r.result().url().startsWith("https://zh.wikipedia.org/")).count());
        assertTrue(first.message().contains("網頁搜尋額度已用完"));
        var second=integration.search("Breaking Bad",10,null,null);
        assertFalse(second.diagnostics().snapshotHit()); assertEquals(2,calls.get());
        assertEquals(0,second.diagnostics().aiRequests());
    }
    @Test void cacheHitDoesNotReusePreviousActualRequestCounters() throws Exception {
        var calls=new AtomicInteger();
        WebSearchClient web=new WebSearchClient() {
            public List<SearchResult> search(String q,int n) { return List.of(); }
            public WebSearchOutcome searchOutcome(String q,int n) {
                calls.incrementAndGet(); return new WebSearchOutcome(pages("Breaking Bad"),null,1,false);
            }
        };
        var integration=integration(web,new FixturePersonCreditsSource(),new NoOpAiSuggester());
        assertEquals(1,integration.search("Breaking Bad",10,null,null).diagnostics().webRequests());
        var warm=integration.search("breaking bad",1,ResultCategory.COMMUNITY_DISCUSSION,null);
        assertTrue(warm.diagnostics().snapshotHit()); assertEquals(0,warm.diagnostics().webRequests());
        assertEquals(1,calls.get()); assertTrue(warm.results().isEmpty());
    }
    private FallbackIntegration integration(WebSearchClient web,PersonCreditsSource people,AiSuggester ai) throws Exception {
        return new FallbackIntegration(web,new NoOpTmdbClient(),people,new ActorRecognizer(people,q -> false),
            new ActorSeriesFinder(people),ai,q -> List.of(),Optional.empty(),Optional.empty(),null,"unused",300,256,1,2,6,3,45,5,10,60);
    }
    private List<SearchResult> pages(String title) {
        return java.util.stream.IntStream.range(0,3).mapToObj(i -> new SearchResult("https://review.example/"+title.hashCode()+"/"+i,
            "[假資料] "+title,"[假資料] 真人影集評論","BRAVE",ResultCategory.SERIES_INFORMATION,100,100,80,0)).toList();
    }
    @Test void fruitDoesNotBlockAiAndSnapshotIsSharedAcrossCategories() throws Exception {
        var aiCalls=new AtomicInteger(); var webCalls=new AtomicInteger();
        AiSuggester ai=q -> { aiCalls.incrementAndGet(); return new AiSuggestionOutcome(List.of("Breaking Bad"),null,true); };
        var integration=integration((q,n) -> { webCalls.incrementAndGet(); return pages(q.equals("breaking bad")?"Breaking Bad":"芒果水果"); },
            new FixturePersonCreditsSource(),ai);
        var first=integration.search("芒果",10,null,null);
        assertEquals(1,aiCalls.get()); assertEquals(1,first.aiCandidates().size()); assertTrue(first.results().isEmpty());
        assertTrue(first.trace().stream().anyMatch(t -> t.stage().name().equals("VERIFY")));
        int before=webCalls.get();
        var second=integration.search(" 芒果 ",1,ResultCategory.SERIES_INFORMATION,null);
        assertTrue(second.diagnostics().snapshotHit()); assertEquals(0,second.diagnostics().webRequests());
        assertEquals(before,webCalls.get()); assertEquals(1,aiCalls.get());
        assertEquals(0,second.diagnostics().aiRequests());
    }
    @Test void actorUsesFullFilteredListAndSameNameRequiresSelection() throws Exception {
        var fixture=new FixturePersonCreditsSource();
        var integration=integration((q,n) -> pages(q),fixture,new NoOpAiSuggester());
        var actor=integration.search("[假資料] 林雨晴",10,null,null);
        assertEquals(4,actor.actor().series().size());
        assertEquals("MAIN",actor.actor().series().get(0).role().name());
        assertTrue(actor.actor().series().stream().noneMatch(s -> s.tmdbTvId()==900105 || s.tmdbTvId()==900106));
        var choices=integration.search(FixturePersonCreditsSource.SAME_NAME,10,null,null);
        assertEquals(2,choices.actor().candidates().size()); assertTrue(choices.actor().series().isEmpty());
        var selected=integration.search(FixturePersonCreditsSource.SAME_NAME,10,null,FixturePersonCreditsSource.SAME_NAME_A);
        assertEquals(900107,selected.actor().series().get(0).tmdbTvId());
        assertEquals("INVALID_SELECTION",integration.search(FixturePersonCreditsSource.SAME_NAME,10,null,999L).status());
        assertTrue(integration.search("[假資料] Movie Only Actor",10,null,null).actor().message().contains("沒有符合範圍"));
    }
    @Test void actorFailureIsExplicitAndNeverCallsAi() throws Exception {
        var aiCalls=new AtomicInteger();
        PersonCreditsSource failed=new PersonCreditsSource() {
            public List<PersonCandidate> searchPerson(String q) { throw new TmdbAccessException(TmdbAccessException.Reason.NETWORK); }
            public List<TvCredit> tvCredits(long id) { return List.of(); }
        };
        var integration=integration((q,n) -> List.of(),failed,q -> { aiCalls.incrementAndGet(); return new AiSuggestionOutcome(List.of(),null,true); });
        var response=integration.search("[假資料] actor",10,null,null);
        assertEquals("PROVIDER_ERROR",response.status()); assertTrue(response.message().contains("暫時無法查詢演員"));
        assertEquals(0,aiCalls.get());
    }
    @Test void sameTitleWorkKeepsOnlyYearConfirmedPagesAndReportsPending() throws Exception {
        // [假資料] actor whose only credit is The Office (TMDB 2316, US, first aired 2005); the bundled
        // alias catalog also lists other series titled "The Office", so the title alone is ambiguous.
        PersonCreditsSource source=new PersonCreditsSource() {
            public List<PersonCandidate> searchPerson(String q) {
                return q.equals("[假資料] Office Actor") ? List.of(new PersonCandidate(810001,"[假資料] Office Actor",List.of(),"Acting",10)) : List.of();
            }
            public List<TvCredit> tvCredits(long id) {
                return List.of(new TvCredit(2316,"The Office","The Office",List.of(35),"2005-03-24","[假資料] Jim",20));
            }
        };
        WebSearchClient web=(q,n) -> q.equals("the office") ? List.of(
            new SearchResult("https://review.example/us","[假資料] The Office (2005) 心得","","TAVILY",ResultCategory.COMMUNITY_DISCUSSION,100,100,70,0),
            new SearchResult("https://review.example/uk","[假資料] The Office (2001 TV series) 心得","","TAVILY",ResultCategory.COMMUNITY_DISCUSSION,100,100,70,0),
            new SearchResult("https://review.example/unknown","[假資料] The Office 心得","","TAVILY",ResultCategory.COMMUNITY_DISCUSSION,100,100,70,0))
            : List.of();
        var response=integration(web,source,new NoOpAiSuggester()).search("[假資料] Office Actor",10,null,null);
        var urls=response.results().stream().map(r -> r.result().url()).toList();
        assertTrue(urls.contains("https://review.example/us"),urls.toString());
        assertFalse(urls.contains("https://review.example/uk"));
        assertFalse(urls.contains("https://review.example/unknown"));
        assertTrue(response.trace().stream().anyMatch(t -> t.message().startsWith("待確認") && t.message().contains("review.example")),
            response.trace().toString());
        assertTrue(response.message().contains("待確認"));
    }
    @Test void knownTitleNeverConsultsActorSource() throws Exception {
        PersonCreditsSource denied=new PersonCreditsSource() {
            public List<PersonCandidate> searchPerson(String q) { fail("known title must not search people"); return List.of(); }
            public List<TvCredit> tvCredits(long id) { fail(); return List.of(); }
        };
        var response=integration((q,n) -> pages("Breaking Bad"),denied,new NoOpAiSuggester()).search("Breaking Bad",10,null,null);
        assertFalse(response.results().isEmpty()); assertEquals(0,response.diagnostics().aiRequests());
    }

    @Test void threeExcludedPagesStillTriggerOneAiCallAndRequireFreshVerification() throws Exception {
        var aiCalls = new AtomicInteger();
        var queries = new java.util.concurrent.CopyOnWriteArrayList<String>();
        var service = integration((q,n) -> {
            queries.add(q);
            return q.equals("breaking bad") ? pages("Breaking Bad") : pages("霸道總裁 [電影]");
        },new FixturePersonCreditsSource(),q -> {
            aiCalls.incrementAndGet();
            return new AiSuggestionOutcome(List.of("Breaking Bad"),null,true);
        });

        var first = service.search("霸道總裁",10,null,null);
        assertTrue(first.results().isEmpty());
        assertEquals(3,first.outOfScope().size());
        assertTrue(first.outOfScope().stream().allMatch(row -> row.reason().equals("電影")));
        assertEquals(1,aiCalls.get());
        assertEquals(1,first.diagnostics().aiRequests());
        assertTrue(queries.contains("breaking bad"));
        assertEquals(1,first.aiCandidates().size());
        assertEquals(3,first.aiCandidates().get(0).results().size());

        var warm = service.search("霸道總裁",10,null,null);
        assertTrue(warm.diagnostics().snapshotHit());
        assertEquals(0,warm.diagnostics().aiRequests());
        assertEquals(1,aiCalls.get());
        assertEquals(first.aiCandidates(),warm.aiCandidates());
    }

    @Test void threeVerifiedPagesStopAfterFirstLookupForKnownWorksAndActorHints() throws Exception {
        var titles = Map.of("Breaking Bad","Breaking Bad","绝命毒师","Breaking Bad",
            "魷魚遊戲","Squid Game","Bryan Cranston","Breaking Bad");
        for (var sample : titles.entrySet()) {
            var aiCalls = new AtomicInteger();
            var webCalls = new AtomicInteger();
            var service = integration((q,n) -> {
                webCalls.incrementAndGet();
                return pages(sample.getValue());
            },new FixturePersonCreditsSource(),q -> {
                aiCalls.incrementAndGet();
                return new AiSuggestionOutcome(List.of(),null,true);
            });
            var response = service.search(sample.getKey(),10,null,null);
            assertEquals(3,response.results().size(),sample.getKey());
            assertEquals(1,webCalls.get(),sample.getKey());
            assertEquals(0,aiCalls.get(),sample.getKey());
        }
    }

    @Test void recognizedJapaneseTitleDoesNotTriggerAiEvenWhenAllPagesAreExcluded() throws Exception {
        String title = "アンナチュラル";
        var tmdb = new TmdbClient() {
            public Optional<Series> resolveSeries(String q) { return Optional.empty(); }
            public Candidates seriesCandidates(String q) {
                return new Candidates(List.of(new SeriesCandidate(990001,title,title,"JP","2018-01-01")),true);
            }
            public Optional<Series> resolveSeriesById(long id) {
                return Optional.of(new Series(id,title,"JP","tmdb:tv:"+id));
            }
        };
        var people = new FixturePersonCreditsSource();
        var aiCalls = new AtomicInteger();
        var service = new FallbackIntegration((q,n) -> pages(title+" [電影]"),tmdb,people,
            new ActorRecognizer(people,q -> false),new ActorSeriesFinder(people),
            q -> { aiCalls.incrementAndGet(); return new AiSuggestionOutcome(List.of(),null,true); },
            q -> List.of(),Optional.empty(),Optional.empty(),null,"unused",300,256,1,2,6,3,45,5,10,60);
        var response = service.search(title,10,null,null);
        assertTrue(response.results().isEmpty());
        assertFalse(response.outOfScope().isEmpty());
        assertEquals(0,aiCalls.get());
        assertTrue(response.trace().stream().anyMatch(t -> t.message().contains("未呼叫 AI")));
    }
}
