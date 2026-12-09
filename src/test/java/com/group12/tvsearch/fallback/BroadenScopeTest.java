package com.group12.tvsearch.fallback;

import com.group12.tvsearch.model.ResultCategory;
import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.sources.WebSearchClient;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static com.group12.tvsearch.fallback.FallbackEngineTest.*;
import static com.group12.tvsearch.fallback.FallbackTypes.*;
import static org.junit.jupiter.api.Assertions.*;

class BroadenScopeTest {
    static SearchResult page(String path, String title) {
        return row("https://media.example/"+path,title,ResultCategory.SERIES_INFORMATION).withSeriesId(900001L);
    }
    static Outcome run(Harness h, WebSearchClient broad, FallbackPolicy policy) {
        return new FallbackEngine(policy,h.ports().withBroadenSearch(broad))
                .search(new Request("烏拉",null,false,10));
    }
    static Outcome run(Harness h, WebSearchClient broad) { return run(h,broad,policy(6)); }

    @Test void afterAllLiveActionFailuresSearchOnceAndKeepUnverifiedExtensionsSeparate() {
        var h=new Harness(); var calls=new AtomicInteger();
        var out=run(h,(q,limit)->{
            calls.incrementAndGet(); assertEquals("烏拉 動畫 電影 影視作品",q); assertEquals(50,limit);
            assertEquals(1,h.ai.get());
            return List.of(page("animation","棉花村 (anime)"),page("movie","遠方 (film)"));
        });
        assertEquals(1,calls.get()); assertEquals(1,out.broadenSearchCalls());
        assertEquals(4,out.searchCalls()); assertEquals(1,out.aiCalls()); assertEquals(0,out.verificationCalls());
        assertEquals(Status.NO_RESULTS,out.status()); assertTrue(out.results().isEmpty()); assertTrue(out.aiCandidates().isEmpty());
        assertEquals(List.of(MediaType.ANIMATION,MediaType.MOVIE),out.extensions().stream().map(Extension::mediaType).toList());
        assertTrue(out.extensions().stream().allMatch(e->e.notice().equals("不在收錄範圍、未經作品驗證")));
        assertTrue(out.suggestions().isEmpty());
        assertTrue(out.trace().stream().anyMatch(t->t.stage()==Stage.BROADEN_SCOPE && t.verifiedResults()==0));
        assertEquals(Stage.DONE,out.trace().get(out.trace().size()-1).stage());
    }

    @Test void ordinarySixCallsCanUseOnlyOneIndependentExtraCall() {
        var h=new Harness();h.aliases=List.of("alias");h.suggestions=List.of("one","two","three");
        var out=run(h,(q,n)->List.of(page("animation","棉花村 (anime)")));
        assertEquals(6,h.queries.size());assertEquals(7,out.searchCalls());assertEquals(1,out.broadenSearchCalls());
        assertEquals(Status.LIMIT_REACHED,out.status());assertEquals(1,out.aiCalls());assertEquals(1,out.extensions().size());
    }

    @Test void lowerNormalLimitStaysIntactAndDoesNotSpendAiWithoutVerificationBudget() {
        var h=new Harness(); var out=run(h,(q,n)->List.of(),policy(1));
        assertEquals(1,h.queries.size());assertEquals(2,out.searchCalls());assertEquals(0,out.aiCalls());
        assertEquals(Status.LIMIT_REACHED,out.status());
    }

    @Test void anyVerifiedFormalResultEvenBelowThresholdSkipsBroadening() {
        var h=new Harness();h.responses.put("烏拉",rows("formal",1));
        var out=run(h,(q,n)->{fail("Must not broaden");return List.of();});
        assertEquals(1,out.results().size());assertTrue(out.extensions().isEmpty());assertEquals(0,out.broadenSearchCalls());
    }

    @Test void verifiedAiCandidateAlsoSkipsBroadening() {
        var h=new Harness();h.suggestions=List.of("候選");h.responses.put("候選",rows("candidate",1));
        var out=run(h,(q,n)->{fail("Must not broaden");return List.of();});
        assertEquals(Status.AI_CANDIDATES,out.status());assertEquals(0,out.broadenSearchCalls());
    }

    @Test void knownTitleWithoutVerifiedPagesCanBroadenWithoutCallingAi() {
        var h=new Harness();h.recognition=Recognition.RECOGNIZED;
        var out=run(h,(q,n)->List.of(page("movie","遠方 (film)")));
        assertEquals(0,out.aiCalls());assertEquals(1,out.extensions().size());assertEquals(0,out.results().size());
    }

    @Test void legacyPortsDoNotConsumeNewAllowanceBeforeAIntegratesThem() {
        var out=new Harness().run("烏拉");
        assertEquals(3,out.searchCalls());assertEquals(0,out.broadenSearchCalls());assertTrue(out.extensions().isEmpty());
        assertTrue(out.trace().stream().noneMatch(t->t.stage()==Stage.BROADEN_SCOPE));
    }

