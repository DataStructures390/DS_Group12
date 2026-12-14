package com.group12.tvsearch.ai;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.model.Series;
import com.group12.tvsearch.model.SeriesCandidate;
import com.group12.tvsearch.sources.TmdbClient;
import java.util.*;
import org.junit.jupiter.api.Test;

/**
 * Direct tests of the "title (year country)" qualifier used to pick one of several same-name series.
 * Every ID, title and country below is synthetic test data; no network or database is used.
 */
class SeriesChoicesTest {
    private static final String TITLE = "[假資料] Same Name";

    /** Stub TMDB: returns the given candidates for exactly TITLE and resolves only the listed in-scope IDs. */
    private static final class Stub implements TmdbClient {
        final List<SeriesCandidate> items; final boolean complete; final Set<Long> inScope;
        final List<String> searched = new ArrayList<>();
        Stub(List<SeriesCandidate> items, boolean complete, Set<Long> inScope) {
            this.items = items; this.complete = complete; this.inScope = inScope;
        }
        @Override public Optional<Series> resolveSeries(String q) { throw new AssertionError("legacy resolver must not be used"); }
        @Override public Candidates seriesCandidates(String q) {
            searched.add(q);
            return new Candidates(q.equals(TITLE) ? items : List.of(), complete);
        }
        @Override public Optional<Series> resolveSeriesById(long id) {
            if (!inScope.contains(id)) return Optional.empty();
            var c = items.stream().filter(i -> i.tvId() == id).findFirst().orElseThrow();
            return Optional.of(new Series(id, c.originalTitle(), c.originCountry(), "tmdb:tv:" + id));
        }
    }
    private static SeriesCandidate candidate(long id, String country, String date) {
        return new SeriesCandidate(id, TITLE, TITLE, country, date);
    }
    /** US 2018, KR 2018, US 2020 and a GB/US co-production from 2021. */
    private static Stub fourRemakes() {
        var items = List.of(candidate(9910001, "US", "2018-01-01"), candidate(9910002, "KR", "2018-05-01"),
                candidate(9910003, "US", "2020-03-01"), candidate(9910004, "GB,US", "2021-06-01"));
        return new Stub(items, true, Set.of(9910001L, 9910002L, 9910003L, 9910004L));
    }
    private static SeriesChoices.Selection resolve(String query, TmdbClient tmdb) {
        return SeriesChoices.resolve(query, tmdb, new ResultVerifier.Catalog());
    }

    @Test void unqualifiedNameWithSeveralWorksListsAllWithoutChoosing() {
        var r = resolve(TITLE, fourRemakes());
        assertTrue(r.ambiguous()); assertNull(r.chosen()); assertNull(r.verified());
        assertEquals(4, r.candidates().size()); assertEquals(TITLE, r.query());
    }

    @Test void yearAndCountryTogetherSelectExactlyOneWork() {
        var stub = fourRemakes();
        var r = resolve(TITLE + " (2018 KR)", stub);
        assertFalse(r.ambiguous()); assertEquals(9910002, r.chosen().tvId());
        assertEquals(9910002, r.verified().id()); assertEquals(TITLE, r.query());
        assertEquals(List.of(TITLE), stub.searched, "the qualifier is stripped before the TMDB lookup");
    }

    @Test void countryIsCaseInsensitiveAndSpaceBeforeParenthesisIsOptional() {
        assertEquals(9910002, resolve(TITLE + " (kr)", fourRemakes()).chosen().tvId());
        assertEquals(9910003, resolve(TITLE + "(2020 us)", fourRemakes()).chosen().tvId());
        assertEquals(9910003, resolve("  " + TITLE + " (2020)  ", fourRemakes()).chosen().tvId());
    }

    @Test void coProductionMatchesEitherCountry() {
        assertEquals(9910004, resolve(TITLE + " (GB)", fourRemakes()).chosen().tvId());
        assertEquals(9910004, resolve(TITLE + " (2021 US)", fourRemakes()).chosen().tvId());
    }

