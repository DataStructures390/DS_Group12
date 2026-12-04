package com.group12.tvsearch.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.group12.tvsearch.model.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties={"search.web.provider=tavily-fixture","search.page.provider=fixture","ai.provider=none","metadata.tmdb.enabled=false"})
@AutoConfigureMockMvc
@Import(IntegrationHooksSpringTest.Contributors.class)
class IntegrationHooksSpringTest {
    @TestConfiguration(proxyBeanMethods=false)
    static class Contributors {
        final AtomicInteger terms=new AtomicInteger(),trees=new AtomicInteger();
        @Bean RelatedKeywordSource keywords() { return (q,pages)->{
            terms.incrementAndGet();return List.of(new RelatedKeyword("[假資料] term",pages.size()));
        }; }
        @Bean @org.springframework.context.annotation.Primary SiteRankingSource sites(com.group12.tvsearch.sources.PageSource pageSource) { return (q,pages)->{
            trees.incrementAndGet();
            assertTrue(pages.size()<=3);
            assertTrue(pageSource.content("https://drama.example/").isPresent());
            return List.of(new SiteRanking("https://drama.example/",3,new SiteNode("https://drama.example/","[假資料] root",3,List.of())));
        }; }
    }
    @Autowired MockMvc mvc;
    @Autowired Contributors hooks;

    @Test void springWiresBIntoFallbackSearchAndSnapshotResponsesWithoutInvokingC() throws Exception {
        int terms=hooks.terms.get(),trees=hooks.trees.get();
        for(int i=0;i<2;i++)mvc.perform(get("/api/search").param("q","Breaking Bad")).andExpect(status().isOk())
            .andExpect(jsonPath("$.relatedKeywords[0].term").value("[假資料] term"))
            .andExpect(jsonPath("$.relatedKeywords[0].pageCount").value(5));
        assertEquals(terms+2,hooks.terms.get());assertEquals(trees,hooks.trees.get());
    }
    @Test void springWiresCOnlyOnDemandAndUsesSharedPageSourceAndRankingCache() throws Exception {
        int trees=hooks.trees.get();
        for(int i=0;i<2;i++)mvc.perform(get("/api/site-ranking").param("q","Breaking Bad"))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].rootUrl").value("https://drama.example/"));
        assertEquals(trees+1,hooks.trees.get());
    }
}
