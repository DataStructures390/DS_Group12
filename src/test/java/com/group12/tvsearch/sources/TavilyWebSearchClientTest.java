package com.group12.tvsearch.sources;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.model.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class TavilyWebSearchClientTest {
    private final TavilyResultMapper mapper = new TavilyResultMapper(Clock.fixed(Instant.parse("2026-12-03T00:00:00Z"), ZoneOffset.UTC));

    @Test void providerAnswerAndScoreNeverAffectFourFactors() {
        String template = "{\"answer\":\"ignored\",\"results\":[{\"title\":\"Breaking Bad\",\"url\":\"https://ptt.cc/a\",\"content\":\"Breaking Bad discussion\",\"score\":%s,\"published_date\":\"Wed, 02 Dec 2026 00:00:00 GMT\"}]}";
        var low = mapper.map(template.formatted("0.01"), "breaking bad", "TAVILY");
        var high = mapper.map(template.formatted("0.99"), "breaking bad", "TAVILY");
        assertEquals(low, high);
        var row = low.get(0);
        assertEquals(100, row.keywordRelevance()); assertEquals(100, row.seriesRelevance());
        assertEquals(70, row.sourceRelevance()); assertEquals(100, row.freshness());
        assertEquals(ResultCategory.COMMUNITY_DISCUSSION, row.category());
    }

    @Test void invalidUrlsAndMissingTitlesAreSkippedAndMalformedEnvelopeFails() {
        var rows = mapper.map("{\"results\":[{\"title\":\"q\",\"url\":\"javascript:bad\"},{\"url\":\"https://ptt.cc/a\"},{\"title\":\"q\",\"url\":\"https://dcard.tw/a\"}]}", "q", "TAVILY");
        assertEquals(1, rows.size());
        for (String body : List.of("bad", "{}", "null", "{\"results\":{}}"))
            assertThrows(TavilySearchException.class, () -> mapper.map(body, "q", "TAVILY"));
    }

    @Test void fixturesAreExplicitlySyntheticAndUseReservedHosts() {
        var fixture = TavilyFixtureTransport.fromClasspath();
        assertFalse(fixture.sampleQueries().isEmpty());
        for (String query : List.of("breaking bad", "絕命毒師", "squid game")) {
            var rows = mapper.map(fixture.fetch(query, 20).orElseThrow(), query, "TAVILY_FIXTURE");
            assertFalse(rows.isEmpty());
            for (var row : rows) {
                assertTrue(row.title().startsWith("[假資料]"));
                assertTrue(java.net.URI.create(row.url()).getHost().toLowerCase().endsWith(".example"));
            }
        }
    }

    @Test void bothTavilyProvidersAndExistingChoicesRemainSelectable() {
        var config = new WebSearchConfiguration();
        assertInstanceOf(TavilyWebSearchClient.class, config.webSearchClient("tavily-fixture"));
        var live = config.webSearchClient("tavily-live");
        assertInstanceOf(TavilyWebSearchClient.class, live);
        assertTrue(live.searchOutcome("q", 20).problem().contains("TAVILY_API_KEY"));
        assertInstanceOf(NoOpWebSearchClient.class, config.webSearchClient("none"));
        assertInstanceOf(BraveWebSearchClient.class, config.webSearchClient("brave-live"));
        assertInstanceOf(BraveWebSearchClient.class, config.webSearchClient("brave-fixture"));
    }
}
