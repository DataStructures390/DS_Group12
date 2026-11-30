package com.group12.tvsearch.sources;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.alias.AliasCatalog;
import com.group12.tvsearch.model.ResultCategory;
import com.group12.tvsearch.model.Series;
import com.group12.tvsearch.service.SearchResponse;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Small temporary catalogs and synthetic aliases; never the real TMDB cache or the network. */
class PopularAliasSearchTest {
    @TempDir Path temporary;
    private static final Clock NOW = Clock.fixed(Instant.parse("2026-12-01T04:00:00Z"), ZoneOffset.UTC);

    private PopularCatalogStore store(Map<Long, String> titles) throws Exception {
        var store = new PopularCatalogStore(temporary.resolve("catalog.sqlite"), titles.size(), true, NOW);
        store.addPage(new TmdbCatalogSource.Page(1, 1, titles.keySet().stream().sorted().toList()));
        for (var entry : titles.entrySet()) store.finish(entry.getKey(), Optional.of(new TmdbCatalogSource.Basic(
            new Series(entry.getKey(), entry.getValue(), "US", "tmdb:tv:" + entry.getKey()),
            entry.getValue(), "en", "2020-01-01")));
        return store;
    }

    private static String row(long id, String language, String alias) {
        return """
            {"tmdbTvId":%d,"language":"%s","alias":"%s","source":"https://alias.example/%d",
             "checkedAt":"2026-12-01","status":"VERIFIED"}""".formatted(id, language, alias, id);
    }

    private static AliasCatalog aliases(String... rows) throws Exception {
        return AliasCatalog.load(new ByteArrayInputStream(
            ("[" + String.join(",", rows) + "]").getBytes(StandardCharsets.UTF_8)), NOW);
    }

    private static Set<String> urls(SearchResponse response) {
        return response.results().stream().map(r -> r.result().url()).collect(Collectors.toSet());
    }

    private static TmdbClient liveById(Map<Long, String> titles) {
        return new TmdbClient() {
            public Optional<Series> resolveSeries(String q) { fail("Known alias must not be title-searched"); return Optional.empty(); }
            public Optional<Series> resolveSeriesById(long id) {
                return Optional.of(new Series(id, titles.get(id), "US", "tmdb:tv:" + id));
            }
        };
    }

    @Test void fiveLanguageAliasesFindTheSameSeriesInSearchAndResolver() throws Exception {
        var titles = Map.of(1L, "Synthetic One", 2L, "Synthetic Two");
        var provider = new PopularSearchProvider(store(titles), aliases(row(1, "zh-Hant", "假劇甲"),
            row(1, "zh-Hans", "假剧甲"), row(1, "ja", "フェイク・ドラマ"), row(1, "ko", "가짜 드라마")));
        var resolver = new VerifiedSeriesResolver(liveById(titles), Optional.of(provider));
        for (String name : List.of("假劇甲", "假剧甲", "フェイク・ドラマ", "가짜 드라마", " synthetic  ONE ")) {
            var response = provider.search(name, 10, null);
            assertEquals("TMDB_CATALOG_RESULTS", response.status(), name);
            assertEquals(Set.of("https://www.themoviedb.org/tv/1"), urls(response), name);
            assertEquals("TMDB_CATALOG", response.results().get(0).result().source());
            assertEquals(75, response.results().get(0).score(), 1e-9);
            assertEquals(1, resolver.resolve(name).orElseThrow().id(), name);
            assertFalse(resolver.isAmbiguous(name), name);
        }
        assertTrue(provider.description().contains("1 部另有已查核的多語別名"), provider.description());
    }

    @Test void aliasNeverMatchesOnlyPartOfALongerQuery() throws Exception {
        var provider = new PopularSearchProvider(store(Map.of(1L, "Synthetic One")), aliases(row(1, "zh-Hant", "假劇甲")));
        assertEquals("NO_RESULTS", provider.search("假劇甲乙丙", 10, null).status());
        assertEquals("NO_RESULTS", provider.search("假劇", 10, null).status());
    }

    @Test void aliasSharedByTwoSeriesListsBothAndIsNotResolvedToEither() throws Exception {
        var titles = Map.of(1L, "Synthetic One", 2L, "Synthetic Two", 3L, "Synthetic Three");
        var provider = new PopularSearchProvider(store(titles), aliases(row(1, "zh-Hant", "共用假名"), row(2, "zh-Hant", "共用假名")));
        var response = provider.search("共用假名", 10, null);
        assertEquals("AMBIGUOUS_SERIES", response.status());
        assertEquals(Set.of("https://www.themoviedb.org/tv/1", "https://www.themoviedb.org/tv/2"), urls(response));
        var resolver = new VerifiedSeriesResolver(liveById(titles), Optional.of(provider));
        assertTrue(resolver.resolve("共用假名").isEmpty());
        assertTrue(resolver.isAmbiguous("共用假名"));
    }

