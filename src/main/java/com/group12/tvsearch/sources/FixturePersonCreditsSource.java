package com.group12.tvsearch.sources;

import com.group12.tvsearch.query.QueryProcessor;
import java.util.List;
import java.util.Map;

/**
 * Offline fake actors for B. Every name and title starts with [假資料]; person IDs 800001-800004 and
 * TV IDs 900101-900107 do not refer to real TMDB records. TMDB TV genre IDs used: 18 Drama, 80 Crime,
 * 35 Comedy, 16 Animation, 10764 Reality.
 * Cases: 800001 has main roles, a 1-episode guest role, a 2-episode role (guest boundary),
 * an animation credit and a reality credit; 800002 and 800003 share the same name;
 * 800004 only acts in films, so tvCredits is empty.
 */
public final class FixturePersonCreditsSource implements PersonCreditsSource {
    public static final long LEAD_ACTOR = 800001;
    public static final long SAME_NAME_A = 800002;
    public static final long SAME_NAME_B = 800003;
    public static final long FILM_ONLY = 800004;
    public static final String SAME_NAME = "[假資料] 王小明";

    private static final List<PersonCandidate> PEOPLE = List.of(
        new PersonCandidate(LEAD_ACTOR, "[假資料] 林雨晴", List.of("[假資料] Lin Yu-ching", "[假資料] 林雨晴"), "Acting", 35.2),
        new PersonCandidate(SAME_NAME_A, SAME_NAME, List.of("[假資料] Wang Hsiao-ming"), "Acting", 12.5),
        new PersonCandidate(SAME_NAME_B, SAME_NAME, List.of(), "Acting", 3.1),
        new PersonCandidate(FILM_ONLY, "[假資料] Movie Only Actor", List.of(), "Acting", 20.0));

    private static final Map<Long, List<TvCredit>> CREDITS = Map.of(
        LEAD_ACTOR, List.of(
            new TvCredit(900101, "[假資料] 港口日記", "[假資料] 港口日記", List.of(18), "2024-03-01", "[假資料] 女主角", 20),
            new TvCredit(900102, "[假資料] 夜市人生", "[假資料] 夜市人生", List.of(18, 35), "2019-07-15", "[假資料] 路人", 1),
            new TvCredit(900103, "[假資料] 校園日常", "[假資料] 校園日常", List.of(35), "2021-09-01", "[假資料] 老師", 2),
            new TvCredit(900104, "[假資料] 刑警本色", "[假資料] 刑警本色", List.of(80, 18), "2016-01-10", "[假資料] 警官", 12),
            new TvCredit(900105, "[假資料] 動畫小隊", "[假資料] 動畫小隊", List.of(16), "2022-04-01", "[假資料] 配音", 24),
            new TvCredit(900106, "[假資料] 明星大挑戰", "[假資料] 明星大挑戰", List.of(10764), "2023-05-05", "[假資料] 本人", 3)),
        SAME_NAME_A, List.of(
            new TvCredit(900107, "[假資料] 家族旅行", "[假資料] 家族旅行", List.of(18), "2020-02-02", "[假資料] 哥哥", 16)),
        SAME_NAME_B, List.of(
            new TvCredit(900101, "[假資料] 港口日記", "[假資料] 港口日記", List.of(18), "2024-03-01", "[假資料] 船長", 1)),
        FILM_ONLY, List.of());

    private final QueryProcessor processor = new QueryProcessor();

    @Override public List<PersonCandidate> searchPerson(String name) {
        String query = processor.normalize(name);
        if (query.isBlank()) return List.of();
        return PEOPLE.stream().filter(p -> processor.normalize(p.name()).equals(query)
            || p.alsoKnownAs().stream().anyMatch(a -> processor.normalize(a).equals(query))).toList();
    }

    @Override public List<TvCredit> tvCredits(long personId) {
        return CREDITS.getOrDefault(personId, List.of());
    }
}
