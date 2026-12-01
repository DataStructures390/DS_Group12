package com.group12.tvsearch.sources;

import java.io.PrintStream;

/**
 * Explicit live check: person candidates for a name, then TV cast credits of the first candidate.
 * At most TmdbPersonCreditsSource.MAX_REQUESTS_PER_SEARCH + 1 requests. Reads credentials from the
 * process environment, prints names and titles only, never persists responses.
 */
public final class TmdbPersonCreditsCommand {
    private TmdbPersonCreditsCommand() {}

    public static void main(String[] args) {
        if (args.length != 1 || args[0].isBlank() || args[0].length() > 300) {
            System.out.println("USAGE: TmdbPersonCreditsCommand <person name>");
            System.exit(2);
        }
        try {
            var client = new HttpTmdbClient(System.getenv("TMDB_READ_ACCESS_TOKEN"), System.getenv("TMDB_API_KEY"));
            System.exit(run(new TmdbPersonCreditsSource(client), args[0], System.out));
        } catch (IllegalArgumentException exception) {
            // Do not print exception messages from credentials or HTTP libraries.
            System.out.println("TMDB_PERSON: INVALID_CREDENTIAL_CONFIGURATION");
            System.exit(2);
        }
    }

    static int run(PersonCreditsSource source, String name, PrintStream output) {
        try {
            var candidates = source.searchPerson(name);
            output.println("TMDB_PERSON: " + (candidates.isEmpty() ? "NO_CANDIDATES" : "SUCCESS"));
            output.println("CANDIDATES: " + candidates.size());
            for (var c : candidates)
                output.println("  " + c.personId() + "\t" + c.name() + "\t" + c.knownForDepartment()
                    + "\tpopularity=" + c.popularity() + "\taka=" + c.alsoKnownAs().size());
            if (candidates.isEmpty()) return 3;
            var credits = source.tvCredits(candidates.get(0).personId());
            output.println("TV_CREDITS_OF: " + candidates.get(0).personId());
            output.println("TV_CREDITS: " + credits.size());
            for (var t : credits)
                output.println("  " + t.tvId() + "\t" + t.name() + "\t" + (t.firstAirDate().isEmpty() ? "----" : t.firstAirDate())
                    + "\tepisodes=" + t.episodeCount() + "\tgenres=" + t.genreIds());
            return 0;
        } catch (TmdbAccessException exception) {
            output.println("TMDB_PERSON: " + exception.reason().name());
            return 1;
        }
    }
}
