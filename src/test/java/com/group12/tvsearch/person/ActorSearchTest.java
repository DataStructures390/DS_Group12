package com.group12.tvsearch.person;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.person.ActorRecognizer.Status;
import com.group12.tvsearch.person.ActorSeriesFinder.ActorSeries;
import com.group12.tvsearch.person.ActorSeriesFinder.Role;
import com.group12.tvsearch.sources.FixturePersonCreditsSource;
import com.group12.tvsearch.sources.PersonCreditsSource;
import com.group12.tvsearch.sources.TmdbAccessException;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Offline fake actors only; every name starts with [假資料]. */
class ActorSearchTest {
    private static final PersonCreditsSource FIXTURE = new FixturePersonCreditsSource();

    private static ActorRecognizer recognizer(PersonCreditsSource source) {
        return new ActorRecognizer(source, title -> false);
    }

    private static List<Long> ids(ActorRecognizer.Recognition recognition) {
        return recognition.actors().stream().map(PersonCreditsSource.PersonCandidate::personId).toList();
    }

    private static PersonCreditsSource source(List<PersonCreditsSource.PersonCandidate> people,
                                              List<PersonCreditsSource.TvCredit> credits) {
        return new PersonCreditsSource() {
            @Override public List<PersonCandidate> searchPerson(String name) { return people; }
            @Override public List<TvCredit> tvCredits(long personId) { return credits; }
        };
    }

    private static PersonCreditsSource.PersonCandidate person(long id, String name, String department) {
        return new PersonCreditsSource.PersonCandidate(id, name, List.of(), department, 1);
    }

    private static PersonCreditsSource.TvCredit credit(long id, List<Integer> genres, String date, int episodes) {
        return new PersonCreditsSource.TvCredit(id, "[假資料] " + id, "", genres, date, "", episodes);
    }

    @Test void nameOrRecordedAliasFindsOneActor() {
        for (String query : List.of("[假資料] 林雨晴", " [假資料]  LIN yu-ching ", "［假資料］ 林雨晴")) {
            var found = recognizer(FIXTURE).recognize(query);
            assertEquals(Status.ONE_ACTOR, found.status(), query);
            assertEquals(List.of(FixturePersonCreditsSource.LEAD_ACTOR), ids(found), query);
            assertFalse(found.seriesFirst());
        }
    }

    @Test void fullWidthAndCaseDifferencesAreNormalizedLikeSearch() {
        var people = List.of(person(1, "[假資料] Fake Actor", "Acting"));
        assertEquals(Status.ONE_ACTOR, recognizer(source(people, List.of())).recognize("［假資料］ ＦＡＫＥ  actor").status());
    }

    @Test void everyActorWithTheSameNameIsListed() {
        var found = recognizer(FIXTURE).recognize(FixturePersonCreditsSource.SAME_NAME);
        assertEquals(Status.SEVERAL_ACTORS, found.status());
        assertEquals(List.of(FixturePersonCreditsSource.SAME_NAME_A, FixturePersonCreditsSource.SAME_NAME_B), ids(found));
    }

    @Test void unknownBlankAndOverLongQueriesAreNotActors() {
        assertEquals(Status.NOT_AN_ACTOR, recognizer(FIXTURE).recognize("[假資料] 查無此人").status());
        var mustNotAsk = new PersonCreditsSource() {
            @Override public List<PersonCandidate> searchPerson(String name) { return fail("No lookup expected"); }
            @Override public List<TvCredit> tvCredits(long personId) { return fail("No lookup expected"); }
        };
        for (String query : new String[] {null, "", "  ", "長".repeat(ActorRecognizer.MAX_QUERY_LENGTH + 1)})
            assertEquals(Status.NOT_AN_ACTOR, recognizer(mustNotAsk).recognize(query).status());
    }

    @Test void looseSearchHitsDirectorsAndRepeatedPeopleAreNotExtraActors() {
        var people = List.of(person(1, "[假資料] 陳一", "Acting"), person(1, "[假資料] 陳一", "Acting"),
            person(2, "[假資料] 陳一二", "Acting"), person(3, "[假資料] 陳一", "Directing"),
            person(4, "[假資料] 陳一", ""));
        var found = recognizer(source(people, List.of())).recognize("[假資料] 陳一");
        assertEquals(Status.ONE_ACTOR, found.status());
        assertEquals(List.of(1L), ids(found));
        assertEquals(Status.NOT_AN_ACTOR, recognizer(source(people, List.of())).recognize("[假資料] 陳").status());
    }

