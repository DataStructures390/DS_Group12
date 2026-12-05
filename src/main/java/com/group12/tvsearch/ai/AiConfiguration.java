package com.group12.tvsearch.ai;

import com.group12.tvsearch.sources.TmdbAccessException;
import com.group12.tvsearch.sources.VerifiedSeriesResolver;
import java.time.Duration;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * ai.provider: none (default), fixture or gemini, with GEMINI_API_KEY from the environment.
 * A missing key does not stop startup; searches then report that the AI fallback is off.
 */
@Configuration
public class AiConfiguration {
    @Bean
    AiSuggester aiSuggester(@Value("${ai.provider:none}") String provider,
                            @Value("${GEMINI_API_KEY:}") String apiKey,
                            @Value("${ai.gemini.model:gemini-3.5-flash-lite}") String model,
                            @Value("${ai.gemini.thinking-level:minimal}") String thinkingLevel,
                            @Value("${ai.max-calls:10}") int maxCalls,
                            @Value("${ai.timeout-seconds:10}") int timeoutSeconds) {
        return switch (provider.trim().toLowerCase(Locale.ROOT)) {
            case "none" -> new NoOpAiSuggester();
            case "fixture" -> new FixtureAiSuggester();
            case "gemini" -> GeminiAiSuggester.create(apiKey, model, thinkingLevel,
                Duration.ofSeconds(timeoutSeconds), new CallBudget(maxCalls));
            default -> throw new IllegalStateException("ai.provider 請使用 none、fixture 或 gemini");
        };
    }

    /**
     * Uses B's VerifiedSeriesResolver read-only. With TMDB disabled there is no identification,
     * so the fallback is skipped instead of treating every query as unrecognized.
     */
    @Bean
    SeriesRecognizer seriesRecognizer(VerifiedSeriesResolver resolver,
                                      @Value("${metadata.tmdb.enabled:false}") boolean tmdbEnabled) {
        return query -> {
            if (resolver.isAmbiguous(query)) return SeriesRecognizer.Recognition.AMBIGUOUS;
            if (!tmdbEnabled) return SeriesRecognizer.Recognition.UNAVAILABLE;
            try {
                return resolver.resolve(query).isPresent()
                    ? SeriesRecognizer.Recognition.RECOGNIZED : SeriesRecognizer.Recognition.UNRECOGNIZED;
            } catch (TmdbAccessException e) {
                return SeriesRecognizer.Recognition.UNAVAILABLE;
            }
        };
    }
}
