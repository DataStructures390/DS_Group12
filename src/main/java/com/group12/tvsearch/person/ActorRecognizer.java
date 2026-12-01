package com.group12.tvsearch.person;

import com.group12.tvsearch.query.QueryProcessor;
import com.group12.tvsearch.sources.PersonCreditsSource;
import com.group12.tvsearch.sources.PersonCreditsSource.PersonCandidate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Decides whether a query is exactly an actor's name. Nothing is guessed: a partial name is not a
 * match, and every actor with the same name is returned for the user to choose from. Source errors
 * (TmdbAccessException) reach the caller, so a failed lookup is never reported as "no such actor".
 */
public final class ActorRecognizer {
    public enum Status { NOT_AN_ACTOR, ONE_ACTOR, SEVERAL_ACTORS }

    /**
     * seriesFirst: the query is also a known series title, so the series keeps the main results
     * and the actors belong in a separate section.
     */
    public record Recognition(Status status, List<PersonCandidate> actors, boolean seriesFirst) {
        public Recognition { actors = List.copyOf(actors); }
    }

    static final int MAX_QUERY_LENGTH = 300;
    /** TMDB's known_for_department for actors; directors and writers with the same name are left out. */
    static final String ACTING = "Acting";
    private final PersonCreditsSource source;
    private final Predicate<String> knownSeriesTitle;
    private final QueryProcessor processor = new QueryProcessor();

    public ActorRecognizer(PersonCreditsSource source, Predicate<String> knownSeriesTitle) {
        this.source = Objects.requireNonNull(source);
        this.knownSeriesTitle = Objects.requireNonNull(knownSeriesTitle);
    }

    public Recognition recognize(String query) {
        String name = processor.normalize(query);
        if (name.isBlank() || query.length() > MAX_QUERY_LENGTH)
            return new Recognition(Status.NOT_AN_ACTOR, List.of(), false);
        Map<Long, PersonCandidate> exact = new LinkedHashMap<>();
        for (PersonCandidate candidate : source.searchPerson(query.strip())) {
            if (ACTING.equalsIgnoreCase(candidate.knownForDepartment()) && isNamed(candidate, name))
                exact.putIfAbsent(candidate.personId(), candidate);
        }
        if (exact.isEmpty()) return new Recognition(Status.NOT_AN_ACTOR, List.of(), false);
        return new Recognition(exact.size() == 1 ? Status.ONE_ACTOR : Status.SEVERAL_ACTORS,
            List.copyOf(exact.values()), knownSeriesTitle.test(query));
    }

    private boolean isNamed(PersonCandidate candidate, String name) {
        return processor.normalize(candidate.name()).equals(name)
            || candidate.alsoKnownAs().stream().anyMatch(other -> processor.normalize(other).equals(name));
    }
}
