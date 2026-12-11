package com.group12.tvsearch.query;

import static org.junit.jupiter.api.Assertions.*;

import com.group12.tvsearch.alias.AliasCatalog;
import com.group12.tvsearch.model.RelatedKeyword;
import com.group12.tvsearch.model.ResultCategory;
import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.sources.PageContent;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** All page text here is project-authored [假資料]; nothing is fetched. */
class RelatedKeywordDeriverTest {
    private static final String ALIASES = """
        [{"tmdbTvId":101,"status":"VERIFIED","language":"en","alias":"Fake Show",
          "source":"https://alias.example/101","checkedAt":"2026-12-01"},
         {"tmdbTvId":101,"status":"VERIFIED","language":"zh-Hant","alias":"假影集",
          "source":"https://alias.example/101","checkedAt":"2026-12-01"},
         {"tmdbTvId":202,"status":"VERIFIED","language":"zh-Hant","alias":"夜行列車",
          "source":"https://alias.example/202","checkedAt":"2026-12-01"}]
        """;
    private static AliasCatalog catalog;
    private static Set<String> stopwords;
    private static Set<String> functionChars;

    @BeforeAll static void load() throws IOException {
        catalog = AliasCatalog.load(new ByteArrayInputStream(ALIASES.getBytes(StandardCharsets.UTF_8)),
                Clock.fixed(Instant.parse("2026-12-06T00:00:00Z"), ZoneOffset.UTC));
        stopwords = RelatedKeywordDeriver.loadStopwords();
        functionChars = RelatedKeywordDeriver.loadFunctionChars();
    }

    private static RelatedKeywordDeriver deriver() {
        return new RelatedKeywordDeriver(catalog, stopwords, functionChars);
    }

    private static SearchResult page(String url, String text) {
        return new SearchResult(url, "[假資料] " + url, "", "FIXTURE", ResultCategory.SERIES_INFORMATION,
                0, 0, 0, 0, text == null ? null : new PageContent(url, "", text), 1, "q", null);
    }

    private static SearchResult snippetOnly(String url, String snippet) {
        return new SearchResult(url, "[假資料] " + url, snippet, "FIXTURE", ResultCategory.SERIES_INFORMATION, 0, 0, 0, 0);
    }

    private static List<String> terms(List<RelatedKeyword> keywords) {
        return keywords.stream().map(RelatedKeyword::term).toList();
    }

    @Test void emptyInputGivesEmptyList() {
        assertEquals(List.of(), deriver().relatedKeywords("", List.of(page("https://a.example/", "theme theme"))));
        assertEquals(List.of(), deriver().relatedKeywords(null, List.of()));
        assertEquals(List.of(), deriver().relatedKeywords("Fake Show", List.of()));
        assertEquals(List.of(), deriver().relatedKeywords("Fake Show", null));
    }

    @Test void onePageIsNotEnoughToCallATermShared() {
        assertEquals(List.of(), deriver().relatedKeywords("Fake Show",
                List.of(page("https://a.example/", "[假資料] theme theme setting"))));
    }

    @Test void pageCountIsDistinctPagesAndOrderIsStable() {
        var pages = List.of(
                page("https://a.example/1", "[假資料] theme theme theme setting performer"),
                page("https://a.example/2", "[假資料] theme setting"),
                page("https://a.example/3", "[假資料] theme performer rehearsal"));
        var first = deriver().relatedKeywords("Fake Show", pages);
        // Same pages and occurrences: the longer term comes first.
        assertEquals(List.of(new RelatedKeyword("theme", 3), new RelatedKeyword("performer", 2),
                new RelatedKeyword("setting", 2)), first);
        assertEquals(first, deriver().relatedKeywords("Fake Show", pages));
    }

    @Test void stopwordsQueryWordsAndShortWordsAreLeftOut() {
        var pages = List.of(
                page("https://a.example/1", "[假資料] The fake show and the theme of it 2026"),
                page("https://a.example/2", "[假資料] the FAKE Show with the theme of it 2026"));
        assertEquals(List.of(new RelatedKeyword("theme", 2)), deriver().relatedKeywords("Fake Show", pages));
    }

    @Test void everyCheckedTitleOfTheNamedSeriesIsLeftOutIncludingItsNgrams() {
        var pages = List.of(
                page("https://a.example/1", "[假資料] 假影集 演員表 Fake Show staff"),
                page("https://a.example/2", "[假資料] 假影集的演員表 fake show staff"));
        var result = terms(deriver().relatedKeywords("Fake Show", pages));
        assertTrue(result.contains("演員表"), result.toString());
        assertTrue(result.contains("staff"), result.toString());
        for (String gone : List.of("假影集", "假影", "影集", "fake", "show")) assertFalse(result.contains(gone), gone);
    }

