package com.group12.tvsearch.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.group12.tvsearch.sources.*;
import com.group12.tvsearch.ai.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties={"metadata.person.provider=fixture","ai.provider=fixture",
    "metadata.tmdb.enabled=false","search.web.provider=tavily-fixture","search.page.provider=fixture",
    "search.collection=demo","search.local-demo.enabled=false","search.web.tavily.include-raw-content=true"})
@AutoConfigureMockMvc
class OfflineFixtureModesIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired PersonCreditsSource people;
    @Autowired TmdbClient tmdb;
    @Test void selectedActorListsFilteredCreditsWithNoRealRequests() throws Exception {
        assertInstanceOf(FixturePersonCreditsSource.class,people); assertInstanceOf(NoOpTmdbClient.class,tmdb);
        mvc.perform(get("/api/search").param("q","[假資料] 林雨晴"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.actor.status").value("ONE_ACTOR"))
            .andExpect(jsonPath("$.actor.selectedPersonId").value(800001))
            .andExpect(jsonPath("$.actor.series.length()").value(4))
            .andExpect(jsonPath("$.actor.series[*].name",everyItem(startsWith("[假資料]"))))
            .andExpect(jsonPath("$.diagnostics.tmdbRequests").value(0))
            .andExpect(jsonPath("$.diagnostics.aiRequests").value(0));
    }
    @Test void sameNameActorsCanBeChosenWithExistingPersonIdParameter() throws Exception {
        mvc.perform(get("/api/search").param("q","[假資料] 王小明"))
            .andExpect(jsonPath("$.actor.status").value("SEVERAL_ACTORS"))
            .andExpect(jsonPath("$.actor.candidates.length()").value(2));
        mvc.perform(get("/api/search").param("q","[假資料] 王小明").param("personId","800002"))
            .andExpect(jsonPath("$.actor.selectedPersonId").value(800002))
            .andExpect(jsonPath("$.actor.series[0].tmdbTvId").value(900107));
    }
    @Test void filmOnlyActorHasAnExplicitEmptySeriesMessage() throws Exception {
        mvc.perform(get("/api/search").param("q","[假資料] Movie Only Actor"))
            .andExpect(jsonPath("$.actor.status").value("ONE_ACTOR"))
            .andExpect(jsonPath("$.actor.selectedPersonId").value(800004))
            .andExpect(jsonPath("$.actor.series.length()").value(0))
            .andExpect(jsonPath("$.actor.message",containsString("沒有符合範圍")));
    }
    @Test void prisonHintGetsVerifiedSyntheticAiCandidatesAndSafeCounters() throws Exception {
        mvc.perform(get("/api/search").param("q","獄方"))
            .andExpect(jsonPath("$.status").value("AI_CANDIDATES"))
            .andExpect(jsonPath("$.results.length()").value(0))
            .andExpect(jsonPath("$.aiCandidates[0].candidate").value("[假資料] 港口日記"))
            .andExpect(jsonPath("$.aiCandidates[0].label",containsString("AI 推測")))
            .andExpect(jsonPath("$.aiCandidates[0].results.length()",greaterThan(0)))
            .andExpect(jsonPath("$.aiCandidates[0].results[*].result.seriesId",everyItem(is(900101))))
            .andExpect(jsonPath("$.aiCandidates[0].results[*].result.url",everyItem(startsWith("https://drama.example/"))))
            .andExpect(jsonPath("$.aiNotice",containsString("[假資料]")))
            .andExpect(jsonPath("$.diagnostics.aiRequests").value(0))
            .andExpect(jsonPath("$.diagnostics.tmdbRequests").value(0));
    }
}
