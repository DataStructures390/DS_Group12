package com.group12.tvsearch.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.group12.tvsearch.controller.SearchController;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.query.QueryProcessor;
import com.group12.tvsearch.ranking.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class IntegrationHooksTest {
    private static SearchResult page(int i) {
        return new SearchResult("https://show.example/"+i,"[假資料] page "+i,"","FIXTURE",
            ResultCategory.SERIES_INFORMATION,i,0,0,0);
    }
    private static SearchService search(AtomicInteger calls) {
        return (q,limit)->{calls.incrementAndGet();return new SearchResponse(q,"RESULTS","[假資料]",List.of(
            new ScoredSearchResult(page(4),4),new ScoredSearchResult(page(3),3),
            new ScoredSearchResult(page(2),2),new ScoredSearchResult(page(1),1)));};
    }
    @Test void missingImplementationsUseNoOpBeans() {
        new ApplicationContextRunner().withUserConfiguration(IntegrationHooksConfiguration.Defaults.class).run(context->{
            assertInstanceOf(NoOpRelatedKeywordSource.class,context.getBean(RelatedKeywordSource.class));
            assertInstanceOf(NoOpSiteRankingSource.class,context.getBean(SiteRankingSource.class));
            assertEquals(List.of(),context.getBean(RelatedKeywordSource.class).relatedKeywords("q",List.of()));
            assertEquals(List.of(),context.getBean(SiteRankingSource.class).rankSites("q",List.of()));
        });
    }
    @Configuration(proxyBeanMethods=false)
    static class Contributions {
        @Bean RelatedKeywordSource keywords() { return (q,pages)->List.of(new RelatedKeyword("[假資料] term",pages.size())); }
        @Bean SiteRankingSource sites() { return (q,pages)->List.of(new SiteRanking("https://show.example/",7,
            new SiteNode("https://show.example/","[假資料] root",7,List.of()))); }
    }
    @Test void contributorBeansReplaceDefaultsWithoutPrimaryOrChangesToA() {
        new ApplicationContextRunner().withUserConfiguration(Contributions.class,IntegrationHooksConfiguration.Defaults.class).run(context->{
            assertEquals(1,context.getBeansOfType(RelatedKeywordSource.class).size());
            assertEquals(1,context.getBeansOfType(SiteRankingSource.class).size());
            assertFalse(context.getBean(RelatedKeywordSource.class) instanceof NoOpRelatedKeywordSource);
            assertFalse(context.getBean(SiteRankingSource.class) instanceof NoOpSiteRankingSource);
        });
    }
    @Test void everyOrdinarySearchComputesRelatedTermsFromFinalRankedResults() {
        var calls=new AtomicInteger();
        var service=new DefaultSearchService((q,limit)->List.of(page(1),page(4)),new QueryProcessor(),new ResultMerger(),new RankingAlgorithm());
        service.setRelatedKeywordSource((q,pages)->{
            calls.incrementAndGet();assertEquals(List.of(page(4)),pages);
            assertThrows(UnsupportedOperationException.class,()->pages.add(page(2)));
            return List.of(new RelatedKeyword("[假資料] term",1));
        });
        assertEquals(1,service.search("show",1).relatedKeywords().get(0).pageCount());
        service.search("show",1,null,123L);
        assertEquals(2,calls.get());
    }
    @Test void ordinaryEndpointDoesNotInvokeWebsiteHookAndNoOpSerializesEmptyArray() throws Exception {
        var counter=new AtomicInteger();var source=mock(SiteRankingSource.class);
        var service=search(counter);
        var mvc=MockMvcBuilders.standaloneSetup(new SearchController(service,new SiteRankingService(service,source,300,16))).build();
        mvc.perform(get("/api/search").param("q","show")).andExpect(status().isOk()).andExpect(jsonPath("$.relatedKeywords").isEmpty());
        verifyNoInteractions(source);
    }
    @Test void websiteEndpointPreservesTreeScoresAndCachesSameQuery() throws Exception {
        var calls=new AtomicInteger();var siteCalls=new AtomicInteger();
        var service=search(calls);
        SiteRankingSource source=(q,pages)->{
            siteCalls.incrementAndGet();assertEquals(List.of(page(4),page(3),page(2)),pages);
            return List.of(new SiteRanking("https://show.example/",9,new SiteNode("https://show.example/","[假資料] root",4,
                List.of(new SiteNode("https://show.example/child","[假資料] child",5,List.of())))));
        };
        var mvc=MockMvcBuilders.standaloneSetup(new SearchController(service,new SiteRankingService(service,source,300,16))).build();
        for(int i=0;i<2;i++)mvc.perform(get("/api/site-ranking").param("q"," show ")).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].siteScore").value(9)).andExpect(jsonPath("$[0].root.children[0].pageScore").value(5));
        assertEquals(1,calls.get());assertEquals(1,siteCalls.get());
    }
    @Test void blankAndOverlongQueriesDoNotTriggerProviders() {
        var calls=new AtomicInteger();var source=mock(SiteRankingSource.class);
        var ranking=new SiteRankingService(search(calls),source,300,16);
        assertEquals(List.of(),ranking.rankSites(null));assertEquals(List.of(),ranking.rankSites(" "));
        assertEquals(List.of(),ranking.rankSites("x".repeat(301)));
        assertEquals(0,calls.get());verifyNoInteractions(source);
    }
    @Test void failuresAreNotCachedOrRetriedWithinOneCall() {
        var calls=new AtomicInteger();var attempts=new AtomicInteger();
        var ranking=new SiteRankingService(search(calls),(q,pages)->{attempts.incrementAndGet();throw new IllegalStateException("[假資料] 額度不足");},300,16);
        assertThrows(IllegalStateException.class,()->ranking.rankSites("show"));assertEquals(1,attempts.get());
        assertThrows(IllegalStateException.class,()->ranking.rankSites("show"));assertEquals(2,attempts.get());
    }
    @Test void concurrentRequestsShareOneTreeBuild() throws Exception {
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var calls=new AtomicInteger();
        var ranking=new SiteRankingService(search(new AtomicInteger()),(q,pages)->{
            calls.incrementAndGet();entered.countDown();
            try { if(!release.await(5,TimeUnit.SECONDS))throw new IllegalStateException("timeout"); }
            catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
            return List.of();
        },300,16);
        var pool=Executors.newFixedThreadPool(2);
        try {
            var first=pool.submit(()->ranking.rankSites("show"));assertTrue(entered.await(5,TimeUnit.SECONDS));
            var second=pool.submit(()->ranking.rankSites("show"));release.countDown();
            assertEquals(List.of(),first.get(5,TimeUnit.SECONDS));assertEquals(List.of(),second.get(5,TimeUnit.SECONDS));
            assertEquals(1,calls.get());
        } finally {release.countDown();pool.shutdownNow();}
    }
}
