package com.group12.tvsearch.sources;

import com.group12.tvsearch.model.Series;
import com.group12.tvsearch.query.QueryProcessor;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Offline fake TMDB data for teammates without a key. Every title starts with [假資料] and the
 * TV IDs 900001-900003 are deliberately outside the range of real series used in this project.
 * Cases covered: 900002 has no zh-TW translation; 900002 and 900003 share the zh-CN title
 * "[假資料] 夜行者" (same-name risk); 900001 has zh-TW, zh-CN and zh-HK titles that differ.
 */
public final class TmdbFixtureClient implements TmdbClient {
    public static final long CHEMISTRY = 900001;
    public static final long NIGHT_WALKER = 900002;
    public static final long NIGHT_SHIFT = 900003;
    public static final String SHARED_TITLE = "[假資料] 夜行者";

    private record Entry(Series series, List<TmdbTranslation> translations, List<TmdbAlternativeTitle> alternatives) {}

    private static final Map<Long, Entry> DATA = Map.of(
        CHEMISTRY, new Entry(new Series(CHEMISTRY, "[假資料] Chemistry Class", "US", "tmdb:tv:" + CHEMISTRY),
            List.of(
                new TmdbTranslation("en", "US", "[假資料] Chemistry Class"),
                new TmdbTranslation("zh", "TW", "[假資料] 化學老師"),
                new TmdbTranslation("zh", "CN", "[假資料] 化学老师"),
                new TmdbTranslation("zh", "HK", "[假資料] 化學導師"),
                new TmdbTranslation("ja", "JP", "[假資料] ケミストリー・クラス"),
                new TmdbTranslation("ko", "KR", "[假資料] 케미스트리 클래스")),
            List.of(
                new TmdbAlternativeTitle("US", "[假資料] CC", "common abbreviation"),
                new TmdbAlternativeTitle("TW", "[假資料] 絕命化學", ""))),
        NIGHT_WALKER, new Entry(new Series(NIGHT_WALKER, "[假資料] 밤의 산책자", "KR", "tmdb:tv:" + NIGHT_WALKER),
            List.of(
                new TmdbTranslation("ko", "KR", "[假資料] 밤의 산책자"),
                new TmdbTranslation("en", "US", "[假資料] Night Walker"),
                new TmdbTranslation("zh", "CN", SHARED_TITLE),
                new TmdbTranslation("ja", "JP", "[假資料] 夜を歩く者")),
            List.of(new TmdbAlternativeTitle("KR", "[假資料] Bam-ui Sanchaekja", "romanization"))),
        NIGHT_SHIFT, new Entry(new Series(NIGHT_SHIFT, "[假資料] 夜勤", "JP", "tmdb:tv:" + NIGHT_SHIFT),
            List.of(
                new TmdbTranslation("ja", "JP", "[假資料] 夜勤"),
                new TmdbTranslation("en", "US", "[假資料] Night Shift"),
                new TmdbTranslation("zh", "TW", "[假資料] 夜班"),
                new TmdbTranslation("zh", "CN", SHARED_TITLE)),
            List.of()));

    private final QueryProcessor processor = new QueryProcessor();

    public static List<Long> ids() {
        return List.of(CHEMISTRY, NIGHT_WALKER, NIGHT_SHIFT);
    }

    @Override public Optional<Series> resolveSeries(String title) {
        String query = processor.normalize(title);
        var matches = DATA.values().stream()
            .filter(e -> processor.normalize(e.series().originalTitle()).equals(query)).toList();
        return matches.size() == 1 ? Optional.of(matches.get(0).series()) : Optional.empty();
    }

    @Override public Optional<Series> resolveSeriesById(long id) {
        return Optional.ofNullable(DATA.get(id)).map(Entry::series);
    }

    @Override public List<TmdbTranslation> tvTranslations(long tvId) {
        Entry entry = DATA.get(tvId);
        return entry == null ? List.of() : entry.translations();
    }

    @Override public List<TmdbAlternativeTitle> tvAlternativeTitles(long tvId) {
        Entry entry = DATA.get(tvId);
        return entry == null ? List.of() : entry.alternatives();
    }
}
