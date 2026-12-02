package com.group12.tvsearch.service;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Zero budget prevents any outbound call, including on machines with real credentials. */
@SpringBootTest(properties = {"search.web.provider=tavily-live", "TAVILY_API_KEY=synthetic-test-key",
    "search.web.tavily.max-calls=0", "search.collection=curated", "search.local-demo.enabled=false",
    "metadata.tmdb.enabled=false", "ai.provider=none"})
@AutoConfigureMockMvc
class TavilyBudgetIntegrationTest {
    @Autowired MockMvc mvc;
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) throws Exception {
        var database = Files.createTempDirectory("tvsearch-tavily-budget-").resolve("curated.sqlite");
        registry.add("search.curated.database", () -> database.toString());
    }
    @Test void exhaustedBudgetPreservesCuratedResultsAndExplainsReason() throws Exception {
        mvc.perform(get("/api/search").param("q", "Breaking Bad"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message", containsString("網頁搜尋額度已用完")))
            .andExpect(jsonPath("$.results.length()", greaterThan(0)))
            .andExpect(jsonPath("$.diagnostics.webRequests").value(0))
            .andExpect(jsonPath("$.diagnostics.aiRequests").value(0));
    }
}
