package com.group12.tvsearch.sources;

import java.io.PrintStream;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;

/**
 * Adds the most popular live-action series of chosen production countries (Issue #45). Each country
 * collects series until `target` pass the existing scope check; series already in the catalog are
 * skipped without a request. Sequential, resumable and bounded like the global import: any TMDB
 * error stops the run with progress saved.
 */
public final class PopularCountryImporter {
    /** Agreed in Issue #45: 200 accepted series per country. */
    public static final int TARGET_PER_COUNTRY = 200;
    /** Our own bound on listing pages per country (20 series per TMDB page). */
    public static final int MAX_PAGES = 30;
    private final TmdbCatalogSource source;
    private final PopularCatalogStore store;
    private final PopularCatalogImporter.Pause pause;

    public PopularCountryImporter(TmdbCatalogSource source, PopularCatalogStore store, PopularCatalogImporter.Pause pause) {
        this.source = source; this.store = store; this.pause = pause;
    }

    /** COMPLETE, SOURCE_EXHAUSTED (a country ran out of pages first) or REQUEST_BUDGET. */
    public String run(List<String> countries, int target, int maxPages, int requestBudget, PrintStream output)
            throws SQLException, InterruptedException {
        if (requestBudget < 1 || requestBudget > 2500) throw new IllegalArgumentException("Request budget must be 1..2500");
        if (countries.isEmpty() || new HashSet<>(countries).size() != countries.size())
            throw new IllegalArgumentException("Countries must be given once each");
        for (String country : countries) store.startCountry(country, target, maxPages);
        int used = 0;
        boolean shortfall = false;
        for (String country : countries) {
            while (true) {
                store.requireFresh();
                var state = store.countryState(country);
                if (state.accepted() >= state.target()) break;
                var pending = store.pendingCountry(country);
                if (pending.isEmpty() && state.exhausted()) { shortfall = true; break; }
                if (used >= requestBudget) return "REQUEST_BUDGET";
                pause.beforeRequest();
                store.recordRequest();
                used++;
                if (pending.isPresent()) {
                    long id = pending.getAsLong();
                    store.finishCountry(country, id, source.basic(id));
                    var updated = store.countryState(country);
                    output.printf("COUNTRY_PROGRESS: %s %d/%d accepted; %d rejected; %d already listed%n",
                        country, updated.accepted(), updated.target(), updated.rejected(), updated.skipped());
                } else store.addCountryPage(country, source.discover(country, state.nextPage()));
            }
        }
        return shortfall ? "SOURCE_EXHAUSTED" : "COMPLETE";
    }
}
