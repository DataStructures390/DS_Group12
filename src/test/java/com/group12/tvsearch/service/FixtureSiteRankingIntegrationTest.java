package com.group12.tvsearch.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.sources.PageSource;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.test.web.servlet.MockMvc;

/** B stand-in plus C's merged real site scorer; fixture only, no network. */
@SpringBootTest(properties={"search.web.provider=tavily-fixture","search.page.provider=fixture",
    "search.web.tavily.include-raw-content=true","metadata.tmdb.enabled=false","ai.provider=none",
    "search.collection=demo","search.local-demo.enabled=false"})
@AutoConfigureMockMvc
@Import(FixtureSiteRankingIntegrationTest.Contributors.class)
class FixtureSiteRankingIntegrationTest {
    @TestConfiguration(proxyBeanMethods=false)
    static class Contributors {
        @Bean RelatedKeywordSource keywords() {
            return (q,pages) -> List.of("performer","character","setting","theme").stream()
                .map(term -> new RelatedKeyword(term,(int)pages.stream().filter(r -> r.pageContent()!=null
                    && r.pageContent().text().contains(term)).map(SearchResult::url).distinct().count()))
                .filter(term -> term.pageCount()>=2).toList();
        }
    }

    @Autowired MockMvc mvc;
    @Autowired PageSource pages;
    @Test void siteRankingUsesActualSearchUrlsAndBuildsTheThreeLevelFixtureTree() throws Exception {
        var response=mvc.perform(get("/api/site-ranking").param("q","Breaking Bad"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var sites=new com.fasterxml.jackson.databind.ObjectMapper().readTree(response);
        com.fasterxml.jackson.databind.JsonNode root=null;
        for(var site:sites) if(site.path("rootUrl").asText().equals("https://drama.example/")) {
            assertTrue(site.path("siteScore").asDouble()>0); root=site.path("root");
        }
        assertNotNull(root); assertTrue(root.path("contentAvailable").asBoolean());
        var grandchild=root.path("children").get(0).path("children").get(0);
        assertEquals("https://drama.example/series/breaking-bad",grandchild.path("url").asText());
        assertTrue(grandchild.path("contentAvailable").asBoolean());
        // Availability is explicit and independent of score; titles remain source values.
        var unavailable=root.path("children").get(2);
        assertEquals(0,unavailable.path("pageScore").asDouble());
        assertFalse(unavailable.path("contentAvailable").asBoolean(true));
        assertEquals("",unavailable.path("title").asText());
        var leaf=root.path("children").get(1);
        assertEquals(0,leaf.path("pageScore").asDouble());
        assertTrue(leaf.path("contentAvailable").asBoolean());
        assertEquals(0,pages.status().requests());
    }
    @Test void diverseBodiesReachTheRelatedKeywordHookAndApiWithoutExposingText() throws Exception {
        mvc.perform(get("/api/search").param("q","Breaking Bad"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.relatedKeywords[*].term",hasItems("character","theme","performer","setting")))
            .andExpect(jsonPath("$.relatedKeywords[*].pageCount",everyItem(greaterThanOrEqualTo(2))))
            .andExpect(jsonPath("$.results[0].result.pageContent").doesNotExist())
            .andExpect(jsonPath("$.diagnostics.aiRequests").value(0))
            .andExpect(jsonPath("$.diagnostics.tmdbRequests").value(0));
    }
}
