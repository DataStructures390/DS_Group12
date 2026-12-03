package com.group12.tvsearch.sources;

import java.time.Duration;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;

@Configuration
public class PageSourceConfiguration {
    @Bean
    PageSource pageSource(@Value("${search.page.provider:none}") String provider,
            @Value("${TAVILY_API_KEY:}") String key,
            @Value("${search.page.tavily.max-credits:60}") int maxCredits,
            @Value("${search.page.tavily.timeout-seconds:15}") int timeoutSeconds,
            @Value("${search.page.cache-seconds:300}") int cacheSeconds,
            @Value("${search.page.cache-capacity:256}") int capacity) {
        return switch (provider.trim().toLowerCase(Locale.ROOT)) {
            case "none" -> new NoOpPageSource();
            case "fixture" -> FixturePageSource.fromClasspath();
            case "tavily-live" -> TavilyPageSource.create(key, Duration.ofSeconds(timeoutSeconds), maxCredits, Duration.ofSeconds(cacheSeconds), capacity);
            default -> throw new IllegalArgumentException("search.page.provider 必須為 none、fixture 或 tavily-live。");
        };
    }
}
