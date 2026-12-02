package com.group12.tvsearch.sources;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Live TMDB actor source (endpoints checked against the official reference on 2026-12-01):
 * GET /search/person, GET /person/{id} (also_known_as is only on details, not in search results),
 * GET /person/{id}/tv_credits (cast entries carry episode_count).
 * Request ceilings: searchPerson sends at most 1 + MAX_CANDIDATES requests, tvCredits exactly 1.
 * No retries; 401/403/429/timeouts surface as TmdbAccessException like the rest of the TMDB adapter.
 * TMDB states an upper limit of roughly 40 requests per second; these calls stay far below it.
 */
public final class TmdbPersonCreditsSource implements PersonCreditsSource {
    /** Candidates returned per search; each one costs one details request for also_known_as. */
    public static final int MAX_CANDIDATES = 3;
    public static final int MAX_REQUESTS_PER_SEARCH = 1 + MAX_CANDIDATES;
    static final int MAX_QUERY_LENGTH = 300;
    private final HttpTmdbClient client;
    private final String language;
    public TmdbPersonCreditsSource withRequestObserver(java.util.function.IntConsumer observer) {
        return new TmdbPersonCreditsSource(client.withRequestObserver(observer), language);
    }

    public TmdbPersonCreditsSource(HttpTmdbClient client) {
        this(client, "en-US");
    }

    /** language only affects series titles in tv_credits, for example en-US or zh-TW. */
    public TmdbPersonCreditsSource(HttpTmdbClient client, String language) {
        this.client = java.util.Objects.requireNonNull(client);
        if (language == null || !language.matches("[a-z]{2}(-[A-Z]{2})?"))
            throw new IllegalArgumentException("language must look like en-US");
        this.language = language;
    }

    @Override public List<PersonCandidate> searchPerson(String name) {
        String query = name == null ? "" : name.strip();
        if (query.isEmpty() || query.length() > MAX_QUERY_LENGTH) return List.of();
        JsonNode search = client.get("search/person?include_adult=false&page=1&language=en-US&query="
            + URLEncoder.encode(query, StandardCharsets.UTF_8).replace("+", "%20"));
        JsonNode rows = search.path("results");
        if (!rows.isArray()) throw malformed();
        List<PersonCandidate> candidates = new ArrayList<>();
        for (JsonNode row : rows) {
            if (candidates.size() >= MAX_CANDIDATES) break;
            if (!row.isObject()) throw malformed();
            long id = positiveId(row);
            String personName = text(row, "name").strip();
            if (personName.isEmpty()) continue;
            JsonNode popularity = row.path("popularity");
            if (!popularity.isMissingNode() && !popularity.isNull() && !popularity.isNumber()) throw malformed();
            candidates.add(new PersonCandidate(id, personName, alsoKnownAs(id),
                text(row, "known_for_department"), popularity.asDouble(0)));
        }
        return List.copyOf(candidates);
    }

    private List<String> alsoKnownAs(long personId) {
        JsonNode details = client.get("person/" + personId + "?language=en-US");
        if (details.path("id").asLong(-1) != personId) throw malformed();
        JsonNode names = details.path("also_known_as");
        if (names.isMissingNode() || names.isNull()) return List.of();
        if (!names.isArray()) throw malformed();
        List<String> result = new ArrayList<>();
        for (JsonNode n : names) {
            if (!n.isTextual()) throw malformed();
            String value = n.asText().strip();
            if (!value.isEmpty() && !result.contains(value)) result.add(value);
        }
        return result;
    }

    @Override public List<TvCredit> tvCredits(long personId) {
        if (personId <= 0) throw new IllegalArgumentException("A positive TMDB person ID is required");
        JsonNode json = client.get("person/" + personId + "/tv_credits?language=" + language);
        if (json.path("id").asLong(-1) != personId || !json.path("cast").isArray()) throw malformed();
        Map<Long, TvCredit> byTv = new LinkedHashMap<>();
        for (JsonNode row : json.path("cast")) {
            if (!row.isObject()) throw malformed();
            long tvId = positiveId(row);
            String name = text(row, "name").strip();
            if (name.isEmpty()) name = text(row, "original_name").strip();
            if (name.isEmpty()) continue;
            List<Integer> genres = new ArrayList<>();
            JsonNode genreIds = row.path("genre_ids");
            if (!genreIds.isMissingNode() && !genreIds.isNull()) {
                if (!genreIds.isArray()) throw malformed();
                for (JsonNode g : genreIds) {
                    if (!g.isInt()) throw malformed();
                    genres.add(g.asInt());
                }
            }
            String date = text(row, "first_air_date");
            if (!date.isEmpty() && !date.matches("\\d{4}-\\d{2}-\\d{2}")) throw malformed();
            JsonNode episodes = row.path("episode_count");
            if (!episodes.isMissingNode() && !episodes.isNull() && !episodes.isInt()) throw malformed();
            TvCredit credit = new TvCredit(tvId, name, text(row, "original_name").strip(), genres, date,
                text(row, "character").strip(), Math.max(0, episodes.asInt(0)));
            byTv.merge(tvId, credit, TmdbPersonCreditsSource::mergeRoles);
        }
        return List.copyOf(byTv.values());
    }

    /** Several roles on one series: keep the first entry, join characters, keep the larger episode count. */
    private static TvCredit mergeRoles(TvCredit first, TvCredit next) {
        String characters = first.character().isEmpty() ? next.character()
            : next.character().isEmpty() || first.character().equals(next.character()) ? first.character()
            : first.character() + " / " + next.character();
        return new TvCredit(first.tvId(), first.name(), first.originalName(), first.genreIds(), first.firstAirDate(),
            characters, Math.max(first.episodeCount(), next.episodeCount()));
    }

    private static long positiveId(JsonNode row) {
        JsonNode id = row.path("id");
        if (!id.isIntegralNumber() || !id.canConvertToLong() || id.asLong() <= 0) throw malformed();
        return id.asLong();
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) return "";
        if (!value.isTextual()) throw malformed();
        return value.asText();
    }

    private static TmdbAccessException malformed() {
        return new TmdbAccessException(TmdbAccessException.Reason.MALFORMED_RESPONSE);
    }
}
