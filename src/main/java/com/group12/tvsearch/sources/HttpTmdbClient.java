package com.group12.tvsearch.sources;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.group12.tvsearch.model.Series;
import com.group12.tvsearch.query.QueryProcessor;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/** Conservative exact-title resolver: TV search then scope-checked details, at most two requests. */
public class HttpTmdbClient implements TmdbClient, TmdbCatalogSource {
    private final HttpClient http;
    private final URI base;
    private final String token;
    private final String apiKey;
    private final Duration timeout;
    private final ObjectMapper mapper = new ObjectMapper();
    private final QueryProcessor processor = new QueryProcessor();
    private java.util.function.IntConsumer requestObserver = ignored -> {};

    /** Independent observer scope for one search; never mutates the shared client. */
    public HttpTmdbClient withRequestObserver(java.util.function.IntConsumer observer) {
        var scoped = new HttpTmdbClient(http, base, token, apiKey, timeout);
        scoped.requestObserver = java.util.Objects.requireNonNull(observer);
        return scoped;
    }

    public HttpTmdbClient(String readAccessToken) {
        this(readAccessToken, "");
    }

    public HttpTmdbClient(String readAccessToken, String apiKey) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NEVER).build(), URI.create("https://api.themoviedb.org/3/"),
            readAccessToken, apiKey, Duration.ofSeconds(5));
    }

    /** Alternate base is for controlled local transport tests, never a user-supplied URL. */
    public HttpTmdbClient(HttpClient http, URI base, String token, Duration timeout) {
        this(http, base, token, "", timeout);
    }

    public HttpTmdbClient(HttpClient http, URI base, String token, String apiKey, Duration timeout) {
        String selectedToken = token == null ? "" : token.trim();
        String selectedKey = apiKey == null ? "" : apiKey.trim();
        if (!selectedToken.isEmpty()) {
            if (!selectedToken.matches("[A-Za-z0-9._~+/=-]+"))
                throw new IllegalArgumentException("Invalid TMDB read access token format");
            selectedKey = "";
        } else if (!selectedKey.matches("[A-Za-z0-9]+")) {
            throw new IllegalArgumentException("A TMDB read access token or API key is required");
        }
        if (timeout == null || timeout.isNegative() || timeout.isZero())
            throw new IllegalArgumentException("A positive request timeout is required");
        if (base == null || !base.isAbsolute() || !base.toString().endsWith("/")
                || !("http".equals(base.getScheme()) || "https".equals(base.getScheme()))
                || base.getRawQuery() != null || base.getRawFragment() != null)
            throw new IllegalArgumentException("A fixed absolute API base URL is required");
        this.http = java.util.Objects.requireNonNull(http);
        this.base = base;
        this.token = selectedToken;
        this.apiKey = selectedKey;
        this.timeout = timeout;
    }

    @Override public Optional<Series> resolveSeries(String title) {
        String query = processor.normalize(title);
        if (query.isBlank()) return Optional.empty();
        JsonNode search = get("search/tv?include_adult=false&page=1&language=en-US&query="
            + URLEncoder.encode(query, StandardCharsets.UTF_8));
        JsonNode rows = search.path("results");
        if (!rows.isArray()) throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        Set<Long> exactIds = new LinkedHashSet<>();
        for (JsonNode row : rows) {
            if (!row.isObject()) throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
            for (String field : new String[]{"name", "original_name"}) {
                if (row.hasNonNull(field) && !row.path(field).isTextual())
                    throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
            }
            if (query.equals(processor.normalize(row.path("name").asText("")))
                    || query.equals(processor.normalize(row.path("original_name").asText("")))) {
                if (!row.path("id").isIntegralNumber() || !row.path("id").canConvertToLong() || row.path("id").asLong() <= 0)
                    throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
                exactIds.add(row.path("id").asLong());
            }
        }
        // A remake/title collision or truncated result set is not a verified identity.
        if (exactIds.size() != 1 || search.path("total_pages").asInt(1) > 1) return Optional.empty();
        long id = exactIds.iterator().next();
        return resolveSeriesById(id);
    }

    @Override public Candidates seriesCandidates(String title) {
        String query=processor.normalize(title);
        if(query.isBlank()) return new Candidates(java.util.List.of(),true);
        JsonNode result=get("search/tv?include_adult=false&page=1&language=en-US&query="+URLEncoder.encode(query,StandardCharsets.UTF_8));
        if(!result.path("results").isArray() || result.path("results").size()>20)
            throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        var choices=new java.util.LinkedHashMap<Long,com.group12.tvsearch.model.SeriesCandidate>();
        for(var row:result.path("results")) {
            if(!row.isObject()) throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
            String name=textOrEmpty(row,"name"), original=textOrEmpty(row,"original_name");
            if(!query.equals(processor.normalize(name)) && !query.equals(processor.normalize(original))) continue;
            if(!row.path("id").isIntegralNumber() || !row.path("id").canConvertToLong() || row.path("id").asLong()<=0)
                throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
            String date=textOrEmpty(row,"first_air_date");
            if(!date.isBlank()) try { java.time.LocalDate.parse(date); }
            catch(java.time.format.DateTimeParseException e) { throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE); }
            var countries=new LinkedHashSet<String>();
            if(row.hasNonNull("origin_country")) {
                if(!row.path("origin_country").isArray()) throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
                for(var country:row.path("origin_country")) {
                    if(!country.isTextual() || !country.asText().matches("[A-Z]{2}")) throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
                    countries.add(country.asText());
                }
            }
            long id=row.path("id").asLong();
            var candidate=new com.group12.tvsearch.model.SeriesCandidate(id,name.isBlank()?original:name,
                original.isBlank()?name:original,String.join(",",countries),date);
            var previous=choices.putIfAbsent(id,candidate);
            if(previous!=null && !previous.equals(candidate)) throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        }
        return new Candidates(java.util.List.copyOf(choices.values()),result.path("total_pages").isIntegralNumber() && result.path("total_pages").canConvertToInt()
            && result.path("total_pages").asInt()>=0 && result.path("total_pages").asInt()<=1);
    }

    @Override public Optional<Series> resolveSeriesById(long id) {
        if (id <= 0) throw new IllegalArgumentException("A positive TMDB TV ID is required");
        JsonNode details = get("tv/" + id + "?language=en-US");
        return parseSeries(id, details);
    }

    @Override public Page popular(int page) {
        if (page < 1 || page > 100) throw new IllegalArgumentException("Popular page must be between 1 and 100");
        JsonNode json = get("tv/popular?language=en-US&page=" + page);
        if (!json.path("page").isIntegralNumber() || !json.path("page").canConvertToInt() || json.path("page").asInt() != page
                || !json.path("total_pages").isIntegralNumber() || !json.path("total_pages").canConvertToInt() || json.path("total_pages").asInt() < page
                || !json.path("results").isArray() || json.path("results").size() > 100)
            throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        var ids = new java.util.ArrayList<Long>();
        for (var row : json.path("results")) {
            if (!row.path("id").isIntegralNumber() || !row.path("id").canConvertToLong() || row.path("id").asLong() <= 0)
                throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
            ids.add(row.path("id").asLong());
        }
        return new Page(page, json.path("total_pages").asInt(), ids);
    }

    /** Our own bound on pages per country; the TMDB reference states no maximum. */
    static final int MAX_DISCOVER_PAGE = 500;

    /**
     * One request; checked 2026-12-03 against https://developer.themoviedb.org/reference/discover-tv.
     * country is an ISO 3166-1 code such as KR. A country without series answers an empty page.
     */
    @Override public Page discover(String country, int page) {
        if (country == null || !country.matches("[A-Z]{2}"))
            throw new IllegalArgumentException("Country must be a two-letter code such as KR");
        if (page < 1 || page > MAX_DISCOVER_PAGE)
            throw new IllegalArgumentException("Discover page must be between 1 and " + MAX_DISCOVER_PAGE);
        JsonNode json = get("discover/tv?include_adult=false&language=en-US&sort_by=popularity.desc&with_origin_country="
            + country + "&page=" + page);
        JsonNode rows = json.path("results");
        int total = json.path("total_pages").asInt(-1);
        if (!json.path("page").isIntegralNumber() || !json.path("page").canConvertToInt() || json.path("page").asInt() != page
                || !json.path("total_pages").isIntegralNumber() || !json.path("total_pages").canConvertToInt()
                || total < 0 || (total < page && !rows.isEmpty()) || !rows.isArray() || rows.size() > 100)
            throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        var ids = new java.util.ArrayList<Long>();
        for (var row : rows) {
            if (!row.path("id").isIntegralNumber() || !row.path("id").canConvertToLong() || row.path("id").asLong() <= 0)
                throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
            ids.add(row.path("id").asLong());
        }
        return new Page(page, total, ids);
    }

    @Override public Optional<Basic> basic(long id) {
        if (id <= 0) throw new IllegalArgumentException("A positive TMDB TV ID is required");
        JsonNode details = get("tv/" + id + "?language=en-US");
        var series = parseSeries(id, details);
        if (series.isEmpty()) return Optional.empty();
        String name = details.path("name").asText("");
        String language = details.path("original_language").asText("");
        String date = details.path("first_air_date").asText("");
        if (name.isBlank() || !details.path("name").isTextual() || !language.matches("[a-z]{2,3}")
                || !details.path("original_language").isTextual())
            throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        if (details.hasNonNull("first_air_date") && !details.path("first_air_date").isTextual())
            throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        if (!date.isEmpty()) {
            try { java.time.LocalDate.parse(date); }
            catch (java.time.format.DateTimeParseException e) { throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE); }
        }
        return Optional.of(new Basic(series.get(), name, language, date));
    }

    /** One request; no language parameter exists for this endpoint. Entries with an empty data.name are skipped. */
    @Override public java.util.List<TmdbTranslation> tvTranslations(long tvId) {
        return translationRows(tvId).rows();
    }

    record RowResult<T>(java.util.List<T> rows, int skippedRows) {
        RowResult { rows = java.util.List.copyOf(rows); }
    }

    RowResult<TmdbTranslation> translationRows(long tvId) {
        if (tvId <= 0) throw new IllegalArgumentException("A positive TMDB TV ID is required");
        JsonNode json = get("tv/" + tvId + "/translations");
        if (!json.path("translations").isArray())
            throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        checkResponseId(json, tvId);
        var translations = new java.util.ArrayList<TmdbTranslation>();
        int skipped = 0;
        for (JsonNode row : json.path("translations")) {
            try {
                if (!row.isObject()) throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
                String language = textOrEmpty(row, "iso_639_1");
                String region = textOrEmpty(row, "iso_3166_1");
                String title = textOrEmpty(row.path("data"), "name").strip();
                if (title.isEmpty() || language.isEmpty()) { skipped++; continue; }
                if (!language.matches("[a-z]{2,3}") || !(region.isEmpty() || region.matches("[A-Z]{2}")))
                    throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
                translations.add(new TmdbTranslation(language, region, title));
            } catch (TmdbAccessException invalidRow) {
                if (invalidRow.reason() != TmdbAccessException.Reason.MALFORMED_RESPONSE) throw invalidRow;
                skipped++;
            }
        }
        return new RowResult<>(translations, skipped);
    }

    /** One request. Entries with an empty title are skipped; the free-text type is kept as given. */
    @Override public java.util.List<TmdbAlternativeTitle> tvAlternativeTitles(long tvId) {
        return alternativeTitleRows(tvId).rows();
    }

    RowResult<TmdbAlternativeTitle> alternativeTitleRows(long tvId) {
        if (tvId <= 0) throw new IllegalArgumentException("A positive TMDB TV ID is required");
        JsonNode json = get("tv/" + tvId + "/alternative_titles");
        if (!json.path("results").isArray())
            throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        checkResponseId(json, tvId);
        var titles = new java.util.ArrayList<TmdbAlternativeTitle>();
        int skipped = 0;
        for (JsonNode row : json.path("results")) {
            try {
                if (!row.isObject()) throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
                String region = textOrEmpty(row, "iso_3166_1");
                String title = textOrEmpty(row, "title").strip();
                if (title.isEmpty()) { skipped++; continue; }
                if (!(region.isEmpty() || region.matches("[A-Z]{2}")))
                    throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
                titles.add(new TmdbAlternativeTitle(region, title, textOrEmpty(row, "type").strip()));
            } catch (TmdbAccessException invalidRow) {
                if (invalidRow.reason() != TmdbAccessException.Reason.MALFORMED_RESPONSE) throw invalidRow;
                skipped++;
            }
        }
        return new RowResult<>(titles, skipped);
    }

    private static void checkResponseId(JsonNode json, long tvId) {
        if (!json.path("id").isIntegralNumber() || !json.path("id").canConvertToLong()
                || json.path("id").asLong() <= 0)
            throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        if (json.path("id").asLong() != tvId) throw failure(TmdbAccessException.Reason.ID_MISMATCH);
    }

    /** Missing or null is empty; any other non-text value is a malformed response. */
    private static String textOrEmpty(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) return "";
        if (!value.isTextual()) throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        return value.asText();
    }

    private Optional<Series> parseSeries(long id, JsonNode details) {
        if (!details.path("id").isIntegralNumber() || !details.path("id").canConvertToLong()
                || details.path("id").asLong(-1) != id)
            throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        if (!Set.of("Scripted", "Miniseries").contains(details.path("type").asText())) return Optional.empty();
        JsonNode genres = details.path("genres");
        if (!genres.isArray() || genres.isEmpty()) return Optional.empty();
        for (JsonNode genre : genres) {
            String name = genre.path("name").asText("");
            if (name.isBlank()) return Optional.empty();
            if (name.equalsIgnoreCase("Animation") || name.equalsIgnoreCase("Documentary")
                    || name.equalsIgnoreCase("Reality") || name.equalsIgnoreCase("Talk")
                    || name.equalsIgnoreCase("News")) return Optional.empty();
        }
        if (!details.path("original_name").isTextual()) throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        String originalTitle = details.path("original_name").asText("");
        if (originalTitle.isBlank()) throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        JsonNode countries = details.path("origin_country");
        if (!countries.isArray()) throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        Set<String> origins = new LinkedHashSet<>();
        for (JsonNode country : countries) {
            if (!country.isTextual() || !country.asText().matches("[A-Z]{2}"))
                throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
            origins.add(country.asText());
        }
        return Optional.of(new Series(id, originalTitle, String.join(",", origins), "tmdb:tv:" + id));
    }

    /** One GET with this client's credentials, timeout and typed errors; shared with TmdbPersonCreditsSource. */
    JsonNode get(String relativeUrl) {
        String requestPath = relativeUrl;
        if (!apiKey.isEmpty()) {
            requestPath += (relativeUrl.contains("?") ? "&" : "?") + "api_key=" + apiKey;
        }
        HttpRequest.Builder builder = HttpRequest.newBuilder(base.resolve(requestPath)).timeout(timeout)
            .header("Accept", "application/json");
        if (!token.isEmpty()) builder.header("Authorization", "Bearer " + token);
        HttpRequest request = builder.GET().build();
        try {
            requestObserver.accept(1);
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() == 401 || response.statusCode() == 403)
                throw failure(TmdbAccessException.Reason.AUTHENTICATION);
            if (response.statusCode() == 429) throw failure(TmdbAccessException.Reason.RATE_LIMITED);
            if (response.statusCode() != 200) throw failure(TmdbAccessException.Reason.HTTP_ERROR);
            if (response.body().length() > 1_000_000)
                throw new TmdbAccessException(TmdbAccessException.Reason.MALFORMED_RESPONSE, response.body().length());
            JsonNode json = mapper.readTree(response.body());
            if (json == null || !json.isObject()) throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
            return json;
        } catch (HttpTimeoutException e) {
            throw failure(TmdbAccessException.Reason.TIMEOUT);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw failure(TmdbAccessException.Reason.MALFORMED_RESPONSE);
        } catch (IOException e) {
            throw failure(TmdbAccessException.Reason.NETWORK);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw failure(TmdbAccessException.Reason.INTERRUPTED);
        }
    }

    private static TmdbAccessException failure(TmdbAccessException.Reason reason) {
        return new TmdbAccessException(reason);
    }
}