    @Test void sourceOrderNotScoreIsPreservedAndOnlyFiveUrlsAreReturned() {
        var pages=new ArrayList<SearchResult>();
        for(int i=0;i<8;i++)pages.add(page("p"+i,"遠方 (film)"));
        var out=run(new Harness(),(q,n)->pages);
        assertEquals(5,out.extensions().size());
        assertEquals("https://media.example/p0",out.extensions().get(0).url());
        assertEquals("https://media.example/p4",out.extensions().get(4).url());
        var fields=Arrays.stream(Extension.class.getRecordComponents()).map(java.lang.reflect.RecordComponent::getName).toList();
        assertFalse(fields.contains("score"));assertFalse(fields.contains("seriesId"));assertFalse(fields.contains("participation"));
        assertThrows(UnsupportedOperationException.class,()->out.extensions().clear());
    }

    @Test void classificationUsesScopeFilterAndUnknownIsOtherNotInventedIdentity() {
        var out=BroadenScope.collect(List.of(page("variety","星空綜藝節目"),page("reality","田園 reality show"),
                page("unknown","不明線索"),page("summary","遠方")),10);
        assertEquals(List.of(MediaType.VARIETY,MediaType.REALITY,MediaType.OTHER,MediaType.OTHER),out.stream().map(Extension::mediaType).toList());
        var summary=new SearchResult("https://media.example/s","[假資料] 遠方","本作是一部動畫影集。","TEST_FIXTURE",ResultCategory.SERIES_INFORMATION,0,0,0,0);
        assertEquals(MediaType.ANIMATION,BroadenScope.collect(List.of(summary),10).get(0).mediaType());
    }

    @Test void unsafeBlankGameAndProductRowsAreNotExtensions() {
        var pages=Arrays.asList(null,page("game","遠方 (video game)"),page("product","周邊商品購買"),
                page("blank"," "),row("javascript:alert(1)","動畫",ResultCategory.SERIES_INFORMATION),
                row("https://user@media.example/a","動畫",ResultCategory.SERIES_INFORMATION),
                row("/demo/documents/a","動畫",ResultCategory.SERIES_INFORMATION));
        // The fixture helper prefixes titles, so use a truly empty title for the blank case.
        var blank=new SearchResult("https://media.example/blank"," ","","FIXTURE",ResultCategory.SERIES_INFORMATION,0,0,0,0);
        var input=new ArrayList<>(pages);input.set(3,blank);
        assertTrue(BroadenScope.collect(input,10).isEmpty());
    }

    @Test void canonicalDuplicatesUpgradeKnownTypeWithoutChangingPosition() {
        var out=BroadenScope.collect(List.of(page("a#1","未知"),page("b","遠方 (film)"),
                row("HTTPS://MEDIA.EXAMPLE:443/a#2","棉花村 (anime)",ResultCategory.SERIES_INFORMATION)),10);
        assertEquals(2,out.size());assertEquals("https://media.example/a",out.get(0).url());
        assertEquals(MediaType.ANIMATION,out.get(0).mediaType());
    }

    @Test void inspectOnlyFirstFiftyAndRespectRequestedLimit() {
        var pages=new ArrayList<SearchResult>();
        for(int i=0;i<50;i++)pages.add(page("game"+i,"遠方 (video game)"));
        pages.add(page("overflow","遠方 (film)"));
        assertTrue(BroadenScope.collect(pages,10).isEmpty());
        assertEquals(1,BroadenScope.collect(List.of(page("one","遠方 (film)"),page("two","遠方 (film)")),1).size());
    }

    @Test void emptyBroadenSearchRetainsHonestNoResultHints() {
        var out=run(new Harness(),(q,n)->List.of());
        assertEquals(Status.NO_RESULTS,out.status());assertFalse(out.suggestions().isEmpty());assertTrue(out.extensions().isEmpty());
    }

    @Test void ambiguousOrUnavailableRecognitionNeverTriggersExtraCall() {
        for(var recognition:List.of(Recognition.AMBIGUOUS,Recognition.UNAVAILABLE)) {
            var h=new Harness();h.recognition=recognition;
            var out=run(h,(q,n)->{fail("Must not broaden");return List.of();});assertEquals(0,out.broadenSearchCalls());
        }
    }

    @Test void exhaustedVerificationBudgetIsNotReinterpretedAsNoLiveActionMatch() {
        var h=new Harness();h.responses.put("烏拉",rows("unverified",2));h.verifier=(q,r)->false;
        var p=new FallbackPolicy(0,0,6,1,3,45,Duration.ofSeconds(1),Duration.ofSeconds(10));
        var out=run(h,(q,n)->{fail("Must not broaden");return List.of();},p);
        assertEquals(Status.LIMIT_REACHED,out.status());assertEquals(0,out.broadenSearchCalls());
    }

