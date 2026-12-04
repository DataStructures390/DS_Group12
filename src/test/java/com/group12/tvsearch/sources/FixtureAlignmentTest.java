package com.group12.tvsearch.sources;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Clock;
import java.util.*;
import org.junit.jupiter.api.Test;

class FixtureAlignmentTest {
    @Test void everyValidBreakingBadResultHasTheSameTextInBothFixtures() {
        var pages=FixturePageSource.fromClasspath();
        var rows=new TavilyResultMapper(Clock.systemUTC(),true).map(
            TavilyFixtureTransport.fromClasspath().fetch("breaking bad",20).orElseThrow(),"breaking bad","TAVILY_FIXTURE");
        var bodies=new HashSet<String>();
        for(var row:rows) {
            assertEquals("drama.example",java.net.URI.create(row.url()).getHost().toLowerCase());
            var page=pages.content(row.url()).orElseThrow();
            assertEquals(page.text(),row.pageContent().text());
            assertTrue(page.text().startsWith("[假資料]")); bodies.add(page.text());
        }
        assertEquals(5,bodies.size());
        assertTrue(rows.stream().filter(r -> r.pageContent().text().contains("character")).count()>=2);
        assertTrue(rows.stream().filter(r -> r.pageContent().text().contains("theme")).count()>=2);
        assertTrue(pages.content("https://drama.example/unavailable").isEmpty());
        assertTrue(pages.childLinks("https://drama.example/leaf",10).isEmpty());
        assertEquals(0,pages.status().requests());
    }
}
