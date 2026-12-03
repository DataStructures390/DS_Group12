package com.group12.tvsearch.sources;

import java.nio.file.*;
import java.nio.channels.FileChannel;
import java.time.Clock;

/** Run only after the account holder confirms permission for this application's cache/search use. */
public final class PopularCatalogImportCommand {
    private PopularCatalogImportCommand() {}
    public static void main(String[] args) {
        boolean titles = args.length == 3 && "--translations".equals(args[2]);
        boolean countries = args.length == 4 && "--countries".equals(args[2]) && args[3].matches("[A-Z]{2}(,[A-Z]{2})*");
        if (!(args.length == 2 || titles || countries) || !"--approved-use".equals(args[1])) {
            System.out.println("Usage: PopularCatalogImportCommand <new-dedicated-database> --approved-use");
            System.out.println("       PopularCatalogImportCommand <imported-database> --approved-use --translations");
            System.out.println("       PopularCatalogImportCommand <imported-database> --approved-use --countries KR,JP,TW,CN");
            System.out.println("Confirm account permission for the intended search/cache use before running.");
            System.exit(2);
        }
        try {
            Path database = Path.of(args[0]).toAbsolutePath().normalize();
            Files.createDirectories(database.getParent());
            try (var channel = FileChannel.open(Path.of(database + ".import.lock"),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 var lock = channel.tryLock()) {
                if (lock == null) { System.out.println("CATALOG_IMPORT: ANOTHER_IMPORT_RUNNING"); System.exit(2); }
                var store = new PopularCatalogStore(database, 500, !titles && !countries, Clock.systemUTC());
                var client = new HttpTmdbClient(System.getenv("TMDB_READ_ACCESS_TOKEN"), System.getenv("TMDB_API_KEY"));
                if (titles) System.exit(importTitles(client, store));
                if (countries) System.exit(importCountries(client, store, java.util.List.of(args[3].split(","))));
                String result = new PopularCatalogImporter(client, store, () -> Thread.sleep(350)).run(2500, System.out);
                var state = store.state();
                System.out.printf("CATALOG_IMPORT: %s; accepted=%d; examined=%d; requests=%d; expires=%s%n",
                    result, state.accepted(), state.examined(), state.requests(), state.expiresAt());
                System.exit("COMPLETE".equals(result) ? 0 : 3);
            }
        } catch (TmdbAccessException e) {
            System.out.println("CATALOG_IMPORT: " + e.reason().name() + "; progress saved; no automatic retry");
            System.exit(1);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.out.println("CATALOG_IMPORT: INTERRUPTED; progress saved"); System.exit(1);
        } catch (Exception e) {
            // JDBC/transport messages may include paths, request URLs or account information.
            System.out.println("CATALOG_IMPORT: LOCAL_CONFIGURATION_OR_STORAGE_ERROR; no credentials printed");
            System.exit(2);
        }
    }

    /** Needs an already imported catalog; adds country lists beside it (Issue #45). */
    private static int importCountries(HttpTmdbClient client, PopularCatalogStore store, java.util.List<String> countries)
            throws java.sql.SQLException, InterruptedException {
        String result = new PopularCountryImporter(client, store, () -> Thread.sleep(350)).run(countries,
            PopularCountryImporter.TARGET_PER_COUNTRY, PopularCountryImporter.MAX_PAGES, 2500, System.out);
        var counts = new StringBuilder();
        for (String country : countries) {
            var state = store.countryState(country);
            counts.append("; ").append(country).append('=').append(state.counted())
                .append(" (new ").append(state.accepted()).append(')');
        }
        System.out.printf("COUNTRY_IMPORT: %s%s; catalog=%d; requests=%d; expires=%s%n", result, counts,
            store.acceptedTotal(), store.state().requests(), store.state().expiresAt());
        return "COMPLETE".equals(result) ? 0 : 3;
    }

    /** Needs an already imported catalog; only series recorded there are requested. */
    private static int importTitles(TmdbClient client, PopularCatalogStore store)
            throws java.sql.SQLException, InterruptedException {
        var titleStore = new PopularTranslationStore(store, Clock.systemUTC());
        String result = new PopularTranslationImporter(client, titleStore, () -> Thread.sleep(350)).run(2500, System.out);
        var progress = titleStore.progress();
        System.out.printf("TITLE_IMPORT: %s; done=%d/%d; failed=%d; expires=%s%n",
            result, progress.done(), progress.total(), progress.failed(), store.state().expiresAt());
        return "COMPLETE".equals(result) ? 0 : 3;
    }
}
