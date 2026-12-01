package com.group12.tvsearch.sources;

import java.io.PrintStream;

/**
 * Explicit two-request live check: translations and alternative titles for one TV ID.
 * Reads credentials from the process environment; prints safe reasons and counts only.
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
            System.out.println("原因=INVALID_TV_ID");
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
            var translations = client instanceof HttpTmdbClient http ? http.translationRows(tvId)
                : new HttpTmdbClient.RowResult<>(client.tvTranslations(tvId), 0);
            var alternatives = client instanceof HttpTmdbClient http ? http.alternativeTitleRows(tvId)
                : new HttpTmdbClient.RowResult<>(client.tvAlternativeTitles(tvId), 0);
            output.println("TMDB_TRANSLATIONS: SUCCESS");
            output.println("TV_ID: " + tvId);
            output.println("TRANSLATIONS: " + translations.rows().size());
            output.println("TRANSLATIONS_SKIPPED: " + translations.skippedRows());
            output.println("ALTERNATIVE_TITLES: " + alternatives.rows().size());
            output.println("ALTERNATIVE_TITLES_SKIPPED: " + alternatives.skippedRows());
            return 0;
        } catch (TmdbAccessException exception) {
            output.println("TMDB_TRANSLATIONS: " + exception.reason().name());
            output.println("TV_ID: " + tvId);
            if (exception.responseSize() >= 0) output.println("RESPONSE_SIZE_CHARACTERS: " + exception.responseSize());
            return 1;
        }
    }
}
