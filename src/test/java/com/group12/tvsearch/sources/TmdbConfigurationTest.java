package com.group12.tvsearch.sources;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class TmdbConfigurationTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner().withUserConfiguration(TmdbConfiguration.class);
    @Test void defaultsToNoOpAndMakesNoExternalRequest() {
        context.run(c -> {
            assertNull(c.getStartupFailure());
            assertInstanceOf(NoOpTmdbClient.class, c.getBean(TmdbClient.class));
            assertTrue(c.getBean(TmdbClient.class).resolveSeries("Harbor").isEmpty());
        });
    }
    @Test void explicitEnableWithMissingTokenUsesOfflineSourceAndStarts() {
        context.withPropertyValues("metadata.tmdb.enabled=true", "TMDB_READ_ACCESS_TOKEN=", "TMDB_API_KEY=")
            .run(c -> {
                assertNull(c.getStartupFailure());
                assertInstanceOf(NoOpTmdbClient.class,c.getBean(TmdbClient.class));
                assertTrue(c.getBean(PersonCreditsSource.class).searchPerson("[假資料] actor").isEmpty());
            });
    }
    @Test void apiKeyCanEnableTheClientWithoutAReadToken() {
        context.withPropertyValues("metadata.tmdb.enabled=true", "TMDB_READ_ACCESS_TOKEN=", "TMDB_API_KEY=synthetickey")
            .run(c -> {
                assertNull(c.getStartupFailure());
                assertInstanceOf(HttpTmdbClient.class, c.getBean(TmdbClient.class));
            });
    }

    @Test void fixtureIsExplicitAndDoesNotNeedTmdbEnabled() {
        context.withPropertyValues("metadata.person.provider=fixture").run(c -> {
            assertInstanceOf(FixturePersonCreditsSource.class,c.getBean(PersonCreditsSource.class));
            assertInstanceOf(NoOpTmdbClient.class,c.getBean(TmdbClient.class));
            assertEquals(800001,c.getBean(PersonCreditsSource.class).searchPerson("[假資料] 林雨晴").get(0).personId());
        });
    }
    @Test void autoKeepsTheExistingLivePersonSourceAndNoneCanDisableIt() {
        context.withPropertyValues("metadata.tmdb.enabled=true","TMDB_READ_ACCESS_TOKEN=synthetic-token","TMDB_API_KEY=")
            .run(c -> assertInstanceOf(TmdbPersonCreditsSource.class,c.getBean(PersonCreditsSource.class)));
        context.withPropertyValues("metadata.tmdb.enabled=true","TMDB_READ_ACCESS_TOKEN=synthetic-token","metadata.person.provider=none")
            .run(c -> assertTrue(c.getBean(PersonCreditsSource.class).searchPerson("[假資料] 林雨晴").isEmpty()));
    }
    @Test void defaultDoesNotExposeFixtureActorsAndUnknownProvidersFailAtStartup() {
        context.run(c -> assertTrue(c.getBean(PersonCreditsSource.class).searchPerson("[假資料] 林雨晴").isEmpty()));
        context.withPropertyValues("metadata.person.provider=typo").run(c -> assertNotNull(c.getStartupFailure()));
    }
}
