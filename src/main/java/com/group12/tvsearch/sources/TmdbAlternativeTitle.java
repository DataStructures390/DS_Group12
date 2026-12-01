package com.group12.tvsearch.sources;

import java.util.Objects;

/**
 * One entry from GET /tv/{id}/alternative_titles.
 * region = iso_3166_1; type is TMDB's free-text label (often empty, or values such as
 * "common abbreviation", "romanization", "working title").
 */
public record TmdbAlternativeTitle(String region, String title, String type) {
    public TmdbAlternativeTitle {
        Objects.requireNonNull(region, "region");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(type, "type");
        if (title.isBlank()) throw new IllegalArgumentException("title must not be blank");
    }
}
