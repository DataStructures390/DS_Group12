package com.group12.tvsearch.sources;

import java.util.List;
import java.util.Objects;

/**
 * Actor lookup for B's "search an actor, list the series they appeared in" feature.
 * Implementations: TmdbPersonCreditsSource (live, A's key only) and FixturePersonCreditsSource (offline).
 * Identification rules (same-name handling, live-action filtering, guest vs main roles) belong to B.
 */
public interface PersonCreditsSource {
    /**
     * A person candidate. alsoKnownAs comes from the person details endpoint; knownForDepartment
     * is TMDB's label such as "Acting"; popularity is TMDB's popularity number.
     */
    record PersonCandidate(long personId, String name, List<String> alsoKnownAs,
                           String knownForDepartment, double popularity) {
        public PersonCandidate {
            Objects.requireNonNull(name, "name");
            alsoKnownAs = List.copyOf(alsoKnownAs);
            knownForDepartment = knownForDepartment == null ? "" : knownForDepartment;
        }
    }

    /**
     * One acting (cast) credit on a TV series. firstAirDate is yyyy-MM-dd or empty when TMDB has none;
     * episodeCount is TMDB's episode_count (0 when missing). genreIds are TMDB TV genre IDs.
     */
    record TvCredit(long tvId, String name, String originalName, List<Integer> genreIds,
                    String firstAirDate, String character, int episodeCount) {
        public TvCredit {
            Objects.requireNonNull(name, "name");
            originalName = originalName == null ? "" : originalName;
            genreIds = List.copyOf(genreIds);
            firstAirDate = firstAirDate == null ? "" : firstAirDate;
            character = character == null ? "" : character;
        }
    }

    /** Candidates in TMDB's order; empty for a blank query or when nobody matches. */
    List<PersonCandidate> searchPerson(String name);

    /** Cast credits on TV series, one entry per series; empty when the person has none. */
    List<TvCredit> tvCredits(long personId);
}
