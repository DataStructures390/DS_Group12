package com.group12.tvsearch.alias;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.alias.AliasCoverage.Agreement;
import com.group12.tvsearch.alias.AliasCoverage.Coverage;
import com.group12.tvsearch.alias.AliasCoverage.Verdict;
import com.group12.tvsearch.model.Series;
import com.group12.tvsearch.sources.PopularCatalogStore;
import com.group12.tvsearch.sources.PopularTranslationStore;
import com.group12.tvsearch.sources.TmdbAlternativeTitle;
import com.group12.tvsearch.sources.TmdbCatalogSource;
import com.group12.tvsearch.sources.TmdbTranslation;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Small temporary catalog with synthetic titles; no network, no real TMDB cache. */
class AliasCoverageTest {
    @TempDir Path temporary;
    private static final Clock NOW = Clock.fixed(Instant.parse("2026-12-02T04:00:00Z"), ZoneOffset.UTC);
    private PopularCatalogStore catalog;
    private PopularTranslationStore titles;

    @BeforeEach void emptyCatalog() throws Exception {
        catalog = new PopularCatalogStore(temporary.resolve("catalog.sqlite"), 500, true, NOW);
        // Popularity order deliberately differs from ID order.
        catalog.addPage(new TmdbCatalogSource.Page(1, 1, List.of(5L, 1L, 2L, 3L, 4L)));
        add(1, "Fake One", "US", "en");
        add(2, "가짜 드라마", "KR", "ko");
        add(3, "假台劇", "TW", "zh");
        add(4, "假陆剧", "CN", "zh");
        add(5, "Fake Five", "US", "en");
        titles = new PopularTranslationStore(catalog, NOW);
    }

    private void add(long id, String original, String country, String language) throws Exception {
        catalog.finish(id, Optional.of(new TmdbCatalogSource.Basic(
            new Series(id, original, country, "tmdb:tv:" + id), "Display " + id, language, "2020-01-01")));
    }

    private static TmdbTranslation t(String language, String region, String title) {
        return new TmdbTranslation(language, region, title);
    }

    private static AliasCatalog aliases(String... rows) throws Exception {
        var json = new StringBuilder("[");
        for (int i = 0; i < rows.length; i++) {
            String[] r = rows[i].split("\\|");
            json.append(i == 0 ? "" : ",").append("""
                {"tmdbTvId":%s,"language":"%s","alias":"%s","source":"https://alias.example/1",
                 "checkedAt":"2026-12-01","status":"VERIFIED"}""".formatted(r[0], r[1], r[2]));
        }
        return AliasCatalog.load(new ByteArrayInputStream(json.append("]").toString().getBytes(StandardCharsets.UTF_8)), NOW);
    }

    @Test void countsTranslationsOriginalsAndCheckedNamesSeparately() throws Exception {
        titles.save(1, List.of(t("zh", "TW", "假一"), t("ja", "JP", "フェイク")), List.of());
        titles.save(2, List.of(t("zh", "CN", "假剧")), List.of());
        var c = new AliasCoverage(catalog, aliases("5|zh-Hant|假五", "99|zh-Hant|不在清單"));
        assertEquals(new Coverage(1, 2, 3), c.coverage("zh-TW")); // 1; + Taiwan original 3; + checked 5
        assertEquals(new Coverage(1, 2, 2), c.coverage("zh-CN")); // 2; + mainland original 4
        assertEquals(new Coverage(0, 0, 0), c.coverage("zh-HK"));
        assertEquals(new Coverage(0, 1, 1), c.coverage("ko"));
        assertEquals(new Coverage(1, 1, 1), c.coverage("ja"));
        assertEquals(new Coverage(0, 2, 2), c.coverage("en")); // display titles are a fallback, not a translation
        assertEquals(2, c.titledCount());
        assertEquals(3, c.notImportedCount());
        assertEquals(1, c.checkedSeriesCount());
    }

    @Test void alternativeTitlesAreNotTranslations() throws Exception {
        titles.save(1, List.of(), List.of(new TmdbAlternativeTitle("TW", "假別名", "")));
        assertEquals(new Coverage(0, 1, 1), new AliasCoverage(catalog, AliasCatalog.empty()).coverage("zh-TW"));
    }

    @Test void comparesEachLanguageWithItsOwnTagOnly() throws Exception {
        titles.save(1, List.of(t("zh", "TW", "假一"), t("zh", "CN", "假壹"), t("ko", "KR", "가짜"),
            t("ja", "JP", "別の名")), List.of(new TmdbAlternativeTitle("JP", "フェイク", "")));
        titles.save(5, List.of(t("zh", "TW", "台灣名"), t("zh", "HK", "香港名")), List.of());
        var c = new AliasCoverage(catalog, aliases("1|zh-Hant|假一", "1|zh-Hans|假一", "1|ja|フェイク", "1|en|fake ONE",
            "5|zh-Hant|香港名", "5|ko|없음", "2|ko|가짜 드라마"));
        assertEquals(new Agreement(1, 1, 0, 0), c.agreement("zh-Hant"));
        assertEquals(new Agreement(0, 0, 1, 0), c.agreement("zh-Hans"));
        assertEquals(new Agreement(0, 0, 1, 0), c.agreement("ja"));
        assertEquals(new Agreement(1, 0, 0, 0), c.agreement("en"));
        assertEquals(new Agreement(1, 0, 0, 1), c.agreement("ko"));
        assertEquals(2, c.agreement("zh-Hant").compared());
        var japanese = c.comparisons().stream().filter(x -> x.language().equals("ja")).findFirst().orElseThrow();
        assertTrue(japanese.inAlternatives());
        var korean = c.comparisons().stream().filter(x -> x.seriesId() == 2).findFirst().orElseThrow();
        assertTrue(korean.usedOriginal());
        assertEquals(Verdict.MATCH, korean.verdict());
    }

