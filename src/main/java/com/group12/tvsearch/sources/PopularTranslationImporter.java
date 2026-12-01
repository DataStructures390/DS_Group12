package com.group12.tvsearch.sources;

import java.io.PrintStream;
import java.sql.SQLException;

/**
 * Two sequential requests per series. A series that cannot be read is recorded and skipped, then
 * offered again by the next run; a rejected key, a rate limit or an interruption stops at once.
 */
public final class PopularTranslationImporter {
    /** Several unreadable series in a row mean a broken connection rather than bad records. */
    static final int MAX_CONSECUTIVE_FAILURES = 5;
    private static final int REQUESTS_PER_SERIES = 2;
    private final TmdbClient client;
    private final PopularTranslationStore store;
    private final PopularCatalogImporter.Pause pause;

    public PopularTranslationImporter(TmdbClient client, PopularTranslationStore store,
                                      PopularCatalogImporter.Pause pause) {
        this.client = client; this.store = store; this.pause = pause;
    }

    public String run(int requestBudget, PrintStream output) throws SQLException, InterruptedException {
        if (requestBudget < REQUESTS_PER_SERIES || requestBudget > 2500)
            throw new IllegalArgumentException("Request budget must be 2..2500");
        if (store.progress().total() == 0) return "CATALOG_EMPTY";
        int used = 0;
        int failuresInARow = 0;
        for (long id : store.pending()) {
            if (used + REQUESTS_PER_SERIES > requestBudget) return "REQUEST_BUDGET";
            store.requireFresh();
            try {
                beforeRequest();
                used++;
                var translations = client.tvTranslations(id);
                beforeRequest();
                used++;
                var alternatives = client.tvAlternativeTitles(id);
                store.save(id, translations, alternatives);
                failuresInARow = 0;
            } catch (TmdbAccessException e) {
                switch (e.reason()) {
                    case AUTHENTICATION, RATE_LIMITED, INTERRUPTED -> throw e;
                    default -> store.fail(id, e.reason());
                }
                output.printf("TITLE_SKIPPED: tv %d; %s%n", id, e.reason());
                if (++failuresInARow >= MAX_CONSECUTIVE_FAILURES) return "TOO_MANY_FAILURES";
            }
            var now = store.progress();
            output.printf("TITLE_PROGRESS: %d/%d done; %d failed%n", now.done(), now.total(), now.failed());
        }
        return store.progress().failed() == 0 ? "COMPLETE" : "COMPLETE_WITH_FAILURES";
    }

    private void beforeRequest() throws SQLException, InterruptedException {
        pause.beforeRequest();
        store.recordRequest();
    }
}
