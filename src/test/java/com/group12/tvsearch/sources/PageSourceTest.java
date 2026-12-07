package com.group12.tvsearch.sources;

import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class PageSourceTest {
    @Test void fixtureProvidesThreeLevelsUnavailablePageAndLeaf() {
        var source=FixturePageSource.fromClasspath();
        String root="https://drama.example/";
        assertEquals(3, source.childLinks(root, 20).size());
        assertTrue(source.childLinks(root, 20).contains(root+"series"));
        assertEquals(List.of(root+"series/breaking-bad", root+"series/dark"), source.childLinks(root+"series", 20));
        for (String url:List.of(root, root+"series", root+"series/breaking-bad", root+"leaf")) {
            var page=source.content(url).orElseThrow();
            assertTrue(page.title().startsWith("[假資料]"));
            assertTrue(page.text().startsWith("[假資料]"));
            assertTrue(java.net.URI.create(page.url()).getHost().endsWith(".example"));
        }
        assertTrue(source.content(root+"unavailable").isEmpty());
        assertTrue(source.childLinks(root+"leaf", 20).isEmpty());
        assertTrue(source.content(root+"leaf").isPresent());
        assertEquals(0, source.status().requests());
    }
    @Test void fixtureLimitsAndNormalizesAndNeverThrowsOnUnknownOrInvalidInput() {
        var source=FixturePageSource.fromClasspath();
        assertEquals(1, source.childLinks("https://drama.example/", 1).size());
        assertTrue(source.childLinks("https://drama.example/", 0).isEmpty());
        assertTrue(source.content("https://DRAMA.EXAMPLE:443/leaf#part").isPresent());
        for (String url:Arrays.asList(null,"","bad","ftp://drama.example/a","https://user:pass@drama.example/","https://unknown.example/")) {
            assertTrue(source.content(url).isEmpty()); assertTrue(source.childLinks(url, 20).isEmpty());
        }
    }
    @Test void childrenAreDistinctSameHostAndExcludeTheRoot() {
        String root="https://drama.example/";
        var rows=PageUrls.children(root, List.of(root,root+"a",root+"a#x","https://else.example/a",
            "https://drama.example.evil.example/a","https://sub.drama.example/a","javascript:bad",root+"b"),20);
        assertEquals(List.of(root+"a",root+"b"),rows);
    }
    @Test void defaultConfigurationIsNoneEvenWithAKey() {
        new ApplicationContextRunner().withUserConfiguration(PageSourceConfiguration.class)
            .withPropertyValues("TAVILY_API_KEY=synthetic-test-key")
            .run(ctx -> {
                assertNull(ctx.getStartupFailure());
                var source=ctx.getBean(PageSource.class);
                assertInstanceOf(NoOpPageSource.class,source);
                assertTrue(source.content("https://drama.example/").isEmpty());
                assertTrue(source.status().problem().contains("未啟用"));
            });
    }
    @Test void fixtureAndLiveCanBeSelectedWithoutAnyNetworkAtStartup() {
        var runner=new ApplicationContextRunner().withUserConfiguration(PageSourceConfiguration.class);
        runner.withPropertyValues("search.page.provider=fixture").run(ctx ->
            assertInstanceOf(FixturePageSource.class,ctx.getBean(PageSource.class)));
        runner.withPropertyValues("search.page.provider=tavily-live","TAVILY_API_KEY=").run(ctx -> {
            var source=ctx.getBean(PageSource.class);
            assertInstanceOf(TavilyPageSource.class,source);
            assertEquals(60,source.status().maxCredits()); assertEquals(0,source.status().requests());
            assertTrue(source.status().problem().contains("TAVILY_API_KEY"));
        });
    }

    @Test void defaultBatchMethodWorksForUnchangedFixtureAndNoOpImplementations() {
        var pages=FixturePageSource.fromClasspath().contents(List.of("https://drama.example/","https://drama.example/unavailable"));
        assertEquals(Set.of("https://drama.example/"),pages.keySet());
        assertThrows(UnsupportedOperationException.class,()->pages.clear());
        assertTrue(new NoOpPageSource().contents(List.of("https://drama.example/")).isEmpty());
    }
}