    @Test void seriesIdOnResultsAlsoExcludesThatSeriesTitles() {
        var pages = List.of(
                page("https://a.example/1", "[假資料] 夜行列車 車站").withSeriesId(202L),
                page("https://a.example/2", "[假資料] 夜行列車 車站"));
        var result = terms(deriver().relatedKeywords("night train", pages));
        assertEquals(List.of("車站"), result);
    }

    @Test void bigramOnlySeenInsideOneTrigramIsReplacedByIt() {
        var pages = List.of(
                page("https://a.example/1", "[假資料] 演員表"),
                page("https://a.example/2", "[假資料] 演員表"));
        assertEquals(List.of("演員表"), terms(deriver().relatedKeywords("Fake Show", pages)));
    }

    @Test void bigramWithItsOwnOccurrencesIsKept() {
        var pages = List.of(
                page("https://a.example/1", "[假資料] 演員表，演員"),
                page("https://a.example/2", "[假資料] 演員表，演員"));
        var result = terms(deriver().relatedKeywords("Fake Show", pages));
        assertEquals("演員", result.get(0), result.toString());
        assertTrue(result.contains("演員表"));
    }

    @Test void fourCharacterPhraseIsOneTermNotOverlappingPieces() {
        var pages = List.of(
                page("https://a.example/1", "[假資料] 虛構角色 theme"),
                page("https://a.example/2", "[假資料] 虛構角色 theme"));
        assertEquals(List.of("theme", "虛構角色"), terms(deriver().relatedKeywords("Fake Show", pages)));
    }

    @Test void sentenceSharedByEveryPageIsTemplateTextAndDropped() {
        String template = "這是自寫測試文字，不是真實劇情或評論。";
        var pages = List.of(
                page("https://a.example/1", "[假資料] theme 場景 " + template),
                page("https://a.example/2", "[假資料] theme 場景 " + template),
                page("https://a.example/3", "[假資料] setting " + template));
        // 這是自寫測試文字 (8) and 不是真實劇情或評論 (9) exceed MAX_PHRASE; none of their pieces remain.
        assertEquals(List.of("theme", "場景"), terms(deriver().relatedKeywords("Fake Show", pages)));
    }

    @Test void koreanAndKatakanaRunsAreWholeWordsAndHiraganaIsSkipped() {
        var pages = List.of(
                page("https://a.example/1", "[假資料] 배우 キャスト の です"),
                page("https://a.example/2", "[假資料] 배우 キャスト の です"));
        assertEquals(Set.of("배우", "キャスト"), Set.copyOf(terms(deriver().relatedKeywords("Fake Show", pages))));
    }

    @Test void sameUrlCountsOncePagesWithoutTextFallBackToSnippet() {
        var pages = List.of(
                page("https://a.example/", "[假資料] theme"),
                page("https://A.EXAMPLE:443/#again", "[假資料] theme"),
                page("https://a.example/none", null),
                snippetOnly("https://b.example/", "[假資料] theme setting"),
                snippetOnly("https://c.example/", " "));
        assertEquals(List.of(new RelatedKeyword("theme", 2)), deriver().relatedKeywords("Fake Show", pages));
    }

    @Test void readsOnlyTheTopPagesAndReturnsAtMostEightTerms() {
        var pages = new ArrayList<SearchResult>();
        String words = "aaaa bbbb cccc dddd eeee ffff gggg hhhh iiii jjjj";
        for (int i = 0; i < RelatedKeywordDeriver.MAX_PAGES; i++) pages.add(page("https://a.example/" + i, words));
        pages.add(page("https://a.example/late1", "latecomer"));
        pages.add(page("https://a.example/late2", "latecomer"));
        var result = deriver().relatedKeywords("Fake Show", pages);
        assertEquals(RelatedKeywordDeriver.MAX_TERMS, result.size());
        // Full ties fall back to the order in which terms first appeared.
        assertEquals(List.of("aaaa", "bbbb", "cccc", "dddd", "eeee", "ffff", "gggg", "hhhh"), terms(result));
        assertFalse(terms(result).contains("latecomer"));
    }

