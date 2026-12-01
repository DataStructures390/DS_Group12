package com.group12.tvsearch.alias;

import java.time.LocalDate;

/**
 * One manually checked series name with its evidence; never machine translated. gapFill: added
 * because TMDB lacked the name, so it improves coverage but cannot measure TMDB's accuracy.
 */
public record VerifiedAlias(long tmdbTvId, String language, String title, String source, LocalDate checkedAt,
                            boolean gapFill) {
    public VerifiedAlias(long tmdbTvId, String language, String title, String source, LocalDate checkedAt) {
        this(tmdbTvId, language, title, source, checkedAt, false);
    }
}
