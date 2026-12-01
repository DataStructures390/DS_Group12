package com.group12.tvsearch.fallback;

import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.query.KeywordExpander;
import com.group12.tvsearch.service.AiFallbackService;
import com.group12.tvsearch.sources.WebSearchClient;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Function;
import static com.group12.tvsearch.fallback.FallbackTypes.*;

/** Callbacks must be thread-safe, honor interruption, and never hide 429/errors as empty success. */
public record FallbackPorts(WebSearchClient search, KeywordExpander aliases,
        Function<String, Recognition> recognition, Function<String, ActorMatches> actors,
        BiPredicate<VerificationQuery, SearchResult> verifyResult,
        BiFunction<String, String, Participation> participation, AiFallbackService ai) {
    public FallbackPorts {
        Objects.requireNonNull(search); Objects.requireNonNull(aliases); Objects.requireNonNull(recognition);
        Objects.requireNonNull(actors); Objects.requireNonNull(verifyResult);
        Objects.requireNonNull(participation); Objects.requireNonNull(ai);
    }
}