    @Test void longQueriesAreNotSilentlyTruncatedToFitBroadenSuffix() {
        var h=new Harness(); var calls=new AtomicInteger();
        var engine=new FallbackEngine(policy(6),h.ports().withBroadenSearch((q,n)->{calls.incrementAndGet();return List.of();}));
        var out=engine.search(new Request("x".repeat(300),null,false,10));
        assertEquals(0,calls.get());assertTrue(out.trace().stream().anyMatch(t->t.stage()==Stage.BROADEN_SCOPE && t.message().contains("過長")));
        assertEquals(Status.EMPTY_QUERY,engine.search(new Request(" ",null,false,10)).status());
        assertEquals(Status.QUERY_TOO_LONG,engine.search(new Request("x".repeat(301),null,false,10)).status());
    }

    @Test void repeatedExpandedQueryDoesNotSendAnotherRequest() {
        var h=new Harness();h.aliases=List.of("烏拉"+BroadenScope.SUFFIX);
        var out=run(h,(q,n)->{fail("Duplicate query");return List.of();});
        assertEquals(0,out.broadenSearchCalls());assertTrue(out.extensions().isEmpty());
    }

    @Test void broadProviderFailureIsSafeAndNotRetried() {
        var calls=new AtomicInteger();var out=run(new Harness(),(q,n)->{calls.incrementAndGet();throw new IllegalStateException("SECRET-TEST-KEY");});
        assertEquals(1,calls.get());assertEquals(Status.PROVIDER_ERROR,out.status());
        assertEquals(1,out.broadenSearchCalls());assertFalse(out.toString().contains("SECRET"));
    }

    @Test void broadTimeoutUsesExistingCallDeadlineAndCancelsTheWorker() {
        var p=new FallbackPolicy(0,0,6,100,3,45,Duration.ofMillis(200),Duration.ofSeconds(5));
        var out=run(new Harness(),(q,n)->{try{Thread.sleep(2000);}catch(InterruptedException e){Thread.currentThread().interrupt();}return List.of();},p);
        assertEquals(Status.TIMEOUT,out.status());assertEquals(1,out.broadenSearchCalls());assertTrue(out.extensions().isEmpty());
    }

    @Test void normalTimeoutDoesNotTriggerIndependentAllowance() {
        var h=new Harness();var p=h.ports();
        var ports=new FallbackPorts(p.search(),p.aliases(),q->{
            try { Thread.sleep(2000); } catch(InterruptedException e) { Thread.currentThread().interrupt(); }
            return Recognition.UNRECOGNIZED;
        },p.actors(),p.verifyResult(),p.participation(),p.ai()).withBroadenSearch((q,n)->{
            fail("Timeout is not no match");return List.of();
        });
        var policy=new FallbackPolicy(0,0,6,100,3,45,Duration.ofMillis(200),Duration.ofSeconds(5));
        var out=new FallbackEngine(policy,ports).search(new Request("q",null,false,10));
        assertEquals(Status.TIMEOUT,out.status());assertEquals(0,out.broadenSearchCalls());
    }

    @Test void callerInterruptionNeverStartsBroadenSearch() {
        var h=new Harness();
        try {
            Thread.currentThread().interrupt();
            var out=run(h,(q,n)->{fail("Interrupted");return List.of();});
            assertEquals(Status.INTERRUPTED,out.status());assertEquals(0,out.broadenSearchCalls());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
    }

    @Test void concurrentSessionsKeepBroadenBudgetsAndResultsIndependent() throws Exception {
        var h=new Harness();var calls=new AtomicInteger();
        var engine=new FallbackEngine(policy(6),h.ports().withBroadenSearch((q,n)->{
            calls.incrementAndGet();return List.of(page(q.startsWith("one")?"one":"two","遠方 (film)"));
        }));
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var one=pool.submit(()->engine.search(new Request("one",null,false,10)));
            var two=pool.submit(()->engine.search(new Request("two",null,false,10)));
            var first=one.get(3,java.util.concurrent.TimeUnit.SECONDS);
            var second=two.get(3,java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(2,calls.get());assertEquals(1,first.broadenSearchCalls());assertEquals(1,second.broadenSearchCalls());
            assertEquals("https://media.example/one",first.extensions().get(0).url());
            assertEquals("https://media.example/two",second.extensions().get(0).url());
        } finally { pool.shutdownNow(); }
    }

    @Test void normalProviderFailureDoesNotCauseAdditionalSearch() {
        var h=new Harness();var p=h.ports();
        var ports=new FallbackPorts((q,n)->{throw new IllegalStateException("SECRET-TEST-KEY");},p.aliases(),p.recognition(),p.actors(),p.verifyResult(),p.participation(),p.ai())
                .withBroadenSearch((q,n)->{fail("Failure is not no match");return List.of();});
        var out=new FallbackEngine(policy(6),ports).search(new Request("q",null,false,10));
        assertEquals(Status.PROVIDER_ERROR,out.status());assertEquals(0,out.broadenSearchCalls());
    }
}
