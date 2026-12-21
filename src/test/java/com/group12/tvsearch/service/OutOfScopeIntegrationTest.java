package com.group12.tvsearch.service;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties={"search.web.provider=tavily-fixture","metadata.tmdb.enabled=false","metadata.person.provider=none",
    "search.collection=demo","search.local-demo.enabled=false","ai.provider=none"})
@AutoConfigureMockMvc
class OutOfScopeIntegrationTest {
    @Autowired MockMvc mvc;
    @Test void characterHintsReachTheCompactUiAndSurviveCategoryChanges() throws Exception {
        mvc.perform(get("/api/search").param("q","老白"))
            .andExpect(jsonPath("$.query").value("老白"))
            .andExpect(jsonPath("$.results.length()",greaterThan(0)))
            .andExpect(jsonPath("$.characterHints[0].work").value("絕命毒師"))
            .andExpect(jsonPath("$.characterHints[0].character").value("華特·懷特"))
            .andExpect(jsonPath("$.characterHints[0].mediaType").value("LIVE_ACTION"))
            .andExpect(jsonPath("$.characterHints[0].searched").value(true))
            .andExpect(jsonPath("$.characterHints[0].label").value("真人影集"));
        mvc.perform(get("/api/search").param("q","老白").param("category","SERIES_INFORMATION"))
            .andExpect(jsonPath("$.characterHints[0].searched").value(true))
            .andExpect(jsonPath("$.diagnostics.snapshotHit").value(true));
        mvc.perform(get("/api/search").param("q","芙莉蓮"))
            .andExpect(jsonPath("$.results.length()").value(0))
            .andExpect(jsonPath("$.characterHints[0].label").value("動畫（不在收錄範圍）"))
            .andExpect(jsonPath("$.characterHints[0].searched").value(false));
    }
    @Test void animationAndMovieHaveOnlyClearlyMarkedExtensionResults() throws Exception {
        for(String[] sample:new String[][]{{"[假資料] 動畫查詢","動畫"},{"[假資料] 電影查詢","電影"}}) {
            mvc.perform(get("/api/search").param("q",sample[0]))
                .andExpect(jsonPath("$.results.length()").value(0))
                .andExpect(jsonPath("$.outOfScope[0].reason").value(sample[1]))
                .andExpect(jsonPath("$.outOfScope[0].source").value("TAVILY_FIXTURE"))
                .andExpect(jsonPath("$.outOfScope[0].notice").value("不在收錄範圍、未經作品驗證"))
                .andExpect(jsonPath("$.outOfScope[0].seriesId").doesNotExist())
                .andExpect(jsonPath("$.message").value("這個查詢跟真人影集無關（或找不到符合的真人影集），但你可能想找："));
            mvc.perform(get("/api/search").param("q",sample[0]).param("category","SERIES_INFORMATION"))
                .andExpect(jsonPath("$.outOfScope[0].reason").value(sample[1]))
                .andExpect(jsonPath("$.diagnostics.snapshotHit").value(true))
                .andExpect(jsonPath("$.diagnostics.webRequests").value(0));
        }
    }
    @Test void liveActionAndEmptyQueriesRetainExistingBehavior() throws Exception {
        mvc.perform(get("/api/search").param("q","Breaking Bad"))
            .andExpect(jsonPath("$.results.length()",greaterThan(0)))
            .andExpect(jsonPath("$.outOfScope.length()").value(0));
        mvc.perform(get("/api/search").param("q","[假資料] 未知查詢"))
            .andExpect(jsonPath("$.outOfScope.length()").value(0))
            .andExpect(jsonPath("$.message",not(containsString("但你可能想找"))));
    }
}
