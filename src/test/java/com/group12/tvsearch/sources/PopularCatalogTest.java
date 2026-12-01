package com.group12.tvsearch.sources;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.controller.CollectionController;
import com.group12.tvsearch.controller.SeriesController;
import com.group12.tvsearch.service.*;
import com.group12.tvsearch.query.QueryProcessor;
import com.group12.tvsearch.ranking.*;
import java.nio.file.Path;
import java.time.*;
import java.util.*;
import java.io.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class PopularCatalogTest {
    @TempDir Path temporary;
    private static final Clock NOW = Clock.fixed(Instant.parse("2026-11-07T00:00:00Z"), ZoneOffset.UTC);
    private static PrintStream silent() { return new PrintStream(OutputStream.nullOutputStream()); }
    private static TmdbCatalogSource.Basic basic(long id) {
        return new TmdbCatalogSource.Basic(new Series(id, "Synthetic " + id, "DE", "tmdb:tv:" + id),
            "Display " + id, "de", "2020-01-01");
    }
    private PopularCatalogStore store(int target) throws Exception {
        return new PopularCatalogStore(temporary.resolve("catalog.sqlite"), target, true, NOW);
    }
    private static TmdbCatalogSource source() {
        return new TmdbCatalogSource() {
            public Page popular(int page) {
                return new Page(page, 40, java.util.stream.LongStream.rangeClosed((page - 1) * 20L + 1, page * 20L).boxed().toList());
            }
            public Optional<Basic> basic(long id) { return id % 10 == 0 ? Optional.empty() : Optional.of(PopularCatalogTest.basic(id)); }
        };
    }

    @Test void importsExactly500ThenSearchesOfflineWithoutInventingFiveLanguageCoverage() throws Exception {
        var store = store(500);
        int[] calls = {0};
        assertEquals("COMPLETE", new PopularCatalogImporter(source(), store, () -> calls[0]++).run(1000, silent()));
        assertEquals(500, store.state().accepted());
        assertEquals(555, store.state().examined());
        assertEquals(583, calls[0]);
        assertEquals(calls[0], store.state().requests());
        assertEquals(500, store.snapshot().series().size());
        assertEquals(500, store.snapshot().documents().size());
        assertEquals(1000, store.snapshot().aliases().size()); // original German title + en-US display title
        var provider = new PopularSearchProvider(store);
        var results = provider.search("Synthetic 501", 10, null);
        assertEquals("TMDB_CATALOG_RESULTS", results.status());
        assertEquals(1, results.results().size());
        assertEquals("https://www.themoviedb.org/tv/501", results.results().get(0).result().url());
        assertEquals("TMDB_CATALOG", results.results().get(0).result().source());
        assertEquals(0, results.results().get(0).result().freshness());
        assertTrue(provider.search("Synthetic 501", 10, ResultCategory.PROFESSIONAL_REVIEW).results().isEmpty());
        assertEquals("COMPLETE", new PopularCatalogImporter(source(), store, () -> fail("Completed import must not call network")).run(1, silent()));
        assertEquals(500, new PopularCatalogStore(temporary.resolve("catalog.sqlite"), 500, true, NOW).state().accepted());
    }

    @Test void rateLimitStopsWithoutRetryAndResumesTheSameCandidate() throws Exception {
        var store = store(2);
        var source = new TmdbCatalogSource() {
            public Page popular(int page) { return new Page(page, 1, List.of(1L, 1L, 2L)); }
            public Optional<Basic> basic(long id) { throw new TmdbAccessException(TmdbAccessException.Reason.RATE_LIMITED); }
        };
        assertEquals("REQUEST_BUDGET", new PopularCatalogImporter(source, store, () -> {}).run(1, silent()));
        assertEquals(TmdbAccessException.Reason.RATE_LIMITED, assertThrows(TmdbAccessException.class,
            () -> new PopularCatalogImporter(source, store, () -> {}).run(5, silent())).reason());
        assertEquals(2, store.state().requests());
        assertEquals(0, store.state().accepted());
        assertEquals(1, store.pending().orElseThrow());
        var reopened = new PopularCatalogStore(temporary.resolve("catalog.sqlite"), 2, true, NOW);
        assertEquals("COMPLETE", new PopularCatalogImporter(source(), reopened, () -> {}).run(2, silent()));
        assertEquals(2, reopened.state().accepted());
        assertEquals(2, reopened.snapshot().series().size());
    }

    @Test void rejectedAndExhaustedSourceReportActualPartialCount() throws Exception {
        var store = store(3);
        var source = new TmdbCatalogSource() {
            public Page popular(int page) { return new Page(page, 1, List.of(1L)); }
            public Optional<Basic> basic(long id) { return Optional.empty(); }
        };
        assertEquals("SOURCE_EXHAUSTED", new PopularCatalogImporter(source, store, () -> {}).run(10, silent()));
        assertEquals(0, store.state().accepted());
        assertEquals(1, store.state().examined());
        assertTrue(store.snapshot().documents().isEmpty());
        assertThrows(java.sql.SQLException.class, () -> new PopularSearchProvider(store));
    }

    @Test void invalidCandidateRollsBackAndDoesNotAdvanceProgress() throws Exception {
        var store = store(2);
        store.addPage(new TmdbCatalogSource.Page(1, 1, List.of(1L)));
        assertThrows(IllegalArgumentException.class, () -> store.finish(1, Optional.of(basic(999))));
        assertEquals(0, store.state().accepted());
        assertEquals(1, store.pending().orElseThrow());
        assertTrue(store.snapshot().series().isEmpty());
        store.finish(1, Optional.of(basic(1)));
        assertEquals(1, store.snapshot().documents().size());
    }

    @Test void refusesExistingCuratedDatabaseChangedTargetsAndExpiredCache() throws Exception {
        Path curated = temporary.resolve("curated.sqlite");
        new SqliteMetadataRepository(curated).seedCuratedCatalog(CuratedCatalog.load());
        assertThrows(java.sql.SQLException.class, () -> new PopularCatalogStore(curated, 500, true, NOW));
        assertEquals(3, new SqliteMetadataRepository(curated).loadIndexSnapshot().series().size());
        store(2);
        assertThrows(java.sql.SQLException.class, () -> store(3));
        Clock expiry = Clock.fixed(Instant.parse("2027-05-07T00:00:00Z"), ZoneOffset.UTC);
        assertThrows(java.sql.SQLException.class, () -> new PopularCatalogStore(temporary.resolve("catalog.sqlite"), 2, false, expiry));
        assertThrows(IOException.class, () -> new PopularCatalogStore(temporary.resolve("missing.sqlite"), 500, false, NOW));
    }

    @Test void popularModeUsesDatabaseSearchAndLiveMetadataIdWithoutTitleSearch() throws Exception {
        var store = store(2);
        store.addPage(new TmdbCatalogSource.Page(1, 1, List.of(1L, 2L)));
        store.finish(1, Optional.of(basic(1))); store.finish(2, Optional.of(basic(2)));
        var provider = new PopularSearchProvider(store);
        var service = new DefaultSearchService((q, limit) -> { fail("Offline search must not call web"); return List.of(); },
            new QueryProcessor(), new ResultMerger(), new RankingAlgorithm(), null, Optional.empty(), Optional.of(provider));
        assertEquals(1, service.search("Display 2", 10).results().size());
        assertEquals("popular", new CollectionController(Optional.empty(), Optional.of(provider), false).info().collection());
        var resolver = new VerifiedSeriesResolver(new TmdbClient() {
            public Optional<Series> resolveSeries(String q) { fail("Do not title-search a cached identity"); return Optional.empty(); }
            public Optional<Series> resolveSeriesById(long id) { return Optional.of(basic(id).series()); }
        }, Optional.of(provider));
        assertEquals(2, resolver.resolve("Display 2").orElseThrow().id());
    }

    @Test void liveMetadataAcceptsReorderedOriginCountriesButNotChangedOnes() throws Exception {
        // Synthetic co-production cached with origin_country "GB,US".
        var store = store(1);
        store.addPage(new TmdbCatalogSource.Page(1, 1, List.of(1L)));
        store.finish(1, Optional.of(new TmdbCatalogSource.Basic(
            new Series(1, "Synthetic Coproduction", "GB,US", "tmdb:tv:1"), "Synthetic Coproduction", "en", "2020-01-01")));
        var provider = new PopularSearchProvider(store);
        String[] live = {"US,GB"};
        var resolver = new VerifiedSeriesResolver(new TmdbClient() {
            public Optional<Series> resolveSeries(String q) { fail("Do not title-search a cached identity"); return Optional.empty(); }
            public Optional<Series> resolveSeriesById(long id) {
                return Optional.of(new Series(id, "Synthetic Coproduction", live[0], "tmdb:tv:" + id));
            }
        }, Optional.of(provider));

        // TMDB returning the same countries in another order is still the same identity.
        assertEquals(1, resolver.resolve("Synthetic Coproduction").orElseThrow().id());
        // A dropped, added or different country is not confirmed.
        for (String changed : List.of("US", "GB,US,CA", "GB,FR", "")) {
            live[0] = changed;
            assertTrue(resolver.resolve("Synthetic Coproduction").isEmpty(), changed);
        }
        assertFalse(VerifiedSeriesResolver.sameCountries("", "US"));
        assertTrue(VerifiedSeriesResolver.sameCountries("", ""));
    }

    @Test void ambiguousTitleListsEveryCandidateWithItsExplanation() throws Exception {
        // Two synthetic series that share one original title (e.g. a remake under the same name).
        var store = store(2);
        store.addPage(new TmdbCatalogSource.Page(1, 1, List.of(1L, 2L)));
        for (long id : List.of(1L, 2L)) store.finish(id, Optional.of(new TmdbCatalogSource.Basic(
            new Series(id, "Shared Synthetic Title", "DE", "tmdb:tv:" + id), "Display " + id, "de", "2020-01-01")));
        var provider = new PopularSearchProvider(store);

        var ambiguous = provider.search("Shared Synthetic Title", 10, null);
        assertEquals("AMBIGUOUS_SERIES", ambiguous.status());
        assertEquals(Set.of("https://www.themoviedb.org/tv/1", "https://www.themoviedb.org/tv/2"),
            ambiguous.results().stream().map(r -> r.result().url()).collect(java.util.stream.Collectors.toSet()));
        assertNotEquals(provider.description(), ambiguous.message());
        assertTrue(ambiguous.message().contains("多個"), ambiguous.message());
        assertTrue(ambiguous.message().contains("2 部"), ambiguous.message());
        assertEquals(1, provider.search("Shared Synthetic Title", 1, null).results().size());
        // Nothing to disambiguate in a category without documents.
        var otherCategory = provider.search("Shared Synthetic Title", 10, ResultCategory.PROFESSIONAL_REVIEW);
        assertEquals("NO_RESULTS", otherCategory.status());
        assertTrue(otherCategory.results().isEmpty());

        // A plain miss still carries the catalog description, and a hit is unchanged.
        var miss = provider.search("zzzz-no-such-series", 10, null);
        assertEquals("NO_RESULTS", miss.status());
        assertEquals(provider.description(), miss.message());
        var hit = provider.search("Display 2", 10, null);
        assertEquals("TMDB_CATALOG_RESULTS", hit.status());
        assertEquals(provider.description(), hit.message());
    }

    /** Test clock that can be moved forward while a provider built from the store keeps running. */
    private static final class MovableClock extends Clock {
        private Instant now;
        MovableClock(Instant start) { now = start; }
        void set(Instant instant) { now = instant; }
        @Override public Instant instant() { return now; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
    }

    @Test void cacheThatExpiresWhileRunningStopsSearchCollectionExamplesAndMetadata() throws Exception {
        var clock = new MovableClock(NOW.instant());
        var store = new PopularCatalogStore(temporary.resolve("catalog.sqlite"), 1, true, clock);
        store.addPage(new TmdbCatalogSource.Page(1, 1, List.of(1L)));
        store.finish(1, Optional.of(basic(1)));
        var provider = new PopularSearchProvider(store);
        var controller = new CollectionController(Optional.empty(), Optional.of(provider), false);
        var resolver = new VerifiedSeriesResolver(new TmdbClient() {
            public Optional<Series> resolveSeries(String q) { fail("Expired cache must not fall back to title search"); return Optional.empty(); }
            public Optional<Series> resolveSeriesById(long id) { return Optional.of(basic(id).series()); }
        }, Optional.of(provider));

        // One second before the six-month expiry the cache is still usable.
        clock.set(Instant.parse("2027-05-06T23:59:59Z"));
        assertTrue(provider.fresh());
        assertEquals("TMDB_CATALOG_RESULTS", provider.search("Synthetic 1", 10, null).status());
        assertEquals(List.of("Synthetic 1"), controller.info().examples());
        assertEquals(1, resolver.resolve("Synthetic 1").orElseThrow().id());

        // At the expiry instant (inclusive) every path refuses stale data instead of serving it.
        clock.set(Instant.parse("2027-05-07T00:00:00Z"));
        assertFalse(provider.fresh());
        var expired = provider.search("Synthetic 1", 10, null);
        assertEquals("CATALOG_EXPIRED", expired.status());
        assertTrue(expired.results().isEmpty());
        assertTrue(provider.candidates("Synthetic 1").isEmpty());
        var info = controller.info();
        assertEquals("popular", info.collection());
        assertTrue(info.examples().isEmpty());
        assertTrue(info.message().contains("過期"));
        assertTrue(resolver.resolve("Synthetic 1").isEmpty());
        var service = new DefaultSearchService((q, limit) -> { fail("Expired cache must not fall back to web"); return List.of(); },
            new QueryProcessor(), new ResultMerger(), new RankingAlgorithm(), null, Optional.empty(), Optional.of(provider));
        assertEquals("CATALOG_EXPIRED", service.search("Synthetic 1", 10).status());
    }

    @Test void springPopularModeBuildsFromAnExistingCache() throws Exception {
        var store = store(1);
        store.addPage(new TmdbCatalogSource.Page(1, 1, List.of(1L)));
        store.finish(1, Optional.of(basic(1)));
        new ApplicationContextRunner().withUserConfiguration(PopularSearchProvider.class)
            .withPropertyValues("search.collection=popular",
                "search.popular.database=" + temporary.resolve("catalog.sqlite"))
            .run(context -> {
                assertNull(context.getStartupFailure());
                assertEquals(1, context.getBean(PopularSearchProvider.class).count());
            });
    }
}
