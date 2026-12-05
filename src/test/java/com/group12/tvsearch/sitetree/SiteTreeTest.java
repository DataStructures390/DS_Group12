package com.group12.tvsearch.sitetree;

import com.group12.tvsearch.controller.SearchController;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.ranking.KeywordFrequency;
import com.group12.tvsearch.service.*;
import com.group12.tvsearch.sources.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SiteTreeTest {
    @Configuration(proxyBeanMethods=false)
    @Import(IntegrationHooksConfiguration.class)
    static class Hooks {}
    static final String ROOT = "https://drama.example/";
    static final class Pages implements PageSource {
        final PageSource fixture = FixturePageSource.fromClasspath();
        final Map<String,List<String>> links = new HashMap<>();
        final List<String> reads = new ArrayList<>(), maps = new ArrayList<>();
        boolean generated;
        public Optional<PageContent> content(String url) {
            reads.add(url);
            return generated ? Optional.of(new PageContent(url,"[假資料] Breaking Bad","[假資料] Breaking Bad")) : fixture.content(url);
        }
        public List<String> childLinks(String url, int limit) {
            assertTrue(limit <= 20); maps.add(url);
            return links.getOrDefault(url, fixture.childLinks(url, limit));
        }
    }
    static SearchResult result(String url) {
        return new SearchResult(url,"[假資料] 搜尋結果","[假資料] 摘要不是整頁內文","FIXTURE",
                ResultCategory.SERIES_INFORMATION,100,100,100,100);
    }
    static List<SiteNode> flatten(SiteNode root) {
        var nodes = new ArrayList<SiteNode>(); nodes.add(root);
        root.children().forEach(n -> nodes.addAll(flatten(n))); return nodes;
    }

    @Test void fixtureVisitsBreadthFirstAndStopsAtDepthTwo() {
        var pages = new Pages();
        SiteNode tree = new SiteTreeBuilder(pages).build("Breaking Bad", ROOT);
        assertEquals(List.of(ROOT, ROOT+"series", ROOT+"leaf", ROOT+"unavailable",
                ROOT+"series/breaking-bad", ROOT+"series/dark"), pages.reads);
        assertEquals(List.of(ROOT,ROOT+"series",ROOT+"leaf",ROOT+"unavailable"), pages.maps);
        assertEquals(6,flatten(tree).size());
        assertTrue(tree.children().get(1).children().isEmpty());
    }

    @Test void pagesUseSharedKeywordAlgorithmAndUnavailablePagesAreZero() {
        var source = FixturePageSource.fromClasspath();
        SiteNode tree = new SiteTreeBuilder(source).build("Breaking Bad", ROOT);
        for (SiteNode node : flatten(tree)) {
            var content = source.content(node.url());
            assertEquals(content.isPresent(),node.contentAvailable());
            double expected = content.map(p -> KeywordFrequency.calculate("Breaking Bad",p.title(),"",p.text()).score()).orElse(0d);
            assertEquals(expected,node.pageScore());
        }
        var unavailable = tree.children().get(2);
        assertEquals("",unavailable.title()); assertEquals(0,unavailable.pageScore());
        assertFalse(unavailable.contentAvailable());
        assertTrue(tree.children().get(1).contentAvailable()); // Valid zero-match page, not a failed fetch.
        assertEquals(0,tree.children().get(1).pageScore());
    }

    @Test void emptyBodyDoesNotScoreFromTitleOrSearchSnippet() {
        PageSource source = new PageSource() {
            public Optional<PageContent> content(String url) { return Optional.of(new PageContent(url,"[假資料] Breaking Bad"," ")); }
            public List<String> childLinks(String url,int limit) { return List.of(); }
        };
        SiteNode tree = new SiteTreeBuilder(source).build("Breaking Bad",ROOT);
        assertFalse(tree.contentAvailable()); assertEquals(0,tree.pageScore());
        var api = new SiteScorer(source).rankSites("Breaking Bad",List.of(result(ROOT))).get(0).root();
        assertEquals("[假資料] Breaking Bad",api.title());
        assertFalse(api.contentAvailable()); assertEquals(0,api.pageScore());
    }

    @Test void canonicalUrlDedupRejectsCyclesExternalSubdomainsAndUnsafeUrls() {
        var pages = new Pages(); pages.generated = true;
        pages.links.put(ROOT,List.of(ROOT+"a#one","HTTPS://DRAMA.EXAMPLE:443/a#two",ROOT,
                "https://sub.drama.example/a","https://other.example/a","javascript:bad",
                "https://user@drama.example/a","/relative",ROOT+"b"));
        pages.links.put(ROOT+"a",List.of(ROOT,ROOT+"b",ROOT+"a",ROOT+"c"));
        pages.links.put(ROOT+"b",List.of(ROOT+"c"));
        pages.links.put(ROOT+"c",List.of(ROOT+"too-deep"));
        SiteNode tree = new SiteTreeBuilder(pages).build("Breaking Bad",ROOT+"#fragment");
        assertEquals(List.of(ROOT,ROOT+"a",ROOT+"b",ROOT+"c"),pages.reads);
        assertEquals(List.of(ROOT+"c"),tree.children().get(0).children().stream().map(SiteNode::url).toList());
        assertTrue(tree.children().get(1).children().isEmpty());
        assertFalse(pages.maps.contains(ROOT+"c"));
    }

    @Test void twentyPageLimitIncludesRootAndFailedPagesAndDoesNotFetchOverflow() {
        var pages = new Pages();
        var links = new ArrayList<String>(); links.add(ROOT+"unavailable");
        for (int i=0;i<30;i++) links.add(ROOT+"page"+i);
        pages.links.put(ROOT,links);
        var tree = new SiteTreeBuilder(pages).build("Breaking Bad",ROOT);
        assertEquals(20,flatten(tree).size()); assertEquals(20,pages.reads.size());
        assertEquals(List.of(ROOT),pages.maps); assertFalse(pages.reads.contains(ROOT+"page18"));
    }

    @Test void unavailableParentCanStillHaveDiscoveredChildren() {
        var pages = new Pages(); pages.links.put(ROOT,List.of(ROOT+"unavailable"));
        pages.links.put(ROOT+"unavailable",List.of(ROOT+"leaf"));
        var tree = new SiteTreeBuilder(pages).build("Breaking Bad",ROOT);
        assertFalse(tree.children().get(0).contentAvailable());
        assertTrue(tree.children().get(0).children().get(0).contentAvailable());
    }

    @Test void invalidRootMakesNoSourceCalls() {
        var pages = new Pages();
        assertThrows(IllegalArgumentException.class,()->new SiteTreeBuilder(pages).build("q","file:///tmp/a"));
        assertTrue(pages.reads.isEmpty()); assertTrue(pages.maps.isEmpty());
    }

    @Test void postorderAppliesDecayOncePerEdgeAndPreservesPageScores() {
        var grandchild = new SiteNode(ROOT+"grandchild","[假資料] 孫頁",40,true,List.of());
        var child = new SiteNode(ROOT+"child","[假資料] 子頁",20,true,List.of(grandchild));
        var root = new SiteNode(ROOT,"[假資料] 根頁",10,true,List.of(child,
                new SiteNode(ROOT+"leaf","[假資料] 葉頁",4,true,List.of())));
        assertEquals(32,new SiteScorer(new NoOpPageSource()).score(root));
        assertEquals(10,root.pageScore()); assertEquals(20,child.pageScore());
        assertThrows(UnsupportedOperationException.class,()->root.children().clear());
    }

    @Test void onlyInputTopThreeAreEligibleAndDuplicateRootsDoNotBackfillRankFour() {
        var pages = new Pages();
        var out = new SiteScorer(pages).rankSites("Breaking Bad",List.of(result(ROOT),result(ROOT+"#x"),
                result("/demo/documents/a"),result("https://four.example/")));
        assertEquals(1,out.size()); assertEquals(ROOT,out.get(0).rootUrl());
        assertEquals(1,Collections.frequency(pages.reads,ROOT));
        assertFalse(pages.reads.contains("https://four.example/"));
    }

    @Test void websiteScoresSortDescendingAndTiesPreserveSearchOrder() {
        var out = new SiteScorer(FixturePageSource.fromClasspath()).rankSites("Breaking Bad",
                List.of(result(ROOT+"leaf"),result(ROOT),result(ROOT+"unavailable")));
        assertEquals(List.of(ROOT,ROOT+"leaf",ROOT+"unavailable"),out.stream().map(SiteRanking::rootUrl).toList());
        assertTrue(out.get(0).siteScore()>0);
        assertEquals("",out.get(2).root().title());
        assertFalse(out.get(2).root().contentAvailable());
        assertTrue(out.get(1).root().contentAvailable());
        assertThrows(UnsupportedOperationException.class,()->out.clear());
    }

    @Test void invalidQueriesMakeNoPageCalls() {
        var pages = new Pages(); var scorer = new SiteScorer(pages);
        for(String query : Arrays.asList(null," ","x".repeat(301))) assertTrue(scorer.rankSites(query,List.of(result(ROOT))).isEmpty());
        assertTrue(pages.reads.isEmpty());
    }

    @Test void noOpProviderMarksMissingPagesRatherThanGuessingSearchResultContent() {
        var out = new SiteScorer(new NoOpPageSource()).rankSites("Breaking Bad",List.of(result(ROOT)));
        assertEquals(0,out.get(0).siteScore());
        assertEquals("",out.get(0).root().title());
        assertFalse(out.get(0).root().contentAvailable());
    }

    @Test void componentReplacesNoOpAndUsesInjectedPageSourceWithoutEagerFetches() {
        var pages = new Pages();
        new ApplicationContextRunner().withBean(PageSource.class,()->pages)
                .withUserConfiguration(SiteTreeConfiguration.class,Hooks.class).run(context -> {
                    assertNull(context.getStartupFailure());
                    assertEquals(1,context.getBeansOfType(SiteRankingSource.class).size());
                    assertInstanceOf(SiteScorer.class,context.getBean(SiteRankingSource.class));
                    assertTrue(pages.reads.isEmpty());
                    assertEquals(1,context.getBean(SiteRankingSource.class).rankSites("Breaking Bad",List.of(result(ROOT))).size());
                });
    }

    @Test void existingEndpointBuildsOnlyOnDemandAndReusesRankingCache() throws Exception {
        var pages = new Pages(); SearchService search = (q,limit) -> new SearchResponse(q,"RESULTS","[假資料]",
                List.of(new ScoredSearchResult(result(ROOT),75)));
        var mvc = MockMvcBuilders.standaloneSetup(new SearchController(search,
                new SiteRankingService(search,new SiteScorer(pages),300,16))).build();
        mvc.perform(get("/api/search").param("q","Breaking Bad")).andExpect(status().isOk());
        assertTrue(pages.reads.isEmpty());
        for(int i=0;i<2;i++) mvc.perform(get("/api/site-ranking").param("q","Breaking Bad"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].rootUrl").value(ROOT))
                .andExpect(jsonPath("$[0].root.contentAvailable").value(true))
                .andExpect(jsonPath("$[0].root.children[0].children[0].contentAvailable").value(true))
                .andExpect(jsonPath("$[0].root.children[1].pageScore").value(0))
                .andExpect(jsonPath("$[0].root.children[1].contentAvailable").value(true))
                .andExpect(jsonPath("$[0].root.children[2].pageScore").value(0))
                .andExpect(jsonPath("$[0].root.children[2].title").value(""))
                .andExpect(jsonPath("$[0].root.children[2].contentAvailable").value(false));
        assertEquals(6,pages.reads.size()); assertEquals(4,pages.maps.size());
    }

    @Test void sameScorerSupportsConcurrentIndependentBuilds() throws Exception {
        var scorer = new SiteScorer(FixturePageSource.fromClasspath());
        var pool = Executors.newFixedThreadPool(2);
        try {
            var one = pool.submit(()->scorer.rankSites("Breaking Bad",List.of(result(ROOT))));
            var two = pool.submit(()->scorer.rankSites("Dark",List.of(result(ROOT+"series"))));
            assertEquals(ROOT,one.get(3,TimeUnit.SECONDS).get(0).rootUrl());
            assertEquals(ROOT+"series",two.get(3,TimeUnit.SECONDS).get(0).rootUrl());
        } finally { pool.shutdownNow(); }
    }
}
