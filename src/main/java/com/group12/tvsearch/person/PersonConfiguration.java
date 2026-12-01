package com.group12.tvsearch.person;

import com.group12.tvsearch.alias.AliasCatalog;
import com.group12.tvsearch.sources.PersonCreditsSource;
import com.group12.tvsearch.sources.PopularSearchProvider;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Offers the actor search for injection (Issues #34 and #37). The PersonCreditsSource bean belongs
 * to A; without one the application still starts and simply knows no actors.
 */
@Configuration
public class PersonConfiguration {
    private static final PersonCreditsSource NO_SOURCE = new PersonCreditsSource() {
        @Override public List<PersonCandidate> searchPerson(String name) { return List.of(); }
        @Override public List<TvCredit> tvCredits(long personId) { return List.of(); }
    };

    /** A known series title is decided from local data only: the popular catalog and the checked aliases. */
    @Bean
    ActorRecognizer actorRecognizer(ObjectProvider<PersonCreditsSource> source,
                                    Optional<PopularSearchProvider> popular) throws IOException {
        AliasCatalog aliases = AliasCatalog.fromClasspath();
        return new ActorRecognizer(source.getIfAvailable(() -> NO_SOURCE), title ->
            !aliases.find(title).isEmpty() || popular.filter(p -> !p.candidates(title).isEmpty()).isPresent());
    }

    @Bean
    ActorSeriesFinder actorSeriesFinder(ObjectProvider<PersonCreditsSource> source) {
        return new ActorSeriesFinder(source.getIfAvailable(() -> NO_SOURCE));
    }
}
