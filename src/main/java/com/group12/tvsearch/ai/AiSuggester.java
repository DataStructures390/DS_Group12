package com.group12.tvsearch.ai;

import com.group12.tvsearch.service.AiFallbackService;
import java.util.List;

/**
 * A's live-capable AI entry point. It keeps C's AiFallbackService contract unchanged and adds
 * an outcome with the reason when no suggestion was produced. At most one request per call.
 */
public interface AiSuggester extends AiFallbackService {
    AiSuggestionOutcome suggest(String normalizedQuery);

    /** false only for the default no-op, so searches stay quiet when AI is not configured at all. */
    default boolean enabled() {
        return true;
    }

    @Override
    default List<String> suggestQueries(String normalizedQuery) {
        return suggest(normalizedQuery).candidates();
    }
}
