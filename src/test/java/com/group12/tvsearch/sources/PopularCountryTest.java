package com.group12.tvsearch.sources;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.alias.AliasCatalog;
import com.group12.tvsearch.alias.AliasCoverage;
import com.group12.tvsearch.model.Series;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Synthetic listings only; no network, no real TMDB cache. */
class PopularCountryTest {
    @TempDir Path temporary;
    private static final Clock NOW = Clock.fixed(Instant.parse("2026-12-03T04:00:00Z"), ZoneOffset.UTC);
    private static final PrintStream SILENT = new PrintStream(OutputStream.nullOutputStream());
    private PopularCatalogStore store;

    /** IDs 1 and 2 form the global list; 2 is also Korean, 3 and 7 are rejected by the scope check. */
    @BeforeEach void globalList() throws Exception {
        store = new PopularCatalogStore(temporary.resolve("catalog.sqlite"), 2, true, NOW);
        store.addPage(new TmdbCatalogSource.Page(1, 1, List.of(1L, 2L, 3L)));
        store.finish(1, Optional.of(basic(1, "US")));
        store.finish(2, Optional.of(basic(2, "KR")));
        store.finish(3, Optional.empty());
    }

    private static TmdbCatalogSource.Basic basic(long id, String country) {
        return new TmdbCatalogSource.Basic(new Series(id, "[假資料] Series " + id, country, "tmdb:tv:" + id),
            "[假資料] Series " + id, "ko", "2020-01-01");
    }

    /** Pages of each country; records every request. Series 3 and 7 fail the scope check. */
    private static class Source implements TmdbCatalogSource {
        final Map<String, List<List<Long>>> pages;
        final List<String> requests = new ArrayList<>();
        Source(Map<String, List<List<Long>>> pages) { this.pages = pages; }
        @Override public Page popular(int page) { throw new AssertionError("Global list must not be requested"); }
        @Override public Page discover(String country, int page) {
            requests.add(country + "#" + page);
            var list = pages.getOrDefault(country, List.of());
            return new Page(page, list.size(), page <= list.size() ? list.get(page - 1) : List.of());
        }
        @Override public Optional<Basic> basic(long id) {
            requests.add("tv" + id);
            return id == 3 || id == 7 ? Optional.empty() : Optional.of(PopularCountryTest.basic(id, "XX"));
        }
    }

    private String run(Source source, List<String> countries, int target, int budget) throws Exception {
        return new PopularCountryImporter(source, store, () -> {}).run(countries, target, 30, budget, SILENT);
    }

    @Test void topSeriesAlreadyListedCountWithoutRequestsAndRejectedOnesDoNot() throws Exception {
        var source = new Source(Map.of("KR", List.of(List.of(2L, 3L, 4L, 5L), List.of(6L))));
        assertEquals("COMPLETE", run(source, List.of("KR"), 2, 100));
        // 2 is already listed and counts; 3 was rejected by the global list and does not; 4 is new.
        assertEquals(List.of("KR#1", "tv4"), source.requests);
        var state = store.countryState("KR");
        assertEquals(new PopularCatalogStore.CountryState("KR", 2, 30, 2, 2, 1, 1, 0, 1), state);
        assertEquals(2, state.counted());
        assertEquals(3, store.acceptedTotal());
        assertEquals(3, store.snapshot().series().size());
    }

    @Test void countryWhoseTopSeriesAreAllListedNeedsOnlyTheListing() throws Exception {
        var source = new Source(Map.of("KR", List.of(List.of(2L, 1L, 4L))));
        assertEquals("COMPLETE", run(source, List.of("KR"), 2, 100));
        assertEquals(List.of("KR#1"), source.requests);
        assertEquals(2, store.countryState("KR").listed());
        assertEquals(0, store.countryState("KR").accepted());
    }

    @Test void scopeRejectionsDoNotCountTowardTheTarget() throws Exception {
        var source = new Source(Map.of("JP", List.of(List.of(7L, 8L, 9L))));
        assertEquals("COMPLETE", run(source, List.of("JP"), 2, 100));
        assertEquals(List.of("JP#1", "tv7", "tv8", "tv9"), source.requests);
        assertEquals(1, store.countryState("JP").rejected());
        assertEquals(2, store.countryState("JP").accepted());
    }

    @Test void countryWithTooFewSeriesReportsTheActualNumber() throws Exception {
        var source = new Source(Map.of("TW", List.of(List.of(10L)), "CN", List.of()));
        assertEquals("SOURCE_EXHAUSTED", run(source, List.of("TW", "CN"), 5, 100));
        assertEquals(1, store.countryState("TW").accepted());
        assertEquals(0, store.countryState("CN").accepted());
        assertEquals(List.of("TW#1", "tv10", "CN#1"), source.requests);
    }

