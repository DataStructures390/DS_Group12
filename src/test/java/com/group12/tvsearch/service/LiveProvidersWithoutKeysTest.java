package com.group12.tvsearch.service;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * brave-live and gemini selected but keys blank: the app must start and say honestly that
 * nothing is connected. Inline test properties override any real environment variables,
 * so this test never sends a request even on a machine that has keys set.
 */
@SpringBootTest(properties = {
    "search.web.provider=brave-live", "BRAVE_SEARCH_API_KEY=",
    "ai.provider=gemini", "GEMINI_API_KEY=", "metadata.tmdb.enabled=false"})
@AutoConfigureMockMvc
class LiveProvidersWithoutKeysTest {
    @Autowired MockMvc mvc;

    @Test void searchReportsMissingBraveKeyAndSkipsAi() throws Exception {
        mvc.perform(get("/api/search").param("q", "Breaking Bad"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PROVIDER_ERROR"))
            .andExpect(jsonPath("$.message", containsString("尚未設定 Brave 金鑰")))
            .andExpect(jsonPath("$.results.length()").value(0))
            .andExpect(jsonPath("$.aiCandidates.length()").value(0))
            .andExpect(jsonPath("$.aiNotice", containsString("略過 AI 補救")));
    }

    @Test void collectionBannerSaysNotConnected() throws Exception {
        mvc.perform(get("/api/collection"))
            .andExpect(jsonPath("$.message", containsString("網頁搜尋未連接")));
    }

    @Test void localDemoStillWorks() throws Exception {
        mvc.perform(get("/api/search").param("q", "港灣燈火"))
            .andExpect(jsonPath("$.status").value("PROVIDER_ERROR"))
            .andExpect(jsonPath("$.results.length()", greaterThan(0)));
    }
}
