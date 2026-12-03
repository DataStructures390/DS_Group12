package com.group12.tvsearch.sources;

import com.group12.tvsearch.model.Series;
import java.util.List;
import java.util.Optional;

/** Optional exact identity resolver. Empty means unconfirmed; transport errors are typed. */
public interface TmdbClient {
    Optional<Series> resolveSeries(String title);
    /** One bounded exact-title search; never silently select the first of several remakes. */
    default Candidates seriesCandidates(String title) { return new Candidates(List.of(),true); }
    record Candidates(List<com.group12.tvsearch.model.SeriesCandidate> items,boolean complete) {
        public Candidates { items=List.copyOf(items); }
    }
    /** Only for a separately verified TV identity, never a guessed numeric ID. */
    default Optional<Series> resolveSeriesById(long id) { return Optional.empty(); }

    /** Translated titles of a TV series (GET /tv/{id}/translations); blank titles are omitted. */
    default List<TmdbTranslation> tvTranslations(long tvId) { return List.of(); }

    /** Alternative titles of a TV series (GET /tv/{id}/alternative_titles); blank titles are omitted. */
    default List<TmdbAlternativeTitle> tvAlternativeTitles(long tvId) { return List.of(); }
}