    @Test void hongKongNameIsNotAgreementEvenWithoutATaiwanName() throws Exception {
        titles.save(1, List.of(t("zh", "HK", "香港名")), List.of());
        var c = new AliasCoverage(catalog, aliases("1|zh-Hant|香港名"));
        assertEquals(new Agreement(0, 1, 0, 0), c.agreement("zh-Hant"));
    }

    @Test void oneOfSeveralRegionalNamesIsEnoughToAgree() throws Exception {
        titles.save(1, List.of(t("zh", "TW", "台灣名"), t("zh", "HK", "香港名")), List.of());
        var c = new AliasCoverage(catalog, aliases("1|zh-Hant|香港名", "1|zh-Hant|台灣名"));
        assertEquals(new Agreement(1, 0, 0, 0), c.agreement("zh-Hant"));
        assertEquals(1, c.comparisons().size());
    }

    @Test void namesOfSeveralSeriesAreListedWithEveryOwner() throws Exception {
        titles.save(1, List.of(t("zh", "TW", "共用")), List.of(new TmdbAlternativeTitle("US", "Display 2", "")));
        titles.save(5, List.of(t("zh", "CN", "共用"), t("zh", "TW", "共用")), List.of());
        var shared = new AliasCoverage(catalog, aliases("4|zh-Hant|共用")).sharedNames();
        assertEquals(Set.of("共用", "display 2"), shared.keySet());
        assertEquals(Set.of(1L, 4L, 5L), shared.get("共用"));
    }

    @Test void catalogWithoutImportedTitlesIsReportedAndOrderIsByPopularity() throws Exception {
        var c = new AliasCoverage(catalog, AliasCatalog.empty());
        assertEquals(5, c.notImportedCount());
        assertEquals(0, c.titledCount());
        assertEquals(List.of(5L, 1L, 2L, 3L, 4L), c.series().stream().map(AliasCoverage.SeriesNames::id).toList());
    }

    @Test void summaryHasCountsOnlyAndDetailHasTheNames() throws Exception {
        titles.save(1, List.of(t("zh", "TW", "秘密譯名")), List.of());
        var c = new AliasCoverage(catalog, aliases("1|zh-Hant|人工譯名"));
        String summary = AliasCoverageCommand.summary(c);
        for (String content : List.of("秘密譯名", "人工譯名", "Display", "Fake", "假台劇"))
            assertFalse(summary.contains(content), content);
        assertTrue(summary.contains("| zh-TW | 1（20.0%） | 2（40.0%） | 2（40.0%） | 3 |"), summary);
        assertTrue(summary.contains("| zh-Hant | zh-TW | 1 | 0 | 0 | 1 | 0 | 0.0% |"), summary);
        assertTrue(summary.contains("| ko | ko | 0 | 0 | — | 0 | 0 | — |"), summary);
        String detail = AliasCoverageCommand.detail(c);
        assertTrue(detail.contains("人工：人工譯名\tTMDB：秘密譯名"), detail);
        assertTrue(detail.contains("（譯名匯入未完成）"), detail);
    }

    @Test void commandWritesBothFilesRepeatablyAndRefusesAGitFolder() throws Exception {
        Path output = temporary.resolve("out");
        AliasCoverageCommand.run(temporary.resolve("catalog.sqlite"), output, NOW);
        String first = Files.readString(output.resolve("coverage-summary.md"));
        AliasCoverageCommand.run(temporary.resolve("catalog.sqlite"), output, NOW);
        assertEquals(first, Files.readString(output.resolve("coverage-summary.md")));
        assertTrue(Files.exists(output.resolve("coverage-detail.txt")));
        Path repository = Files.createDirectories(temporary.resolve("repo/.git")).getParent();
        assertThrows(IllegalArgumentException.class, () ->
            AliasCoverageCommand.run(temporary.resolve("catalog.sqlite"), repository.resolve("docs"), NOW));
        assertFalse(Files.exists(repository.resolve("docs")));
    }

    @Test void expiredCatalogIsNotReported() {
        Clock expired = Clock.fixed(Instant.parse("2027-07-01T00:00:00Z"), ZoneOffset.UTC);
        assertThrows(java.sql.SQLException.class, () ->
            AliasCoverageCommand.run(temporary.resolve("catalog.sqlite"), temporary.resolve("out"), expired));
    }
}
