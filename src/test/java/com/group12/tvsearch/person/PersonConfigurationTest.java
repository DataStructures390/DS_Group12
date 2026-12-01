package com.group12.tvsearch.person;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.model.Series;
import com.group12.tvsearch.person.ActorRecognizer.Status;
import com.group12.tvsearch.sources.FixturePersonCreditsSource;
import com.group12.tvsearch.sources.PersonCreditsSource;
import com.group12.tvsearch.sources.PopularCatalogStore;
import com.group12.tvsearch.sources.PopularSearchProvider;
import com.group12.tvsearch.sources.TmdbCatalogSource;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Offline fake actors and a small temporary catalog. */
class PersonConfigurationTest {
    @TempDir Path temporary;
    private final ApplicationContextRunner runner =
        new ApplicationContextRunner().withUserConfiguration(PersonConfiguration.class);

    /** Everyone asked for exists, so only the known-title rule decides seriesFirst. */
    private static PersonCreditsSource anyone() {
        return new PersonCreditsSource() {
            @Override public List<PersonCandidate> searchPerson(String name) {
                return List.of(new PersonCandidate(1, name, List.of(), "Acting", 1));
            }
            @Override public List<TvCredit> tvCredits(long personId) { return List.of(); }
        };
    }

    @Test void startsWithoutASourceAndKnowsNoActors() {
        runner.run(context -> {
            assertNull(context.getStartupFailure());
            assertEquals(Status.NOT_AN_ACTOR, context.getBean(ActorRecognizer.class).recognize("[假資料] 林雨晴").status());
            assertEquals(List.of(), context.getBean(ActorSeriesFinder.class).seriesOf(FixturePersonCreditsSource.LEAD_ACTOR));
        });
    }

    @Test void usesTheProvidedSource() {
        runner.withBean(PersonCreditsSource.class, FixturePersonCreditsSource::new).run(context -> {
            assertEquals(Status.ONE_ACTOR, context.getBean(ActorRecognizer.class).recognize("[假資料] 林雨晴").status());
            assertEquals(4, context.getBean(ActorSeriesFinder.class)
                .seriesOf(FixturePersonCreditsSource.LEAD_ACTOR).size());
        });
    }

    @Test void checkedAliasIsAKnownTitleEvenWithoutThePopularCatalog() {
        runner.withBean(PersonCreditsSource.class, PersonConfigurationTest::anyone).run(context -> {
            var recognizer = context.getBean(ActorRecognizer.class);
            assertTrue(recognizer.recognize("絕命毒師").seriesFirst());
            assertFalse(recognizer.recognize("[假資料] 只是人名").seriesFirst());
        });
    }

    @Test void popularCatalogTitleIsAKnownTitle() throws Exception {
        var store = new PopularCatalogStore(temporary.resolve("catalog.sqlite"), 1, true, Clock.systemUTC());
        store.addPage(new TmdbCatalogSource.Page(1, 1, List.of(1L)));
        store.finish(1, Optional.of(new TmdbCatalogSource.Basic(
            new Series(1, "[假資料] 人名劇", "US", "tmdb:tv:1"), "[假資料] 人名劇", "en", "2020-01-01")));
        var provider = new PopularSearchProvider(store);
        runner.withPropertyValues("search.collection=popular") // the provider's own activation condition
            .withBean(PersonCreditsSource.class, PersonConfigurationTest::anyone)
            .withBean(PopularSearchProvider.class, () -> provider).run(context -> {
                assertNull(context.getStartupFailure());
                assertTrue(context.getBean(ActorRecognizer.class).recognize("[假資料] 人名劇").seriesFirst());
                assertFalse(context.getBean(ActorRecognizer.class).recognize("[假資料] 只是人名").seriesFirst());
            });
    }
}
