package com.group12.tvsearch.sources;

import java.util.Objects;

/**
 * One translated series title from GET /tv/{id}/translations.
 * language = iso_639_1 (for example "zh"), region = iso_3166_1 (for example "TW"), title = data.name.
 */
public record TmdbTranslation(String language, String region, String title) {
    public TmdbTranslation {
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(region, "region");
        Objects.requireNonNull(title, "title");
        if (title.isBlank()) throw new IllegalArgumentException("title must not be blank");
    }

    /** BCP 47 style tag such as zh-TW; language only when the region is missing. */
    public String tag() {
        return region.isEmpty() ? language : language + "-" + region;
    }
}
