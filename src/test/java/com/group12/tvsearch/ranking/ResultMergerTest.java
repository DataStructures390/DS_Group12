package com.group12.tvsearch.ranking;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.model.ResultCategory;
import com.group12.tvsearch.model.SearchResult;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * One test per clause of the URL de-duplication rule in docs/LOCAL_SEARCH_CONTRACT.md.
 * All URLs are synthetic (.example / example.org); no network access.
 */
class ResultMergerTest {
    @Test void keepsHigherWeightedTotalInsteadOfFirstOrHigherKeywordScore() {
        var first = new SearchResult("https://show.example/a", "[假資料] first", "", "BRAVE",
            ResultCategory.SERIES_INFORMATION, 100, 0, 0, 0);
        var better = new SearchResult("https://SHOW.example:443/a#later", "[假資料] better", "", "BRAVE",
            ResultCategory.SERIES_INFORMATION, 80, 100, 100, 100);
        assertEquals(List.of(better), new ResultMerger().deduplicate(List.of(first, better)));
    }
    private static String canon(String url) { return ResultMerger.canonicalUrl(url); }

    private static void same(String a, String b) {
        assertEquals(canon(a), canon(b), a + " should be treated as the same page as " + b);
    }

    private static void different(String a, String b) {
        assertNotEquals(canon(a), canon(b), a + " should stay distinct from " + b);
    }

    private static SearchResult result(String url, String title) {
        return new SearchResult(url, title, "", "fixture.example",
                ResultCategory.SERIES_INFORMATION, 0, 0, 0, 0);
    }

    @Test void keepsTheFirstCandidateAndItsOrder() {
        var first = result("https://show.example/a", "first");
        var other = result("https://show.example/b", "other");
        var duplicate = result("HTTPS://SHOW.EXAMPLE/a#later", "duplicate");
        assertEquals(List.of(first, other),
                new ResultMerger().deduplicate(List.of(first, other, duplicate)));
        assertTrue(new ResultMerger().deduplicate(List.of()).isEmpty());
    }

    @Test void lowercasesSchemeAndHostOnly() {
        assertEquals("https://show.example/Path", canon("HTTPS://Show.EXAMPLE/Path"));
        different("https://show.example/Path", "https://show.example/path");
    }

    @Test void removesOnlyTheDefaultPortForEachScheme() {
        assertEquals("http://show.example/a", canon("http://show.example:80/a"));
        assertEquals("https://show.example/a", canon("https://show.example:443/a"));
        assertEquals("https://show.example:8443/a", canon("https://show.example:8443/a"));
        assertEquals("http://show.example:443/a", canon("http://show.example:443/a"));
    }

    @Test void dropsFragmentsAndNormalizesDotSegmentsAndEmptyRootPath() {
        same("https://show.example/a#cast", "https://show.example/a");
        assertEquals("https://show.example/s1/e2", canon("https://show.example/s1/./x/../e2"));
        same("https://show.example", "https://show.example/");
    }

    @Test void preservesTrailingSlashPercentEncodingAndQueryOrder() {
        different("https://show.example/a/", "https://show.example/a");
        different("https://show.example/a%2Fb", "https://show.example/a/b");
        different("https://show.example/s?b=2&a=1", "https://show.example/s?a=1&b=2");
        assertEquals("https://show.example/s?b=2&a=1", canon("https://show.example/s?b=2&a=1#top"));
    }

    @Test void doesNotGuessHttpsOrTrackingEquivalence() {
        different("http://show.example/a", "https://show.example/a");
        different("https://show.example/a?utm_source=x", "https://show.example/a");
    }

    @Test void trimsSurroundingWhitespace() {
        assertEquals("https://show.example/a", canon("  https://show.example/a \n"));
    }

    @Test void relativeAndNonHttpUrlsKeepExactIdentity() {
        assertEquals("/demo/documents/harbor-info#x", canon("/demo/documents/harbor-info#x"));
        different("/demo/documents/Harbor-info", "/demo/documents/harbor-info");
        assertEquals("FTP://Show.EXAMPLE/a", canon("FTP://Show.EXAMPLE/a"));
    }

    @Test void chineseWikiVariantsMergeWithoutRewritingTheWinningLink() {
        var first = result("https://zh.wikipedia.org/zh-Hant/絕命毒師","[假資料] 繁體");
        var better = new SearchResult("https://zh.m.wikipedia.org/zh-cn/绝命毒师#cast","[假資料] 简体","","TAVILY",
            ResultCategory.SERIES_INFORMATION,100,100,100,100);
        var rows = List.of(first,better,result("https://zh.wikipedia.org/zh-Hans/绝命毒师","[假資料]"),
            result("https://zh.wikipedia.org/wiki/%E7%B5%95%E5%91%BD%E6%AF%92%E5%B8%AB?variant=zh-tw","[假資料]"));
        assertEquals(List.of(better),new ResultMerger().deduplicate(rows));
    }

    @Test void distinctArticlesRevisionsAndOtherSitesAreNotChineseVariants() {
        var rows = List.of("https://zh.wikipedia.org/wiki/絕命毒師","https://zh.wikipedia.org/wiki/絕命毒師集數列表",
            "https://zh.wikipedia.org/wiki/絕命毒師?oldid=234","https://en.wikipedia.org/wiki/絕命毒師",
            "https://wiki.example/zh-hans/绝命毒师","https://wiki.example/zh-hant/絕命毒師")
            .stream().map(url -> result(url,"[假資料]")).toList();
        assertEquals(rows,new ResultMerger().deduplicate(rows));
    }
}
