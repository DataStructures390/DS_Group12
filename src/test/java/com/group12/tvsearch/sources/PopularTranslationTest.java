package com.group12.tvsearch.sources;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.alias.AliasCatalog;
import com.group12.tvsearch.model.Series;
import com.group12.tvsearch.sources.PopularTranslationStore.Source;
import com.group12.tvsearch.sources.TmdbAccessException.Reason;
import java.io.ByteArrayInputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A's offline fixture and small temporary catalogs; no network, no real TMDB cache. */
class PopularTranslationTest {
    @TempDir Path temporary;
    private static final Clock NOW = Clock.fixed(Instant.parse("2026-12-01T08:00:00Z"), ZoneOffset.UTC);
    private static final TmdbFixtureClient FIXTURE = new TmdbFixtureClient();

    private PopularCatalogStore catalog(List<Long> ids) throws Exception {
        var store = new PopularCatalogStore(temporary.resolve("catalog.sqlite"), 500, true, NOW);
        store.addPage(new TmdbCatalogSource.Page(1, 1, ids));
        for (long id : ids) {
            var series = FIXTURE.resolveSeriesById(id).orElse(new Series(id, "Synthetic " + id, "US", "tmdb:tv:" + id));
            store.finish(id, Optional.of(new TmdbCatalogSource.Basic(series, series.originalTitle(), "en", "2020-01-01")));
        }
        return store;
    }

    private static PopularTranslationStore titles(PopularCatalogStore catalog) throws Exception {
        return new PopularTranslationStore(catalog, NOW);
    }

    private static String run(TmdbClient client, PopularTranslationStore store, int budget) throws Exception {
        return new PopularTranslationImporter(client, store, () -> {})
            .run(budget, new PrintStream(OutputStream.nullOutputStream()));
    }

    private static Set<Long> found(PopularSearchProvider provider, String name) {
        return provider.candidates(name).stream().map(Series::id).collect(Collectors.toSet());
    }

    /** Fails with the given reason for chosen IDs and records every series asked for. */
    private static TmdbClient failing(Map<Long, Reason> reasons, List<Long> asked) {
        return new TmdbClient() {
            @Override public Optional<Series> resolveSeries(String title) { return Optional.empty(); }
            @Override public List<TmdbTranslation> tvTranslations(long id) {
                asked.add(id);
                if (reasons.containsKey(id)) throw new TmdbAccessException(reasons.get(id));
                return List.of(new TmdbTranslation("zh", "TW", "[假資料] 譯名 " + id));
            }
        };
    }

    @Test void importedTitlesAreSearchableAndSharedOnesListEverySeries() throws Exception {
        var catalog = catalog(TmdbFixtureClient.ids());
        assertTrue(new PopularSearchProvider(catalog).candidates("[假資料] 化學老師").isEmpty());
        int before = catalog.state().requests();
        assertEquals("COMPLETE", run(FIXTURE, titles(catalog), 2500));
        assertEquals(6, catalog.state().requests() - before);
        var provider = new PopularSearchProvider(catalog);
        for (String name : List.of("[假資料] 化學老師", "[假資料] 化学老师", "[假資料] 化學導師",
                "[假資料] ケミストリー・クラス", "[假資料] 케미스트리 클래스", "[假資料] 絕命化學", "[假資料] cc"))
            assertEquals(Set.of(TmdbFixtureClient.CHEMISTRY), found(provider, name), name);
        var shared = provider.search(TmdbFixtureClient.SHARED_TITLE, 10, null);
        assertEquals("AMBIGUOUS_SERIES", shared.status());
        assertEquals(2, shared.results().size());
        assertTrue(provider.description().contains("3 部有 TMDB 提供的譯名"), provider.description());
    }

