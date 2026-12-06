package com.group12.tvsearch.query;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.group12.tvsearch.service.RelatedKeywordSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/** B's deriver on the offline Tavily fixture ([假資料] page text from #73); no network. */
@SpringBootTest(properties={"search.web.provider=tavily-fixture","search.web.tavily.include-raw-content=true",
    "search.page.provider=fixture","ai.provider=none","metadata.tmdb.enabled=false",
    "search.collection=demo","search.local-demo.enabled=false"})
@AutoConfigureMockMvc
class RelatedKeywordFixtureIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired RelatedKeywordSource source;

    @Test void deriverReplacesTheNoOpDefault() {
        assertInstanceOf(RelatedKeywordDeriver.class, source);
    }

    @Test void searchResponseCarriesSharedFixtureTermsWithoutQueryOrMarker() throws Exception {
        mvc.perform(get("/api/search").param("q","Breaking Bad"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.relatedKeywords.length()",allOf(greaterThan(0),lessThanOrEqualTo(RelatedKeywordDeriver.MAX_TERMS))))
            .andExpect(jsonPath("$.relatedKeywords[*].term",hasItems("character","theme","performer","setting")))
            .andExpect(jsonPath("$.relatedKeywords[*].term",everyItem(not(in(java.util.List.of(
                "breaking","bad","假資料","資料","dark"))))))
            .andExpect(jsonPath("$.relatedKeywords[*].pageCount",everyItem(greaterThanOrEqualTo(RelatedKeywordDeriver.MIN_PAGE_COUNT))))
            .andExpect(jsonPath("$.diagnostics.aiRequests").value(0))
            .andExpect(jsonPath("$.diagnostics.tmdbRequests").value(0));
    }
}
