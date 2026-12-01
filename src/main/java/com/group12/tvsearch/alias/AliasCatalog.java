package com.group12.tvsearch.alias;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.group12.tvsearch.query.QueryProcessor;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * In-memory alias table: normalized name -> TMDB TV IDs. One name may belong to several series,
 * and every one of them is kept; choosing between them is never done here.
 * An invalid record is left out and explained in {@link #rejected()}; a file that is not a JSON
 * array is refused as a whole.
 */
public final class AliasCatalog {
    public static final String RESOURCE = "/data/aliases/popular-aliases.json";
    public static final Set<String> LANGUAGES = Set.of("zh-Hant", "zh-Hans", "en", "ja", "ko");
    static final int MAX_TITLE_LENGTH = 200;
    private static final String VERIFIED = "VERIFIED";
    private static final String GAP_FILL = "GAP_FILL";
    private static final String UNCONFIRMED_PLACEHOLDER = "待確認";
    /** Contributors record Taiwan dates, so "not in the future" must not depend on the server zone. */
    private static final ZoneId CHECK_ZONE = ZoneId.of("Asia/Taipei");
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    /** position is the 1-based place of the record in the file. */
    public record Rejection(int position, String reason) {}

    private final QueryProcessor processor = new QueryProcessor();
    private final List<VerifiedAlias> aliases;
    private final List<Rejection> rejected;
    private final Map<String, Set<Long>> idsByTitle = new HashMap<>();
    private final Map<Long, List<VerifiedAlias>> aliasesById = new HashMap<>();

    private AliasCatalog(List<VerifiedAlias> aliases, List<Rejection> rejected) {
        this.aliases = List.copyOf(aliases);
        this.rejected = List.copyOf(rejected);
        for (VerifiedAlias alias : this.aliases) {
            idsByTitle.computeIfAbsent(processor.normalize(alias.title()), key -> new HashSet<>())
                    .add(alias.tmdbTvId());
            aliasesById.computeIfAbsent(alias.tmdbTvId(), key -> new ArrayList<>()).add(alias);
        }
    }

    public static AliasCatalog empty() {
        return new AliasCatalog(List.of(), List.of());
    }

    public static AliasCatalog fromClasspath() throws IOException {
        return fromClasspath(RESOURCE, Clock.systemUTC());
    }

    static AliasCatalog fromClasspath(String resource, Clock clock) throws IOException {
        try (InputStream stream = AliasCatalog.class.getResourceAsStream(resource)) {
            if (stream == null) throw new IOException("找不到別名檔：" + resource);
            return load(stream, clock);
        }
    }

    public static AliasCatalog load(InputStream stream, Clock clock) throws IOException {
        JsonNode root;
        try {
            root = JSON.readTree(stream);
        } catch (JsonProcessingException e) {
            throw new IOException("別名檔不是有效的 JSON", e);
        }
        if (root == null || !root.isArray()) throw new IOException("別名檔最外層必須是 JSON 陣列");
        LocalDate today = LocalDate.ofInstant(clock.instant(), CHECK_ZONE);
        QueryProcessor processor = new QueryProcessor();
        List<VerifiedAlias> accepted = new ArrayList<>();
        List<Rejection> rejected = new ArrayList<>();
        Set<List<Object>> seen = new HashSet<>();
        for (int i = 0; i < root.size(); i++) {
            try {
                VerifiedAlias alias = parse(root.get(i), today);
                if (!seen.add(List.of(alias.tmdbTvId(), alias.language(), processor.normalize(alias.title()))))
                    throw new IllegalArgumentException("同一部影集、同一語言的別名重複");
                accepted.add(alias);
            } catch (IllegalArgumentException e) {
                rejected.add(new Rejection(i + 1, e.getMessage()));
            }
        }
        return new AliasCatalog(accepted, rejected);
    }

    private static VerifiedAlias parse(JsonNode node, LocalDate today) {
        if (!node.isObject()) throw new IllegalArgumentException("每一筆都必須是 JSON 物件");
        JsonNode id = node.path("tmdbTvId");
        if (!id.isIntegralNumber() || !id.canConvertToLong() || id.longValue() <= 0)
            throw new IllegalArgumentException("tmdbTvId 必須是正整數");
        if (!VERIFIED.equals(text(node, "status")))
            throw new IllegalArgumentException("status 必須是 VERIFIED，未查核的名稱不能用於搜尋");
        String language = text(node, "language");
        if (!LANGUAGES.contains(language))
            throw new IllegalArgumentException("language 必須是 zh-Hant、zh-Hans、en、ja 或 ko");
        String title = text(node, "alias");
        if (title.equals(UNCONFIRMED_PLACEHOLDER))
            throw new IllegalArgumentException("alias 是「待確認」，不是真正的名稱");
        if (title.length() > MAX_TITLE_LENGTH)
            throw new IllegalArgumentException("alias 不能超過 " + MAX_TITLE_LENGTH + " 字");
        String source = text(node, "source");
        if (!isHttpsUrl(source)) throw new IllegalArgumentException("source 必須是完整的 https 網址");
        LocalDate checkedAt;
        try {
            checkedAt = LocalDate.parse(text(node, "checkedAt"));
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("checkedAt 必須是 YYYY-MM-DD 日期");
        }
        if (checkedAt.isAfter(today)) throw new IllegalArgumentException("checkedAt 不能是未來日期");
        boolean gapFill = node.has("purpose");
        if (gapFill && !GAP_FILL.equals(text(node, "purpose")))
            throw new IllegalArgumentException("purpose 只能是 GAP_FILL（補缺漏），標準答案不填");
        return new VerifiedAlias(id.longValue(), language, title, source, checkedAt, gapFill);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (!value.isTextual() || value.textValue().isBlank())
            throw new IllegalArgumentException("缺少 " + field);
        return value.textValue().strip();
    }

    private static boolean isHttpsUrl(String value) {
        try {
            URI uri = URI.create(value);
            return "https".equals(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Every series that has this exact (normalized) name; empty when the name is unknown. */
    public Set<Long> find(String query) {
        return Set.copyOf(idsByTitle.getOrDefault(processor.normalize(query), Set.of()));
    }

    /** Checked names of one series, in file order. */
    public List<VerifiedAlias> aliasesOf(long tmdbTvId) {
        return List.copyOf(aliasesById.getOrDefault(tmdbTvId, List.of()));
    }

    /**
     * Keeps only series present in the local catalog. Each computer imports its own TMDB popular
     * list, so an ID missing from one of them is not a data error.
     */
    public AliasCatalog restrictedTo(Set<Long> knownTmdbIds) {
        return new AliasCatalog(aliases.stream()
                .filter(alias -> knownTmdbIds.contains(alias.tmdbTvId())).toList(), rejected);
    }

    public List<VerifiedAlias> aliases() { return aliases; }
    public List<Rejection> rejected() { return rejected; }
}
