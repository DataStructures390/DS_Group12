package com.group12.tvsearch.ai;

import static org.junit.jupiter.api.Assertions.*;

import com.group12.tvsearch.model.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/**
 * Edge cases of the out-of-scope extension list that the original tests do not cover:
 * which reason wins when two rejected rows share one canonical URL, which rows are
 * never eligible (SearchResult itself already rejects a null url or title), and how a kept row is stored. All rows are synthetic [假資料] on .example hosts.
 */
class OutOfScopeCollectorEdgeTest {
    private static SearchResult row(String url, String title, String snippet) {
        return new SearchResult(url, title, snippet, "TAVILY_FIXTURE", ResultCategory.SERIES_INFORMATION, 100, 100, 20, 0);
    }

    private static SearchResult page(String path, String title) {
        return row("https://extension.example/" + path, "[假資料] " + title, "[假資料] 測試內容");
    }

    private static List<String> reasons(OutOfScopeCollector collector) {
        return collector.results(List.of(), List.of()).stream().map(OutOfScopeResult::reason).toList();
    }

    @Test void aSpecificGenreReplacesAnEarlierGenericReasonForTheSameCanonicalUrl() {
        var collector = new OutOfScopeCollector();
        var generic = page("x#first", "A 真人影集");
        collector.fetched(List.of(generic));
        collector.unverified(generic);
        collector.fetched(List.of(page("y", "B [動畫]")));
        assertEquals(List.of("其他非影集", "動畫"), reasons(collector));

        collector.fetched(List.of(page("x", "A [電影]")));
        var out = collector.results(List.of(), List.of());
        assertEquals(List.of("電影", "動畫"), out.stream().map(OutOfScopeResult::reason).toList(),
            "the replaced row keeps its original position");
        assertEquals("https://extension.example/x", out.get(0).url());
        assertEquals("[假資料] A [電影]", out.get(0).title());
    }

    @Test void aLaterGenericRejectionDoesNotOverwriteASpecificGenre() {
        var collector = new OutOfScopeCollector();
        collector.fetched(List.of(page("x", "A [電影]")));
        var generic = page("x#later", "A 真人影集");
        collector.fetched(List.of(generic));
        collector.unverified(generic);
        collector.fetched(List.of(page("x#third", "A [動畫]")));
        var out = collector.results(List.of(), List.of());
        assertEquals(1, out.size());
        assertEquals("電影", out.get(0).reason(), "the first specific genre is kept");
        assertEquals("[假資料] A [電影]", out.get(0).title());
    }

    @Test void keptOrReviewRowsAreNotListedUntilVerificationRejectsThem() {
        var collector = new OutOfScopeCollector();
        collector.fetched(List.of(page("a", "A 真人影集"), page("b", "B"), page("c", "C 討論")));
        assertTrue(collector.results(List.of(), List.of()).isEmpty());
    }

    @Test void unsafeOrIncompleteRowsAreIgnoredEvenIfVerificationLaterRejectsThem() {
        var collector = new OutOfScopeCollector();
        var unsafe = Arrays.asList(
            null,
            row("https://extension.example/blank-title", "   ", ""),
            row("/relative", "[假資料] 相對網址 [電影]", ""),
            row("ftp://extension.example/file", "[假資料] FTP [電影]", ""),
            row("mailto:someone@extension.example", "[假資料] 信箱 [電影]", ""),
            row("https://bad host.example/a", "[假資料] 空白網址 [電影]", ""),
            row("https://user@extension.example/a", "[假資料] 帳號網址 [電影]", ""));
        collector.fetched(unsafe);
        for (var r : unsafe) if (r != null) collector.unverified(r);
        assertTrue(collector.results(List.of(), List.of()).isEmpty());
    }

    @Test void plainHttpIsAcceptedAndStoredRowsAreCanonicalWithAnEmptySnippetForNull() {
        var collector = new OutOfScopeCollector();
        collector.fetched(List.of(
            row("  HTTPS://Extension.EXAMPLE:443/Path#frag  ", "[假資料] A [電影]", null),
            row("http://extension.example/b", "[假資料] B [動畫]", "[假資料] 摘要")));
        var out = collector.results(List.of(), List.of());
        assertEquals(2, out.size());
        assertEquals("https://extension.example/Path", out.get(0).url(), "host lower-cased, default port and fragment removed, path case kept");
        assertEquals("", out.get(0).snippet());
        assertEquals("TAVILY_FIXTURE", out.get(0).source());
        assertEquals("http://extension.example/b", out.get(1).url());
        assertEquals("[假資料] 摘要", out.get(1).snippet());
    }

    @Test void aFormalResultHidesTheExtensionRowEvenWhenItsUrlIsWrittenDifferently() {
        var collector = new OutOfScopeCollector();
        collector.fetched(List.of(page("a", "A [電影]"), page("b", "B [電影]")));
        var formal = row("HTTPS://EXTENSION.example:443/a#section", "[假資料] A", "");
        var out = collector.results(List.of(formal), List.of());
        assertEquals(List.of("https://extension.example/b"), out.stream().map(OutOfScopeResult::url).toList());
    }

    @Test void theReturnedListCannotBeModifiedByCallers() {
        var collector = new OutOfScopeCollector();
        collector.fetched(List.of(page("a", "A [電影]")));
        var out = collector.results(List.of(), List.of());
        assertThrows(UnsupportedOperationException.class, () -> out.add(out.get(0)));
        assertEquals(1, collector.results(List.of(), List.of()).size());
    }
}
