package com.group12.tvsearch.alias;

import java.time.LocalDate;

/** One manually checked series name with its evidence; never machine translated. */
public record VerifiedAlias(long tmdbTvId, String language, String title, String source, LocalDate checkedAt) {}