    @Test void seriesTitleThatIsAlsoAnActorNamePutsTheSeriesFirst() {
        var recognizer = new ActorRecognizer(FIXTURE, title -> title.equals("[假資料] 林雨晴"));
        var both = recognizer.recognize("[假資料] 林雨晴");
        assertEquals(Status.ONE_ACTOR, both.status());
        assertTrue(both.seriesFirst());
        assertFalse(recognizer.recognize(FixturePersonCreditsSource.SAME_NAME).seriesFirst());
        assertFalse(new ActorRecognizer(FIXTURE, title -> true).recognize("[假資料] 查無此人").seriesFirst());
    }

    @Test void listsLiveActionSeriesWithMainRolesFirstAndNewestFirst() {
        var series = new ActorSeriesFinder(FIXTURE).seriesOf(FixturePersonCreditsSource.LEAD_ACTOR);
        assertEquals(List.of(900101L, 900104L, 900103L, 900102L), series.stream().map(ActorSeries::tmdbTvId).toList());
        assertEquals(List.of(Role.MAIN, Role.MAIN, Role.GUEST, Role.GUEST), series.stream().map(ActorSeries::role).toList());
        assertEquals("[假資料] 女主角", series.get(0).character());
    }

    @Test void filmOnlyAndUnknownActorsHaveNoSeries() {
        assertEquals(Status.ONE_ACTOR, recognizer(FIXTURE).recognize("[假資料] Movie Only Actor").status());
        assertEquals(List.of(), new ActorSeriesFinder(FIXTURE).seriesOf(FixturePersonCreditsSource.FILM_ONLY));
        assertEquals(List.of(), new ActorSeriesFinder(FIXTURE).seriesOf(1));
    }

    @Test void excludedAndUnconfirmedGenresAreLeftOut() {
        var credits = List.of(credit(1, List.of(18), "2020-01-01", 5), credit(2, List.of(18, 16), "2020-01-01", 5),
            credit(3, List.of(99), "2020-01-01", 5), credit(4, List.of(10763), "2020-01-01", 5),
            credit(5, List.of(10764), "2020-01-01", 5), credit(6, List.of(10767, 35), "2020-01-01", 5),
            credit(7, List.of(), "2020-01-01", 5));
        assertEquals(List.of(1L), new ActorSeriesFinder(source(List.of(), credits)).seriesOf(9).stream()
            .map(ActorSeries::tmdbTvId).toList());
    }

    @Test void missingEpisodeCountIsUnknownAndSortedWithGuestRoles() {
        var credits = List.of(credit(1, List.of(18), "2024-01-01", 0), credit(2, List.of(18), "2023-01-01", 2),
            credit(3, List.of(18), "2025-01-01", 1), credit(4, List.of(18), "", 30), credit(5, List.of(18), "2000-01-01", 3));
        var series = new ActorSeriesFinder(source(List.of(), credits)).seriesOf(9);
        assertEquals(List.of(5L, 4L, 3L, 1L, 2L), series.stream().map(ActorSeries::tmdbTvId).toList());
        assertEquals(Role.UNKNOWN, series.get(3).role());
    }

    @Test void atMostTenSeriesAndGuestRolesNeverPushOutMainOnes() {
        var credits = IntStream.rangeClosed(1, 24).mapToObj(i ->
            credit(i, List.of(18), "20%02d-01-01".formatted(i), i <= 8 ? 10 : 1)).toList();
        var series = new ActorSeriesFinder(source(List.of(), credits)).seriesOf(9);
        assertEquals(ActorSeriesFinder.MAX_SERIES, series.size());
        assertEquals(8, series.stream().filter(s -> s.role() == Role.MAIN).count());
        assertEquals(List.of(24L, 23L), series.subList(8, 10).stream().map(ActorSeries::tmdbTvId).toList());
    }

    @Test void sourceFailureIsNotReportedAsNoSuchActor() {
        var broken = new PersonCreditsSource() {
            @Override public List<PersonCandidate> searchPerson(String name) {
                throw new TmdbAccessException(TmdbAccessException.Reason.RATE_LIMITED);
            }
            @Override public List<TvCredit> tvCredits(long personId) {
                throw new TmdbAccessException(TmdbAccessException.Reason.TIMEOUT);
            }
        };
        assertThrows(TmdbAccessException.class, () -> recognizer(broken).recognize("[假資料] 林雨晴"));
        assertThrows(TmdbAccessException.class, () -> new ActorSeriesFinder(broken).seriesOf(1));
    }
}