    @Test void aliasEqualToAnotherSeriesTitleIsAlsoAmbiguous() throws Exception {
        var provider = new PopularSearchProvider(store(Map.of(1L, "Synthetic One", 2L, "Synthetic Two")),
            aliases(row(1, "en", "Synthetic Two")));
        var response = provider.search("Synthetic Two", 10, null);
        assertEquals("AMBIGUOUS_SERIES", response.status());
        assertEquals(2, response.results().size());
    }

    @Test void aliasesForSeriesMissingLocallyAndOtherCategoriesGiveNoResults() throws Exception {
        var provider = new PopularSearchProvider(store(Map.of(1L, "Synthetic One")),
            aliases(row(1, "zh-Hant", "假劇甲"), row(99, "zh-Hant", "別台電腦才有")));
        assertEquals("NO_RESULTS", provider.search("別台電腦才有", 10, null).status());
        var review = provider.search("假劇甲", 10, ResultCategory.PROFESSIONAL_REVIEW);
        assertEquals("NO_RESULTS", review.status());
        assertEquals(provider.description(), review.message());
    }

    @Test void rejectedRecordsDoNotStopTheRestAndAliasesAreNotWrittenToTheCache() throws Exception {
        var store = store(Map.of(1L, "Synthetic One"));
        var provider = new PopularSearchProvider(store,
            aliases(row(1, "zh-Hant", "假劇甲"), row(1, "zh-Hant", "未查核").replace("VERIFIED", "PENDING")));
        assertEquals(1, provider.search("假劇甲", 10, null).results().size());
        assertEquals("NO_RESULTS", provider.search("未查核", 10, null).status());
        assertTrue(store.snapshot().aliases().stream().noneMatch(a -> a.alias().title().equals("假劇甲")));
    }

    @Test void expiredCacheRefusesAliasesToo() throws Exception {
        var now = new Instant[] {NOW.instant()};
        var clock = new Clock() {
            @Override public Instant instant() { return now[0]; }
            @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        };
        store(Map.of(1L, "Synthetic One"));
        var provider = new PopularSearchProvider(
            new PopularCatalogStore(temporary.resolve("catalog.sqlite"), 1, false, clock), aliases(row(1, "zh-Hant", "假劇甲")));
        assertEquals(1, provider.search("假劇甲", 10, null).results().size());
        now[0] = Instant.parse("2027-06-01T04:00:00Z");
        assertEquals("CATALOG_EXPIRED", provider.search("假劇甲", 10, null).status());
        assertTrue(provider.candidates("假劇甲").isEmpty());
    }

    @Test void bundledFileIsValidAndSpringStartupUsesIt() throws Exception {
        var bundled = AliasCatalog.fromClasspath();
        assertEquals(List.of(), bundled.rejected());
        var expected = new HashMap<String, Long>(Map.of("絕命毒師", 1396L, "브레이킹 배드", 1396L, "ブレイキング・バッド", 1396L));
        expected.forEach((name, id) -> assertEquals(Set.of(id), bundled.find(name), name));

        // The application itself uses the system clock, so import this one under it as well.
        var store = new PopularCatalogStore(temporary.resolve("spring.sqlite"), 1, true, Clock.systemUTC());
        store.addPage(new TmdbCatalogSource.Page(1, 1, List.of(1396L)));
        store.finish(1396, Optional.of(new TmdbCatalogSource.Basic(
            new Series(1396, "Breaking Bad", "US", "tmdb:tv:1396"), "Breaking Bad", "en", "2008-01-20")));
        new ApplicationContextRunner().withUserConfiguration(PopularSearchProvider.class)
            .withPropertyValues("search.collection=popular",
                "search.popular.database=" + temporary.resolve("spring.sqlite"))
            .run(context -> {
                assertNull(context.getStartupFailure());
                var provider = context.getBean(PopularSearchProvider.class);
                for (String name : expected.keySet())
                    assertEquals(Set.of("https://www.themoviedb.org/tv/1396"), urls(provider.search(name, 10, null)), name);
            });
    }
}
