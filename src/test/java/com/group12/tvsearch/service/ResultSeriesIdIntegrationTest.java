package com.group12.tvsearch.service;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties={"search.web.provider=tavily-fixture","search.collection=demo",
    "search.local-demo.enabled=true","metadata.tmdb.enabled=false","ai.provider=none"})
@AutoConfigureMockMvc
class ResultSeriesIdIntegrationTest {
    @Autowired MockMvc mvc;
    @Test void verifiedWebResultsHaveTheBoundTvIdAndKeepItInCachedCategories() throws Exception {
        mvc.perform(get("/api/search").param("q","Breaking Bad"))
            .andExpect(jsonPath("$.results[*].result.seriesId",everyItem(is(1396))))
            .andExpect(jsonPath("$.results[0].result.seriesId").value(1396));
        mvc.perform(get("/api/search").param("q","Breaking Bad").param("category","SERIES_INFORMATION"))
            .andExpect(jsonPath("$.diagnostics.snapshotHit").value(true))
            .andExpect(jsonPath("$.results[0].result.seriesId").value(1396));
    }
    @Test void syntheticDemoHasNoTmdbIdentity() throws Exception {
        mvc.perform(get("/api/search").param("q","港灣燈火"))
            .andExpect(jsonPath("$.results[0].result.seriesId").value(nullValue()));
    }
}
