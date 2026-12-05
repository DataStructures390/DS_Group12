package com.group12.tvsearch.sources;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TmdbConfiguration {
    @Bean
    @ConditionalOnProperty(name = "metadata.tmdb.enabled", havingValue = "true")
    public TmdbClient httpTmdbClient(@Value("${TMDB_READ_ACCESS_TOKEN:}") String token,
                                   @Value("${TMDB_API_KEY:}") String apiKey) {
        return token.isBlank() && apiKey.isBlank() ? new NoOpTmdbClient() : new HttpTmdbClient(token, apiKey);
    }

    @Bean
    @ConditionalOnProperty(name = "metadata.tmdb.enabled", havingValue = "false", matchIfMissing = true)
    public TmdbClient noOpTmdbClient() { return new NoOpTmdbClient(); }

    @Bean
    public PersonCreditsSource personCreditsSource(TmdbClient client,
            @Value("${metadata.person.provider:auto}") String provider) {
        String selected=provider.trim().toLowerCase(java.util.Locale.ROOT);
        if(selected.equals("fixture")) return new FixturePersonCreditsSource();
        if(!java.util.Set.of("auto","none").contains(selected))
            throw new IllegalArgumentException("metadata.person.provider 請使用 auto、none 或 fixture。");
        if (selected.equals("auto") && client instanceof HttpTmdbClient http) return new TmdbPersonCreditsSource(http, "zh-TW");
        return new PersonCreditsSource() {
            public java.util.List<PersonCandidate> searchPerson(String q) { return java.util.List.of(); }
            public java.util.List<TvCredit> tvCredits(long id) { return java.util.List.of(); }
        };
    }
}
