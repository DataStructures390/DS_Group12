package com.group12.tvsearch.sources;

import java.io.PrintStream;

/**
 * Explicit two-request live check: translations and alternative titles for one TV ID.
 * Reads credentials from the process environment, prints titles only, never persists responses.
 */
public final class TmdbTranslationsCommand {
    private TmdbTranslationsCommand() {}

    public static void main(String[] args) {
        long tvId;
        try {
            tvId = args.length == 1 ? Long.parseLong(args[0].trim()) : -1;
        } catch (NumberFormatException e) {
            tvId = -1;
        }
        if (tvId <= 0) {
            System.out.println("USAGE: TmdbTranslationsCommand <TMDB TV ID>");
            System.exit(2);
        }
        try {
            var client = new HttpTmdbClient(System.getenv("TMDB_READ_ACCESS_TOKEN"), System.getenv("TMDB_API_KEY"));
            System.exit(run(client, tvId, System.out));
        } catch (IllegalArgumentException exception) {
            // Do not print exception messages from credentials or HTTP libraries.
            System.out.println("TMDB_TRANSLATIONS: INVALID_CREDENTIAL_CONFIGURATION");
            System.exit(2);
        }
    }

    static int run(TmdbClient client, long tvId, PrintStream output) {
        try {
            var translations = client.tvTranslations(tvId);
            var alternatives = client.tvAlternativeTitles(tvId);
            output.println("TMDB_TRANSLATIONS: SUCCESS");
            output.println("TV_ID: " + tvId);
            output.println("TRANSLATIONS: " + translations.size());
            for (var t : translations) output.println("  " + t.tag() + "\t" + t.title());
            output.println("ALTERNATIVE_TITLES: " + alternatives.size());
            for (var a : alternatives)
                output.println("  " + (a.region().isEmpty() ? "--" : a.region()) + "\t" + a.title()
                    + (a.type().isEmpty() ? "" : "\t(" + a.type() + ")"));
            return 0;
        } catch (TmdbAccessException exception) {
            output.println("TMDB_TRANSLATIONS: " + exception.reason().name());
            return 1;
        }
    }
}
