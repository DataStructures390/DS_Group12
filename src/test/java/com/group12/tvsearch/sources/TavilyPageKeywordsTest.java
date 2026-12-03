package com.group12.tvsearch.sources;
import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.group12.tvsearch.ranking.*;
import com.group12.tvsearch.model.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
class TavilyPageKeywordsTest {
    private final Clock clock=Clock.fixed(Instant.parse("2026-12-03T00:00:00Z"),ZoneOffset.UTC);
    private String json(String raw) {
        return "{\"results\":[{\"url\":\"https://review.example/a\",\"title\":\"[假資料] dark dark\",\"content\":\"dark\",\"raw_content\":"+raw+"}]}";
    }
    @Test void fullTextTravelsAsPageContentAndOnlyChangesK() {
        var old=new TavilyResultMapper(clock).map(json("\"dark dark dark\""),"dark","TAVILY").get(0);
        var row=new TavilyResultMapper(clock,true).map(json("\"dark dark dark\""),"dark","TAVILY").get(0);
        // Enabled mode uses its own uniform formula; disabled mode keeps the old coverage.
        assertEquals(88.8,row.keywordRelevance()); assertEquals(100,old.keywordRelevance());
        assertEquals(old.seriesRelevance(),row.seriesRelevance()); assertEquals(old.sourceRelevance(),row.sourceRelevance());
        assertEquals(old.freshness(),row.freshness()); assertEquals("dark dark dark",row.pageContent().text());
        assertEquals(3,row.keywordEvidence().bodyMatches()); assertEquals(1,row.originalRank()); assertEquals("dark",row.originalQuery());
    }
    @Test void missingNullBlankOrWrongTypeBodyCountsAsZeroWithoutChangingDisabledMode() {
        for (String raw:List.of("null","\"\"","\"   \"","{}")) {
            var a=new TavilyResultMapper(clock).map(json(raw),"dark","TAVILY").get(0);
            var b=new TavilyResultMapper(clock,true).map(json(raw),"dark","TAVILY").get(0);
            assertEquals(100,a.keywordRelevance()); assertNull(a.keywordEvidence());
            assertEquals(86.9,b.keywordRelevance()); assertNull(b.pageContent());
            assertEquals(0,b.keywordEvidence().bodyMatches()); assertEquals(13,b.keywordEvidence().weightedTotal());
        }
        var off=new TavilyResultMapper(clock,false).map(json("\"dark\""),"dark","TAVILY").get(0);
        assertNull(off.pageContent()); assertEquals(100,off.keywordRelevance());
    }
    @Test void originalRanksReferToUnfilteredResponseAndSurviveRankingAndDedup() {
        // Titles avoid the query word so coverage is 0 and only the page-text bonus separates the duplicates.
        String response="{\"results\":[{\"url\":\"ftp://invalid.example/a\",\"title\":\"[假資料] dark\"},"
            +"{\"url\":\"https://review.example/a\",\"title\":\"[假資料] review\",\"raw_content\":\"dark\"},"
            +"{\"url\":\"https://review.example/b\",\"title\":\"[假資料] review\",\"raw_content\":\"dark dark dark dark\"},"
            +"{\"url\":\"https://review.example/a#duplicate\",\"title\":\"[假資料] review\",\"raw_content\":\"dark "+"dark ".repeat(40)+"\"}]}";
        var mapped=new TavilyResultMapper(clock,true).map(response," DARK ","TAVILY");
        assertEquals(List.of(2,3,4),mapped.stream().map(SearchResult::originalRank).toList());
        var ranked=new RankingAlgorithm().rank(new ResultMerger().deduplicate(mapped),5);
        assertEquals(2,ranked.size()); assertEquals(4,ranked.get(0).result().originalRank());
        assertEquals("dark",ranked.get(0).result().originalQuery());
    }
    @Test void cachedMetadataDoesNotCauseAdditionalRequests() {
        var calls=new AtomicInteger();
        var client=new TavilyWebSearchClient((q,n) -> { calls.incrementAndGet(); return Optional.of(json("\"dark\"")); },
            new TavilyResultMapper(clock,true),"TAVILY","notice",List.of());
        var cache=new CachedWebSearchClient(client,Duration.ofSeconds(300),2,clock);
        var cold=cache.searchOutcome("dark",20); var warm=cache.searchOutcome(" DARK ",20);
        assertEquals(cold.results(),warm.results()); assertTrue(warm.cacheHit()); assertEquals(0,warm.requests());
        assertEquals(1,calls.get()); assertNotNull(warm.results().get(0).pageContent());
    }
    @Test void responseShowsRankAndCountEvidenceWithoutPublishingTheEntireBody() throws Exception {
        var row=new TavilyResultMapper(clock,true).map(json("\"dark dark\""),"dark","TAVILY").get(0);
        var serialized=new ObjectMapper().readTree(new ObjectMapper().writeValueAsString(row));
        assertEquals(1,serialized.path("originalRank").asInt());
        assertEquals(2,serialized.path("keywordEvidence").path("bodyMatches").asInt());
        assertFalse(serialized.has("pageContent"));
        var local=new SearchResult("https://local.example/a","[假資料] local","","LOCAL",ResultCategory.SERIES_INFORMATION,0,0,0,0);
        assertNull(local.originalRank()); assertNull(local.pageContent());
    }
}
