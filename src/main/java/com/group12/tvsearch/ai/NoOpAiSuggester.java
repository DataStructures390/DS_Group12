package com.group12.tvsearch.ai;

/** Default when ai.provider=none: never contacts any AI service. */
public final class NoOpAiSuggester implements AiSuggester {
    @Override
    public AiSuggestionOutcome suggest(String normalizedQuery) {
        return AiSuggestionOutcome.skipped("AI 補救未啟用。");
    }

    @Override
    public boolean enabled() {
        return false;
    }
}
