package com.group12.tvsearch.ai;
import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.person.*;
import com.group12.tvsearch.sources.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class OutOfScopeCollectorTest {
    private SearchResult page(String path,String title) {
        return new SearchResult("https://extension.example/"+path,"[假資料] "+title,"[假資料] 測試內容","TAVILY_FIXTURE",
            ResultCategory.SERIES_INFORMATION,100,100,20,0);
    }
    @Test void publicScopeReasonsAreMappedWithoutScoringOrIds() throws Exception {
        var collector=new OutOfScopeCollector();
        collector.fetched(List.of(page("a","A [動畫]"),page("b","B [電影]"),page("c","C 綜藝節目"),
            page("d","D 實境節目"),page("e","E 遊戲攻略")));
        var rows=collector.results(List.of(),List.of());
        assertEquals(List.of("動畫","電影","綜藝","實境","其他非影集"),rows.stream().map(OutOfScopeResult::reason).toList());
        var json=new com.fasterxml.jackson.databind.ObjectMapper().valueToTree(rows.get(0));
        assertFalse(json.has("seriesId")); assertFalse(json.has("score"));
        assertEquals("不在收錄範圍、未經作品驗證",json.path("notice").asText());
    }
    @Test void onlyFetchedAndActuallyRejectedRowsCanEnterTheExtensionSection() {
        var collector=new OutOfScopeCollector(); var row=page("a","A 真人影集");
        collector.unverified(row); assertTrue(collector.results(List.of(),List.of()).isEmpty());
        collector.fetched(List.of(row)); assertTrue(collector.results(List.of(),List.of()).isEmpty());
        collector.unverified(row); assertEquals("其他非影集",collector.results(List.of(),List.of()).get(0).reason());
    }
    @Test void canonicalDedupAndLimitDoNotSortByRankingAndRejectUnsafeUrls() {
        var collector=new OutOfScopeCollector(); var rows=new ArrayList<SearchResult>();
        for(int i=0;i<7;i++) rows.add(page("p"+i,"A [電影]"));
        rows.add(page("p0#duplicate","duplicate [電影]"));
        rows.add(new SearchResult("https://user:secret@invalid.example/a","[假資料] 電影 [電影]","","FIXTURE",ResultCategory.SERIES_INFORMATION,100,100,100,100));
        collector.fetched(rows);
        var out=collector.results(List.of(),List.of()); assertEquals(5,out.size());
        assertEquals("https://extension.example/p0",out.get(0).url());
        assertEquals(5,out.stream().map(OutOfScopeResult::url).distinct().count());
    }
    @Test void formalAndAiVerifiedUrlsAreRemovedBeforeTakingFive() {
        var collector=new OutOfScopeCollector(); var rows=java.util.stream.IntStream.range(0,7).mapToObj(i -> page("p"+i,"A [電影]")).toList();
        collector.fetched(rows);
        var ai=new AiCandidateResult("[假資料] A","[假資料] AI",List.of(new ScoredSearchResult(rows.get(1),80)),"");
        var out=collector.results(List.of(rows.get(0)),List.of(ai));
        assertEquals(5,out.size()); assertTrue(out.stream().noneMatch(r -> r.url().endsWith("p0") || r.url().endsWith("p1")));
    }
    @Test void disabledBroadeningUsesOnlyExistingSearchesAndSnapshotAddsNoCalls() throws Exception {
        var calls=new AtomicInteger();
        WebSearchClient web=new WebSearchClient() {
            public List<SearchResult> search(String q,int n) { return List.of(); }
            public WebSearchOutcome searchOutcome(String q,int n) {
                calls.incrementAndGet(); return new WebSearchOutcome(List.of(page("a","A [動畫]")),null,1,false);
            }
        };
        var people=new TmdbConfiguration().personCreditsSource(new NoOpTmdbClient(),"none");
        var integration=new FallbackIntegration(web,new NoOpTmdbClient(),people,new ActorRecognizer(people,q -> false),
            new ActorSeriesFinder(people),new NoOpAiSuggester(),q -> List.of(),Optional.empty(),Optional.empty(),null,"unused",300,256,1,2,6,3,45,5,10,60);
        integration.configureHints(false,true);
        var first=integration.search("[假資料] unknown",10,null,null);
        assertTrue(first.results().isEmpty()); assertEquals(1,first.outOfScope().size());
        assertEquals(3,calls.get()); assertEquals(3,first.diagnostics().logicalSearches());
        var warm=integration.search("[假資料] unknown",1,ResultCategory.PROFESSIONAL_REVIEW,null);
        assertEquals(first.outOfScope(),warm.outOfScope()); assertEquals(3,calls.get());
        assertTrue(warm.diagnostics().snapshotHit()); assertEquals(0,warm.diagnostics().webRequests());
    }
    @Test void aRejectedMovieNeverEntersTheFormalListOrItsSeriesIdentity() throws Exception {
        var valid=java.util.stream.IntStream.range(0,3).mapToObj(i -> page("bb"+i,"Breaking Bad 真人影集")).toList();
        var raw=new ArrayList<>(valid); raw.add(page("movie","Breaking Bad [電影]"));
        var people=new TmdbConfiguration().personCreditsSource(new NoOpTmdbClient(),"none");
        var integration=new FallbackIntegration((q,n) -> raw,new NoOpTmdbClient(),people,new ActorRecognizer(people,q -> false),
            new ActorSeriesFinder(people),new NoOpAiSuggester(),q -> List.of(),Optional.empty(),Optional.empty(),null,"unused",300,256,1,2,6,3,45,5,10,60);
        var response=integration.search("Breaking Bad",10,null,null);
        assertEquals(3,response.results().size()); assertEquals(1,response.outOfScope().size());
        assertEquals("電影",response.outOfScope().get(0).reason());
        assertTrue(response.results().stream().noneMatch(r -> r.result().url().endsWith("movie")));
        assertTrue(response.results().stream().allMatch(r -> Long.valueOf(1396).equals(r.result().seriesId())));
    }
    @Test void legacyResponseConstructorsDefaultToAnImmutableEmptySection() {
        var response=new com.group12.tvsearch.service.SearchResponse("q","NO_RESULTS","[假資料]",List.of());
        assertTrue(response.outOfScope().isEmpty());
        assertThrows(UnsupportedOperationException.class,()->response.outOfScope().add(new OutOfScopeResult("[假資料]","https://extension.example/","","動畫","FIXTURE")));
    }

    @Test void chineseWikiVariantsDoNotRepeatWithinOrAcrossSections() {
        var collector = new OutOfScopeCollector();
        var variants = List.of("https://zh.wikipedia.org/zh-hans/绝命毒师","https://zh.wikipedia.org/zh-tw/絕命毒師")
            .stream().map(url -> new SearchResult(url,"[假資料] 絕命毒師","","TAVILY",
                ResultCategory.SERIES_INFORMATION,0,0,0,0)).toList();
        collector.fetched(variants);
        variants.forEach(collector::unverified);
        assertEquals(1,collector.results(List.of(),List.of()).size());
        assertTrue(collector.results(List.of(variants.get(0)),List.of()).isEmpty());
    }
}