    @Test void seriesOfSeveralCountriesIsImportedOnce() throws Exception {
        var source = new Source(Map.of("KR", List.of(List.of(11L)), "JP", List.of(List.of(11L, 12L))));
        assertEquals("COMPLETE", run(source, List.of("KR", "JP"), 1, 100));
        // 11 is Korean and Japanese: imported once, and it is Japan's top series too.
        assertEquals(List.of("KR#1", "tv11", "JP#1"), source.requests);
        assertEquals(1, store.countryState("JP").listed());
        assertEquals(0, store.countryState("JP").accepted());
        assertEquals(3, store.snapshot().series().size());
    }

    @Test void pageLimitStopsAnEndlessList() throws Exception {
        var many = new ArrayList<List<Long>>();
        for (long page = 0; page < 40; page++) many.add(List.of(3L));
        var source = new Source(Map.of("KR", many));
        assertEquals("SOURCE_EXHAUSTED",
            new PopularCountryImporter(source, store, () -> {}).run(List.of("KR"), 5, 4, 100, SILENT));
        assertEquals(4, source.requests.stream().filter(r -> r.startsWith("KR#")).count());
    }

    @Test void budgetAndErrorsStopWithProgressKeptAndResumeWithoutRepeats() throws Exception {
        var source = new Source(Map.of("KR", List.of(List.of(4L, 5L, 6L))));
        assertEquals("REQUEST_BUDGET", run(source, List.of("KR"), 3, 2));
        assertEquals(List.of("KR#1", "tv4"), source.requests);
        var failing = new Source(Map.of()) {
            @Override public Optional<Basic> basic(long id) { throw new TmdbAccessException(TmdbAccessException.Reason.RATE_LIMITED); }
        };
        assertEquals(TmdbAccessException.Reason.RATE_LIMITED,
            assertThrows(TmdbAccessException.class, () -> run(failing, List.of("KR"), 3, 10)).reason());
        source.requests.clear();
        assertEquals("COMPLETE", run(source, List.of("KR"), 3, 10));
        assertEquals(List.of("tv5", "tv6"), source.requests);
        int before = store.state().requests();
        assertEquals("COMPLETE", run(source, List.of("KR"), 3, 10));
        assertEquals(before, store.state().requests());
    }

    @Test void recordedTargetCannotChangeAndGlobalTargetStaysEnforced() throws Exception {
        store.startCountry("KR", 3, 30);
        assertThrows(SQLException.class, () -> store.startCountry("KR", 4, 30));
        assertThrows(IllegalArgumentException.class, () -> store.startCountry("kr", 3, 30));
        assertThrows(IllegalArgumentException.class, () -> run(new Source(Map.of()), List.of("KR", "KR"), 3, 10));
        // Country series must not use up the global list's own target.
        run(new Source(Map.of("KR", List.of(List.of(4L, 5L, 6L)))), List.of("KR"), 3, 10);
        assertEquals(2, store.state().accepted());
    }

    @Test void countrySeriesGetTitlesAreSearchableAndCountedBySegment() throws Exception {
        run(new Source(Map.of("TW", List.of(List.of(13L)))), List.of("TW"), 1, 10);
        assertEquals(List.of("GLOBAL", "GLOBAL", "TW"), store.entries().stream().map(PopularCatalogStore.Entry::segment).toList());
        var titles = new PopularTranslationStore(store, NOW);
        assertEquals(List.of(1L, 2L, 13L), titles.pending());
        titles.save(13, List.of(new TmdbTranslation("zh", "TW", "[假資料] 台劇十三")), List.of());
        var provider = new PopularSearchProvider(store);
        assertEquals(Set.of(13L), Set.copyOf(provider.candidates("[假資料] 台劇十三").stream().map(Series::id).toList()));
        var segments = new AliasCoverage(store, AliasCatalog.empty()).segments();
        assertArrayEquals(new int[] {2, 0, 0}, segments.get("GLOBAL"));
        assertArrayEquals(new int[] {1, 1, 1}, segments.get("TW"));
    }

    @Test void catalogWithoutCountryListsBehavesAsBefore() throws Exception {
        assertEquals(2, store.acceptedTotal());
        assertEquals(List.of(1L, 2L), store.entries().stream().map(PopularCatalogStore.Entry::id).toList());
        assertEquals(1, new AliasCoverage(store, AliasCatalog.empty()).segments().size());
    }

    @Test void expiredCatalogRefusesCountryImport() throws Exception {
        // The catalog is already refused when opened, before any country request could be made.
        assertThrows(SQLException.class, () -> new PopularCatalogStore(temporary.resolve("catalog.sqlite"), 2, false,
            Clock.fixed(Instant.parse("2027-07-01T00:00:00Z"), ZoneOffset.UTC)));
    }
}