    @Test void everyTitleKeepsItsSourceLocaleAndTimeApartFromCheckedAliases() throws Exception {
        var catalog = catalog(TmdbFixtureClient.ids());
        run(FIXTURE, titles(catalog), 2500);
        var rows = PopularTranslationStore.load(catalog);
        assertTrue(rows.contains(new PopularTranslationStore.Title(TmdbFixtureClient.CHEMISTRY, Source.TMDB_TRANSLATION,
            "zh", "TW", "[假資料] 化學老師", "", NOW.instant())));
        assertTrue(rows.contains(new PopularTranslationStore.Title(TmdbFixtureClient.CHEMISTRY, Source.TMDB_ALTERNATIVE,
            "", "US", "[假資料] CC", "common abbreviation", NOW.instant())));
        assertEquals("TMDB 翻譯", Source.TMDB_TRANSLATION.label());
        assertEquals("TMDB 其他名稱", Source.TMDB_ALTERNATIVE.label());
        assertTrue(catalog.snapshot().aliases().stream().noneMatch(a -> a.alias().title().contains("化學老師")));
    }

    @Test void blankAndRepeatedNamesAreSkippedButEachLanguageIsKept() throws Exception {
        var catalog = catalog(List.of(1L));
        titles(catalog).save(1, List.of(new TmdbTranslation("en", "US", "Fake Show"),
                new TmdbTranslation("en", "US", " FAKE  show "), new TmdbTranslation("de", "DE", "Fake Show")),
            List.of(new TmdbAlternativeTitle("GB", "fake show", ""), new TmdbAlternativeTitle("GB", "Other", ""),
                new TmdbAlternativeTitle("GB", "OTHER", "")));
        assertEquals(List.of("GB:Other", "DE:Fake Show", "US:Fake Show"), PopularTranslationStore.load(catalog).stream()
            .map(t -> t.region() + ":" + t.title()).toList());
    }