    @Test void qualifierMatchingSeveralOrNoWorksNeverGuesses() {
        for (String query : List.of(TITLE + " (US)", TITLE + " (2018)", TITLE + " (2019)", TITLE + " (2020 KR)")) {
            var r = resolve(query, fourRemakes());
            assertTrue(r.ambiguous(), query); assertNull(r.chosen(), query);
            assertEquals(4, r.candidates().size(), query);
        }
    }

    @Test void unsupportedQualifierIsTreatedAsPartOfTheTitle() {
        // Only 19xx/20xx years and two-letter country codes are qualifiers; anything else stays in the name.
        for (String query : List.of(TITLE + " (USA)", TITLE + " (2101)", TITLE + " (1899 US)", TITLE + " (US 2020)")) {
            var stub = fourRemakes();
            var r = resolve(query, stub);
            assertEquals(List.of(query), stub.searched, query);
            assertFalse(r.ambiguous(), query); assertTrue(r.candidates().isEmpty(), query); assertNull(r.chosen(), query);
        }
    }

    @Test void outOfScopeCandidatesAreDroppedBeforeAmbiguityIsDecided() {
        // TMDB resolves only the 2020 work (the others are, e.g., animation); it becomes the single choice.
        var items = List.of(candidate(9910001, "US", "2018-01-01"), candidate(9910003, "US", "2020-03-01"));
        var r = resolve(TITLE, new Stub(items, true, Set.of(9910003L)));
        assertFalse(r.ambiguous()); assertEquals(9910003, r.chosen().tvId());
        assertEquals(List.of(9910003L), r.candidates().stream().map(SeriesCandidate::tvId).toList());
        var none = resolve(TITLE, new Stub(items, true, Set.of()));
        assertFalse(none.ambiguous()); assertTrue(none.candidates().isEmpty()); assertNull(none.chosen());
    }

    @Test void incompleteCandidateListNeverSelectsEvenASingleMatch() {
        var items = List.of(candidate(9910003, "US", "2020-03-01"));
        var r = resolve(TITLE + " (2020 US)", new Stub(items, false, Set.of(9910003L)));
        assertTrue(r.ambiguous()); assertNull(r.chosen()); assertEquals(1, r.candidates().size());
    }

    @Test void candidateWithoutDateOrCountryCannotSatisfyThatQualifier() {
        var items = List.of(candidate(9910005, "", ""), candidate(9910006, "US", "2020-03-01"));
        var stub = new Stub(items, true, Set.of(9910005L, 9910006L));
        assertEquals(9910006, resolve(TITLE + " (US)", stub).chosen().tvId());
        assertEquals(9910006, resolve(TITLE + " (2020)", stub).chosen().tvId());
        assertTrue(resolve(TITLE, stub).ambiguous());
    }

    @Test void localCatalogAnswersWithoutAnyTmdbRequest() {
        var catalog = new ResultVerifier.Catalog();
        catalog.add(9910011, TITLE); catalog.addYear(9910011, 2018);
        catalog.add(9910012, TITLE); catalog.addYear(9910012, 2020);
        var stub = fourRemakes();
        var chosen = SeriesChoices.resolve(TITLE + " (2018)", stub, catalog);
        assertFalse(chosen.ambiguous()); assertEquals(9910011, chosen.verified().id());
        var noMatch = SeriesChoices.resolve(TITLE + " (2019)", stub, catalog);
        assertTrue(noMatch.ambiguous()); assertEquals(2, noMatch.candidates().size());
        assertTrue(stub.searched.isEmpty());
    }

    @Test void messageListsTheExactTextToTypeForEachChoice() {
        var r = resolve(TITLE, fourRemakes());
        assertEquals("找到多部同名影集或候選尚未完整，請補國家或年份後再搜尋："
                + TITLE + " (2018 US)；" + TITLE + " (2018 KR)；" + TITLE + " (2020 US)；" + TITLE + " (2021 GB)"
                + "。未自行選擇作品。", SeriesChoices.message(r));
        // Each listed text, typed back in, selects exactly that work.
        for (var c : r.candidates()) assertEquals(c.tvId(), resolve(c.selectionQuery(), fourRemakes()).chosen().tvId());
    }
}
