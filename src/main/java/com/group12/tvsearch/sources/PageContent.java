package com.group12.tvsearch.sources;

import java.util.Objects;

/** Extracted text shared by website trees and keyword analysis; title may be unavailable (empty). */
public record PageContent(String url, String title, String text) {
    public PageContent { Objects.requireNonNull(url); Objects.requireNonNull(title); Objects.requireNonNull(text); }
}