    @Test void checkedAliasAndTmdbTitleOfTheSameSeriesAreOneCandidate() throws Exception {
        var catalog = catalog(TmdbFixtureClient.ids());
        run(FIXTURE, titles(catalog), 2500);
        String json = """
            [{"tmdbTvId":900001,"language":"zh-Hant","alias":"[假資料] 化學老師","source":"https://a.example/1",
              "checkedAt":"2026-12-01","status":"VERIFIED"},
             {"tmdbTvId":900002,"language":"zh-Hant","alias":"[假資料] 夜班","source":"https://a.example/2",
              "checkedAt":"2026-12-01","status":"VERIFIED"}]""";
        var provider = new PopularSearchProvider(catalog,
            AliasCatalog.load(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)), NOW));
        assertEquals("TMDB_CATALOG_RESULTS", provider.search("[假資料] 化學老師", 10, null).status());
        // Checked for one series and a TMDB title of another: both stay, neither is chosen.
        assertEquals(Set.of(900002L, 900003L), found(provider, "[假資料] 夜班"));
    }

    @Test void unreadableSeriesIsSkippedAndOnlyItIsRetriedNextTime() throws Exception {
        var store = titles(catalog(List.of(1L, 2L, 3L)));
        for (Reason reason : List.of(Reason.MALFORMED_RESPONSE, Reason.TIMEOUT, Reason.HTTP_ERROR, Reason.NETWORK)) {
            assertEquals("COMPLETE_WITH_FAILURES", run(failing(Map.of(2L, reason), new ArrayList<>()), store, 100));
            assertEquals(new PopularTranslationStore.Progress(3, 2, 1), store.progress());
        }
        var asked = new ArrayList<Long>();
        assertEquals("COMPLETE", run(failing(Map.of(), asked), store, 100));
        assertEquals(List.of(2L), asked);
        assertEquals("COMPLETE", run(failing(Map.of(), asked), store, 100));
        assertEquals(1, asked.size());
    }

    @Test void failureOfTheSecondRequestSavesNothingForThatSeries() throws Exception {
        var catalog = catalog(List.of(1L));
        var store = titles(catalog);
        var client = new TmdbClient() {
            @Override public Optional<Series> resolveSeries(String title) { return Optional.empty(); }
            @Override public List<TmdbTranslation> tvTranslations(long id) {
                return List.of(new TmdbTranslation("ja", "JP", "[假資料] x"));
            }
            @Override public List<TmdbAlternativeTitle> tvAlternativeTitles(long id) {
                throw new TmdbAccessException(Reason.TIMEOUT);
            }
        };
        assertEquals("COMPLETE_WITH_FAILURES", run(client, store, 10));
        assertTrue(PopularTranslationStore.load(catalog).isEmpty());
        assertEquals(List.of(1L), store.pending());
    }

    @Test void rejectedKeyRateLimitAndInterruptionStopAtOnceAndKeepFinishedSeries() throws Exception {
        var store = titles(catalog(List.of(1L, 2L, 3L)));
        for (Reason reason : List.of(Reason.AUTHENTICATION, Reason.RATE_LIMITED, Reason.INTERRUPTED)) {
            var asked = new ArrayList<Long>();
            assertEquals(reason, assertThrows(TmdbAccessException.class,
                () -> run(failing(Map.of(2L, reason), asked), store, 100)).reason());
            assertFalse(asked.contains(3L));
            assertEquals(new PopularTranslationStore.Progress(3, 1, 0), store.progress());
        }
        assertEquals(List.of(2L, 3L), store.pending());
    }

    @Test void fiveFailuresInARowStopButScatteredOnesDoNot() throws Exception {
        var ids = LongStream.rangeClosed(1, 12).boxed().toList();
        var store = titles(catalog(ids));
        var scattered = new HashMap<Long, Reason>();
        ids.stream().filter(id -> id % 5 != 0).forEach(id -> scattered.put(id, Reason.NETWORK));
        assertEquals("COMPLETE_WITH_FAILURES", run(failing(scattered, new ArrayList<>()), store, 100));
        assertEquals(new PopularTranslationStore.Progress(12, 2, 10), store.progress());
        var asked = new ArrayList<Long>();
        assertEquals("TOO_MANY_FAILURES", run(failing(scattered, asked), store, 100));
        assertEquals(PopularTranslationImporter.MAX_CONSECUTIVE_FAILURES, asked.size());
    }

    @Test void requestBudgetNeverStartsASeriesItCannotFinish() throws Exception {
        var store = titles(catalog(List.of(1L, 2L, 3L)));
        var asked = new ArrayList<Long>();
        assertEquals("REQUEST_BUDGET", run(failing(Map.of(), asked), store, 5));
        assertEquals(List.of(1L, 2L), asked);
        assertEquals("COMPLETE", run(failing(Map.of(), asked), store, 2));
        assertThrows(IllegalArgumentException.class, () -> run(failing(Map.of(), asked), store, 1));
        assertThrows(IllegalArgumentException.class, () -> run(failing(Map.of(), asked), store, 2501));
    }

    @Test void invalidSaveRollsBackAndKeepsTheEarlierTitles() throws Exception {
        var catalog = catalog(List.of(1L));
        var store = titles(catalog);
        assertThrows(SQLException.class,
            () -> store.save(99, List.of(new TmdbTranslation("ja", "JP", "[假資料] x")), List.of()));
        store.save(1, List.of(new TmdbTranslation("ja", "JP", "[假資料] first")), List.of());
        var broken = Arrays.asList(new TmdbTranslation("ja", "JP", "[假資料] second"), null);
        assertThrows(NullPointerException.class, () -> store.save(1, broken, List.of()));
        assertEquals(List.of("[假資料] first"), PopularTranslationStore.load(catalog).stream()
            .map(PopularTranslationStore.Title::title).toList());
    }

    @Test void titlesShareTheCatalogExpiryAndAnEmptyCatalogIsReported() throws Exception {
        var empty = new PopularCatalogStore(temporary.resolve("empty.sqlite"), 500, true, NOW);
        assertEquals("CATALOG_EMPTY", run(FIXTURE, titles(empty), 10));
        var now = new Instant[] {NOW.instant()};
        var clock = new Clock() {
            @Override public Instant instant() { return now[0]; }
            @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        };
        catalog(List.of(1L, 2L));
        var catalog = new PopularCatalogStore(temporary.resolve("catalog.sqlite"), 500, false, clock);
        var store = new PopularTranslationStore(catalog, clock);
        var expiry = catalog.state().expiresAt();
        run(failing(Map.of(), new ArrayList<>()), store, 2);
        assertEquals(expiry, catalog.state().expiresAt());
        now[0] = expiry;
        var asked = new ArrayList<Long>();
        assertThrows(SQLException.class, () -> run(failing(Map.of(), asked), store, 100));
        assertTrue(asked.isEmpty());
        assertThrows(SQLException.class, () -> PopularTranslationStore.load(catalog));
    }
}
