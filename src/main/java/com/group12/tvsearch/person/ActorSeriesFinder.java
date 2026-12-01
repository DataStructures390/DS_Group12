package com.group12.tvsearch.person;

import com.group12.tvsearch.sources.PersonCreditsSource;
import com.group12.tvsearch.sources.PersonCreditsSource.TvCredit;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Live-action series of one chosen actor. Main roles come before guest roles, and each group runs
 * from the newest first air date to the oldest, with undated series last.
 */
public final class ActorSeriesFinder {
    /** UNKNOWN: TMDB gave no episode count; listed with the guest roles but not called one. */
    public enum Role { MAIN, GUEST, UNKNOWN }

    public record ActorSeries(long tmdbTvId, String name, String originalName, String firstAirDate,
                              String character, int episodeCount, Role role) {}

    public static final int MAX_SERIES = 10;
    /** Two episodes or fewer count as a guest role (rule agreed with A, 2026-12-01). */
    public static final int MAX_GUEST_EPISODES = 2;
    /**
     * TMDB TV genre IDs outside the project's live-action drama scope: Animation, Documentary,
     * News, Reality, Talk. TMDB has no variety genre; such shows are tagged Reality or Talk.
     */
    static final Set<Integer> EXCLUDED_GENRES = Set.of(16, 99, 10763, 10764, 10767);

    private static final Comparator<ActorSeries> ORDER = Comparator
        .comparing((ActorSeries series) -> series.role() != Role.MAIN)
        .thenComparing(ActorSeries::firstAirDate, Comparator.reverseOrder())
        .thenComparingLong(ActorSeries::tmdbTvId);

    private final PersonCreditsSource source;

    public ActorSeriesFinder(PersonCreditsSource source) {
        this.source = Objects.requireNonNull(source);
    }

    /** Empty when the actor has no live-action series, for example a film-only actor. */
    public List<ActorSeries> seriesOf(long personId) {
        return source.tvCredits(personId).stream()
            .filter(ActorSeriesFinder::liveAction)
            .map(ActorSeriesFinder::toSeries)
            .sorted(ORDER).limit(MAX_SERIES).toList();
    }

    /** Without any genre the scope cannot be confirmed, the same rule the catalog import follows. */
    private static boolean liveAction(TvCredit credit) {
        return !credit.genreIds().isEmpty() && credit.genreIds().stream().noneMatch(EXCLUDED_GENRES::contains);
    }

    private static ActorSeries toSeries(TvCredit credit) {
        Role role = credit.episodeCount() <= 0 ? Role.UNKNOWN
            : credit.episodeCount() <= MAX_GUEST_EPISODES ? Role.GUEST : Role.MAIN;
        return new ActorSeries(credit.tvId(), credit.name(), credit.originalName(), credit.firstAirDate(),
            credit.character(), credit.episodeCount(), role);
    }
}
