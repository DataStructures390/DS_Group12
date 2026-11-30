package com.group12.tvsearch.alias;

import static org.junit.jupiter.api.Assertions.*;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Synthetic names, IDs and .example sources only. */
class AliasCatalogTest {
    private static final Clock NOW = Clock.fixed(Instant.parse("2026-12-01T04:00:00Z"), ZoneOffset.UTC);

    private static String row(long id, String language, String alias) {
        return """
            {"tmdbTvId":%d,"language":"%s","alias":"%s","source":"https://alias.example/%d",
             "checkedAt":"2026-12-01","status":"VERIFIED"}""".formatted(id, language, alias, id);
    }

    private static AliasCatalog load(String... rows) throws IOException {
        return raw("[" + String.join(",", rows) + "]", NOW);
    }

    private static AliasCatalog raw(String json, Clock clock) throws IOException {
        return AliasCatalog.load(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)), clock);
    }

    @Test void fiveLanguageNamesFindTheSameSeries() throws Exception {
        var catalog = load(row(1, "zh-Hant", "假劇甲"), row(1, "zh-Hans", "假剧甲"), row(1, "en", "Fake Show"),
            row(1, "ja", "フェイク・ドラマ"), row(1, "ko", "가짜 드라마"));
        assertTrue(catalog.rejected().isEmpty());
        for (String name : List.of("假劇甲", "假剧甲", "Fake Show", "フェイク・ドラマ", "가짜 드라마"))
            assertEquals(Set.of(1L), catalog.find(name), name);
        assertEquals(5, catalog.aliasesOf(1).size());
        assertEquals(new VerifiedAlias(1, "zh-Hant", "假劇甲", "https://alias.example/1",
            LocalDate.of(2026, 12, 1)), catalog.aliasesOf(1).get(0));
    }

    @Test void lookupUsesTheSameNormalizationAsQueries() throws Exception {
        var catalog = load(row(1, "en", "Fake Show"));
        assertEquals(Set.of(1L), catalog.find("  ＦＡＫＥ   show "));
        assertTrue(catalog.find("Fake").isEmpty());
        assertTrue(catalog.find("").isEmpty());
        assertTrue(catalog.find(null).isEmpty());
        assertTrue(catalog.aliasesOf(99).isEmpty());
    }

    @Test void sharedNameKeepsEverySeries() throws Exception {
        var catalog = load(row(1, "en", "Shared Fake"), row(2, "en", "shared fake"));
        assertTrue(catalog.rejected().isEmpty());
        assertEquals(Set.of(1L, 2L), catalog.find("Shared Fake"));
    }

    @Test void regionalTranslationsInOneLanguageAreAllKept() throws Exception {
        var catalog = load(row(1, "zh-Hant", "假劇台譯"), row(1, "zh-Hant", "假劇港譯"));
        assertTrue(catalog.rejected().isEmpty());
        assertEquals(Set.of(1L), catalog.find("假劇台譯"));
        assertEquals(Set.of(1L), catalog.find("假劇港譯"));
    }

    @Test void invalidRecordIsLeftOutWithItsPositionWhileValidOnesStay() throws Exception {
        var catalog = load(row(1, "en", "First Fake"),
            row(2, "en", "No Source").replace("\"source\":\"https://alias.example/2\",", ""),
            row(3, "en", "Third Fake"));
        assertEquals(List.of(new AliasCatalog.Rejection(2, "缺少 source")), catalog.rejected());
        assertTrue(catalog.find("No Source").isEmpty());
        assertEquals(2, catalog.aliases().size());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "\"tmdbTvId\":1 | \"tmdbTvId\":0 | tmdbTvId",
        "\"tmdbTvId\":1 | \"tmdbTvId\":-5 | tmdbTvId",
        "\"tmdbTvId\":1 | \"tmdbTvId\":1.5 | tmdbTvId",
        "\"tmdbTvId\":1 | \"tmdbTvId\":\"1\" | tmdbTvId",
        "\"tmdbTvId\":1 | \"tmdbTvId\":99999999999999999999 | tmdbTvId",
        "\"tmdbTvId\":1 | \"other\":1 | tmdbTvId",
        "\"en\" | \"fr\" | language",
        "\"en\" | null | language",
        "\"Fake Show\" | \"  \" | alias",
        "\"Fake Show\" | \"待確認\" | alias",
        "\"Fake Show\" | 7 | alias",
        "https://alias.example/1 | http://alias.example/1 | source",
        "https://alias.example/1 | alias.example | source",
        "https://alias.example/1 | https://user@alias.example/1 | source",
        "https://alias.example/1 | https://bad url | source",
        "2026-12-01 | 2026/12/01 | checkedAt",
        "2026-12-01 | 2026-02-30 | checkedAt",
        "2026-12-01 | 2026-12-02 | checkedAt",
        "VERIFIED | PENDING | status",
        "\"VERIFIED\" | null | status"
    })
    void eachInvalidFieldIsRejectedWithAReasonNamingIt(String valid, String invalid, String field) throws Exception {
        String good = row(1, "en", "Fake Show");
        String bad = good.replace(valid, invalid);
        assertNotEquals(good, bad);
        var catalog = load(bad);
        assertTrue(catalog.aliases().isEmpty());
        assertEquals(1, catalog.rejected().size());
        assertTrue(catalog.rejected().get(0).reason().contains(field), catalog.rejected().get(0).reason());
    }

    @Test void overlongNamesAndNonObjectsAreRejected() throws Exception {
        assertTrue(load(row(1, "en", "a".repeat(200))).rejected().isEmpty());
        var catalog = load(row(1, "en", "a".repeat(201)), "\"text\"", "null");
        assertTrue(catalog.aliases().isEmpty());
        assertEquals(List.of(1, 2, 3), catalog.rejected().stream().map(AliasCatalog.Rejection::position).toList());
    }

    @Test void duplicateOfTheSameSeriesAndLanguageIsReportedOnce() throws Exception {
        var catalog = load(row(1, "en", "Fake Show"), row(1, "en", "FAKE  SHOW"), row(1, "ja", "Fake Show"));
        assertEquals(2, catalog.aliases().size());
        assertEquals(1, catalog.rejected().size());
        assertEquals(2, catalog.rejected().get(0).position());
        assertEquals(Set.of(1L), catalog.find("fake show"));
    }

    @Test void todayInTaiwanIsNotTreatedAsTheFuture() throws Exception {
        // 2026-12-01 01:00 in Taiwan is still 2026-11-30 in UTC.
        var clock = Clock.fixed(Instant.parse("2026-11-30T17:00:00Z"), ZoneOffset.UTC);
        assertTrue(raw("[" + row(1, "en", "Fake Show") + "]", clock).rejected().isEmpty());
    }

    @Test void seriesOutsideTheLocalCatalogAreIgnoredWithoutBeingErrors() throws Exception {
        var catalog = load(row(1, "en", "Shared Fake"), row(2, "en", "Shared Fake"), row(3, "en", "Other Fake"));
        var local = catalog.restrictedTo(Set.of(1L));
        assertEquals(Set.of(1L), local.find("Shared Fake"));
        assertTrue(local.find("Other Fake").isEmpty());
        assertTrue(local.rejected().isEmpty());
        assertEquals(Set.of(1L, 2L), catalog.find("Shared Fake"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}", "null", "[", "[] []", "not json"})
    void fileThatIsNotOneJsonArrayIsRefused(String json) {
        assertTrue(assertThrows(IOException.class, () -> raw(json, NOW)).getMessage().contains("別名檔"));
    }

    @Test void emptyArrayIsAnEmptyCatalogAndAMissingFileIsAnError() throws Exception {
        assertTrue(load().aliases().isEmpty());
        assertTrue(assertThrows(IOException.class,
            () -> AliasCatalog.fromClasspath("/data/aliases/missing.json", NOW)).getMessage().contains("找不到"));
    }
}
