package com.group12.tvsearch.service;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties={"search.web.provider=tavily-fixture","search.web.tavily.include-raw-content=true",
    "ai.provider=none","metadata.tmdb.enabled=false","search.local-demo.enabled=false"})
@AutoConfigureMockMvc
class TavilyPageKeywordsIntegrationTest {
    @Autowired MockMvc mvc;
    @Test void originalRankAndKeywordEvidenceSurviveSearchApiAndCategorySnapshot() throws Exception {
        mvc.perform(get("/api/search").param("q","Breaking Bad"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.results.length()",greaterThan(0)))
            .andExpect(jsonPath("$.results[0].result.originalRank",greaterThan(0)))
            .andExpect(jsonPath("$.results[0].result.originalQuery").value("breaking bad"))
            .andExpect(jsonPath("$.results[0].result.keywordEvidence.bodyMatches",greaterThan(0)))
            .andExpect(jsonPath("$.results[0].result.pageContent").doesNotExist());
        mvc.perform(get("/api/search").param("q","Breaking Bad").param("category","COMMUNITY_DISCUSSION"))
            .andExpect(jsonPath("$.diagnostics.snapshotHit").value(true))
            .andExpect(jsonPath("$.diagnostics.webRequests").value(0))
            .andExpect(jsonPath("$.results[0].result.originalRank",greaterThan(0)));
    }
}
