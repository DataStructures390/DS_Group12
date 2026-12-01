package com.group12.tvsearch.alias;

import static org.junit.jupiter.api.Assertions.*;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Synthetic names, except the last test which checks the bundled alias file. */
class AliasKeywordExpanderTest {
    private static final Clock NOW = Clock.fixed(Instant.parse("2026-12-01T04:00:00Z"), ZoneOffset.UTC);

    private static String row(long id, String language, String alias) {
        return """
            {"tmdbTvId":%d,"language":"%s","alias":"%s","source":"https://alias.example/%d",
             "checkedAt":"2026-12-01","status":"VERIFIED"}""".formatted(id, language, alias, id);
    }

    private static AliasKeywordExpander expander(String... rows) throws Exception {
        return new AliasKeywordExpander(AliasCatalog.load(new ByteArrayInputStream(
            ("[" + String.join(",", rows) + "]").getBytes(StandardCharsets.UTF_8)), NOW));
    }

    private static AliasKeywordExpander fiveLanguages() throws Exception {
        return expander(row(1, "ko", "가짜 드라마"), row(1, "ja", "フェイク・ドラマ"), row(1, "zh-Hans", "假剧甲"),
            row(1, "zh-Hant", "假劇甲"), row(1, "en", "Fake Show"), row(2, "en", "Other Fake"));
    }

    @Test void addsTheOtherLanguagesInAFixedOrderWithoutTheQueryItself() throws Exception {
        assertEquals(List.of("Fake Show", "假剧甲", "フェイク・ドラマ", "가짜 드라마"), fiveLanguages().expand("假劇甲"));
        assertEquals(List.of("假劇甲", "假剧甲", "フェイク・ドラマ", "가짜 드라마"), fiveLanguages().expand("fake show"));
    }

    @Test void normalizesTheQueryLikeSearchDoes() throws Exception {
        assertEquals(fiveLanguages().expand("fake show"), fiveLanguages().expand("  ＦＡＫＥ   Show "));
    }

    @Test void unknownPartialAndBlankQueriesAreNotExpanded() throws Exception {
        for (String query : new String[] {"芒果", "假劇", "假劇甲 心得", "", "  ", null})
            assertEquals(List.of(), fiveLanguages().expand(query), String.valueOf(query));
        assertEquals(List.of(), fiveLanguages().expand("other fake"));
        assertEquals(List.of(), new AliasKeywordExpander(AliasCatalog.empty()).expand("fake show"));
    }

    @Test void nameSharedByTwoSeriesIsNotExpanded() throws Exception {
        var expander = expander(row(1, "en", "Shared Fake"), row(1, "zh-Hant", "假劇甲"),
            row(2, "en", "Shared Fake"), row(2, "zh-Hant", "假劇乙"));
        assertEquals(List.of(), expander.expand("shared fake"));
    }

    @Test void sharedNameIsNotOfferedWhenExpandingFromAUniqueName() throws Exception {
        var expander = expander(row(1, "en", "Shared Fake"), row(1, "zh-Hant", "假劇甲"), row(1, "ja", "フェイク"),
            row(2, "en", "Shared Fake"));
        assertEquals(List.of("フェイク"), expander.expand("假劇甲"));
    }

    @Test void identicalNamesInTwoLanguagesAppearOnce() throws Exception {
        var expander = expander(row(1, "en", "Fake Show"), row(1, "zh-Hant", "同字"), row(1, "zh-Hans", "同字"));
        assertEquals(List.of("同字"), expander.expand("fake show"));
        assertEquals(List.of("Fake Show"), expander.expand("同字"));
    }

    @Test void regionalNamesAddAtMostOnePerLanguageAndStayWithinTheLimit() throws Exception {
        var expander = expander(row(1, "en", "Fake Show"), row(1, "zh-Hant", "假劇台譯"), row(1, "zh-Hant", "假劇港譯"),
            row(1, "zh-Hans", "假剧"), row(1, "ja", "フェイク"), row(1, "ko", "가짜"));
        assertEquals(List.of("假劇台譯", "假剧", "フェイク", "가짜"), expander.expand("fake show"));
        assertEquals(List.of("Fake Show", "假劇港譯", "假剧", "フェイク", "가짜"), expander.expand("假劇台譯"));
        assertEquals(AliasKeywordExpander.MAX_TERMS, expander.expand("假劇港譯").size());
    }

    @Test void limitMatchesTheSupportedLanguages() {
        assertEquals(AliasCatalog.LANGUAGES.size(), AliasKeywordExpander.MAX_TERMS);
    }

    @Test void resultCannotBeModified() throws Exception {
        assertThrows(UnsupportedOperationException.class, () -> fiveLanguages().expand("fake show").add("x"));
    }

    @Test void bundledAliasesExpandBreakingBad() throws Exception {
        assertEquals(List.of("Breaking Bad", "绝命毒师", "ブレイキング・バッド", "브레이킹 배드"),
            new AliasKeywordExpander(AliasCatalog.fromClasspath()).expand("絕命毒師"));
    }
}