    /** The 2026-12-07 live run (#81) gave 他的、最後、人的、發現、小孩、特的、開始、真的 for 絕命毒師. */
    @Test void chineseFragmentsWithFunctionCharactersAreLeftOut() {
        var pages = List.of(
                page("https://a.example/1", "[假資料] 化學老師懷特的故事。他的學生傑西，最後兩人的關係改變，真的開始發現祕密。"),
                page("https://a.example/2", "[假資料] 懷特的妻子發現他的祕密，傑西真的很害怕，最後開始逃亡。"),
                page("https://a.example/3", "[假資料] 劇中懷特的轉變，傑西開始發現人的祕密，他的最後選擇真的令人意外。"));
        var result = terms(deriver().relatedKeywords("絕命毒師", pages));
        // 懷特 only ever appears as 懷特的; the fragment must not take its place.
        for (String kept : List.of("懷特", "傑西", "祕密")) assertTrue(result.contains(kept), kept + " in " + result);
        for (String gone : List.of("他的", "人的", "特的", "真的", "懷特的", "最後", "發現", "開始"))
            assertFalse(result.contains(gone), gone + " in " + result);
        for (String term : result)
            assertTrue(term.codePoints().noneMatch(c -> functionChars.contains(Character.toString(c))), term);
    }

    /** The live run also gave watch、english、cast、series、episodes and ptt、bbs、easeries. */
    @Test void interfaceWordsAndSiteNamesAreLeftOut() {
        var pages = List.of(
                page("https://a.example/1", "[假資料] Watch in English. Cast, episodes, series. PTT BBS EAseries. Jesse, Skyler."),
                page("https://a.example/2", "[假資料] watch english; cast; episodes; series; ptt; bbs; easeries; jesse; skyler"),
                page("https://a.example/3", "[假資料] Skyler. Jesse. Season 1 episode 2, IMDb, Netflix."));
        var result = terms(deriver().relatedKeywords("Fake Show", pages));
        assertTrue(result.containsAll(List.of("jesse", "skyler")), result.toString());
        for (String gone : List.of("watch", "english", "cast", "episodes", "series", "ptt", "bbs", "easeries"))
            assertFalse(result.contains(gone), gone + " in " + result);
    }

    /** The live run split Lee Jung-jae and Hwang Dong-hyuk into lee、jung、jae、dong. */
    @Test void namePartsThatAlwaysSitTogetherBecomeOneName() {
        var pages = List.of(
                page("https://a.example/1", "[假資料] Lee Jung-jae and Hwang Dong-hyuk. Jesse Pinkman, Skyler."),
                page("https://a.example/2", "[假資料] Hwang Dong-hyuk directed. Lee Jung-jae stars. Jesse Pinkman."),
                page("https://a.example/3", "[假資料] lee jung jae; Jesse; Skyler"));
        var keywords = deriver().relatedKeywords("Fake Show", pages);
        var result = terms(keywords);
        assertTrue(keywords.contains(new RelatedKeyword("lee jung jae", 3)), result.toString());
        assertTrue(keywords.contains(new RelatedKeyword("hwang dong hyuk", 2)), result.toString());
        for (String gone : List.of("lee", "jung", "jae", "hwang", "dong", "hyuk"))
            assertFalse(result.contains(gone), gone + " in " + result);
        // Jesse also appears alone on page 3, so Jesse Pinkman is not one fixed name here.
        assertTrue(result.contains("jesse"), result.toString());
        assertFalse(result.contains("jesse pinkman"), result.toString());
    }

    @Test void twoLetterPartMayJoinANameOnlyInTheMiddle() {
        var pages = List.of(
                page("https://a.example/1", "[假資料] Jung Ho-yeon. theme ab"),
                page("https://a.example/2", "[假資料] Jung Ho-yeon. theme ab"));
        assertEquals(Set.of("jung ho yeon", "theme"), Set.copyOf(terms(deriver().relatedKeywords("Fake Show", pages))));
    }

    @Test void runOfMoreThanFourGluedWordsStaysSeparate() {
        var pages = List.of(
                page("https://a.example/1", "[假資料] alpha bravo charlie delta echo"),
                page("https://a.example/2", "[假資料] alpha bravo charlie delta echo"));
        assertEquals(Set.of("alpha", "bravo", "charlie", "delta", "echo"),
                Set.copyOf(terms(deriver().relatedKeywords("Fake Show", pages))));
    }

    @Test void bundledStopwordListLoads() {
        assertTrue(stopwords.contains("the"));
        assertTrue(stopwords.contains("假資料"));
        assertTrue(stopwords.containsAll(List.of("watch", "english", "cast", "ptt", "bbs", "easeries")));
        assertFalse(stopwords.stream().anyMatch(w -> w.startsWith("#")));
        assertTrue(functionChars.containsAll(List.of("的", "了", "是", "在", "和", "人")));
        assertFalse(functionChars.stream().anyMatch(w -> w.startsWith("#")));
    }
}
