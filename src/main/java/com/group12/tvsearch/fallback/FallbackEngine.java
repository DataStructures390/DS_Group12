package com.group12.tvsearch.fallback;

import com.group12.tvsearch.model.ScoredSearchResult;
import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.query.QueryProcessor;
import com.group12.tvsearch.ranking.RankingAlgorithm;
import com.group12.tvsearch.ranking.ResultMerger;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import static com.group12.tvsearch.fallback.FallbackTypes.*;

/** Stateless entry point; per-user counters, lists and deadlines live in a separate Session. */
public final class FallbackEngine {
    private final FallbackPolicy policy;
    private final FallbackPorts ports;
    private final QueryProcessor processor = new QueryProcessor();
    private final ScopeFilter scope = new ScopeFilter();
    private final RankingAlgorithm ranking = new RankingAlgorithm();
    private final ResultMerger merger = new ResultMerger();

    public FallbackEngine(FallbackPolicy policy, FallbackPorts ports) {
        this.policy = Objects.requireNonNull(policy);
        this.ports = Objects.requireNonNull(ports);
    }

    public Outcome search(Request request) {
        return new Session(Objects.requireNonNull(request)).run();
    }

    private final class Session {
        final Request request;
        final String query;
        final int limit;
        final long deadline = System.nanoTime() + policy.totalTimeout().toNanos();
        final Set<String> searched = new HashSet<>();
        final List<SearchResult> formal = new ArrayList<>();
        final LinkedHashMap<Long, List<SearchResult>> actorGroups = new LinkedHashMap<>();
        int searchLimit;
        final List<Candidate> candidates = new ArrayList<>();
        final List<Trace> trace = new ArrayList<>();
        int searches, aiCalls, verifications, broadenSearchCalls;
        Recognition recognition = Recognition.UNAVAILABLE;
        List<Extension> extensions = List.of();
        Stage stage = Stage.ORIGINAL;

        Session(Request request) {
            this.request = request;
            query = processor.normalize(request.query());
            limit = Math.max(1, Math.min(50, request.limit()));
            searchLimit = request.actorQuery() ? Math.min(6, policy.maxSearchCalls()) : policy.maxSearchCalls();
        }

        Outcome run() {
            if (query.isBlank()) return finish(Status.EMPTY_QUERY);
            if (request.query().length() > FallbackPolicy.MAX_QUERY_CHARS
                    || query.length() > FallbackPolicy.MAX_QUERY_CHARS) return finish(Status.QUERY_TOO_LONG);
            try {
                recognition = call(() -> ports.recognition().apply(query));
                if (recognition == Recognition.AMBIGUOUS) return finish(Status.AMBIGUOUS);
                boolean checkActorFirst = recognition == Recognition.UNRECOGNIZED && request.actorQuery();
                formal.addAll(lookup(Stage.ORIGINAL, query));
                if (!checkActorFirst && enough()) return finish(Status.RESULTS);

                stage = Stage.ALIASES;
                List<String> aliases = terms(call(() -> ports.aliases().expand(query)), policy.maxAliasQueries());
                if (aliases.isEmpty()) trace.add(new Trace(stage, query, 0, "沒有可用的已查核別名，略過此階段。"));
                for (String alias : aliases) {
                    formal.addAll(lookup(Stage.ALIASES, alias));
                    if (!checkActorFirst && enough()) return finish(Status.RESULTS);
                }

                List<ActorWork> actorTitles = List.of();
                if (recognition == Recognition.UNRECOGNIZED) {
                    stage = Stage.ACTOR;
                    ActorMatches actors = call(() -> ports.actors().apply(query));
                    if (actors.ambiguous()) return finish(Status.AMBIGUOUS);
                    var distinctWorks = new java.util.LinkedHashMap<Long, ActorWork>();
                    for (ActorWork work : actors.works()) {
                        if (distinctWorks.size() == FallbackPolicy.MAX_ACTOR_TITLES) break;
                        distinctWorks.putIfAbsent(work.tvId(), work);
                    }
                    actorTitles = List.copyOf(distinctWorks.values());
                    if (actorTitles.isEmpty()) trace.add(new Trace(stage, query, 0, "未取得已確認的演員參演影集。"));
                    // Different works can share a title; do not silently choose an identity.
                    if (actorTitles.stream().map(w -> processor.normalize(w.title())).distinct().count() < actorTitles.size())
                        return finish(Status.AMBIGUOUS);
                    if (!actorTitles.isEmpty()) {
                        searchLimit = Math.min(searchLimit, 6);
                        trace.add(new Trace(stage, query, 0,
                                "依演員作品順序搜尋前 3 部；每部先選一頁，再依既有分數補齊，總搜尋最多 6 次。"));
                    }
                    for (ActorWork work : actorTitles) {
                        addActorPages(work.tvId(), lookup(Stage.ACTOR, work.title(), work.tvId()));
                    }
                }

                if (enough()) return finish(Status.RESULTS);

                // Prefer the evidenced title over adding "心得" to an actor's name or an alias.
                String base = !actorTitles.isEmpty() ? actorTitles.get(0).title() : !aliases.isEmpty() ? aliases.get(0) : query;
                String[] related = {base + " 心得", base + " 影評"};
                for (int i = 0; i < policy.maxRelatedQueries(); i++) {
                    Long tvId = actorTitles.isEmpty() ? null : actorTitles.get(0).tvId();
                    List<SearchResult> pages = lookup(Stage.RELATED_TERMS, related[i], tvId);
                    if (tvId == null) formal.addAll(pages);
                    else addActorPages(tvId, pages);
                    if (enough()) return finish(Status.RESULTS);
                }

                // Latest STATUS decision: only unrecognized works may trigger AI, at most once.
                if (recognition == Recognition.UNRECOGNIZED && actorTitles.isEmpty()) {
                    if (searches >= searchLimit || verifications >= policy.maxVerificationCalls())
                        throw new FallbackCalls.Stopped(Status.LIMIT_REACHED);
                    stage = Stage.AI_SUGGEST;
                    aiCalls++;
                    List<String> suggestions = AiSuggestions.clean(call(() -> ports.ai().suggestQueries(query)), query);
                    trace.add(new Trace(stage, query, 0, "已請 AI 建議一次；清理後候選 " + suggestions.size()
                            + " 個，仍需重新搜尋驗證。"));
                    for (String suggestion : suggestions) {
                        List<SearchResult> verified = lookup(Stage.VERIFY, suggestion);
                        if (verified.isEmpty()) {
                            trace.add(new Trace(Stage.VERIFY, processor.normalize(suggestion), 0,
                                    "此 AI 候選未取得已驗證結果；請參考同階段的篩選計數。"));
                            continue;
                        }
                        Participation participation = Participation.NOT_APPLICABLE;
                        if (request.actorQuery()) {
                            participation = call(() -> ports.participation().apply(query, suggestion));
                            if (participation == Participation.NOT_APPLICABLE) participation = Participation.UNCONFIRMED;
                            if (participation == Participation.REJECTED) {
                                trace.add(new Trace(stage, suggestion, 0, "參演資料不符，未顯示此 AI 候選。"));
                                continue;
                            }
                        }
                        candidates.add(new Candidate(suggestion, rank(verified, 3), participation));
                        if (verified.size() >= Math.min(3, policy.requiredResults())) break;
                    }
                } else {
                    trace.add(new Trace(Stage.AI_SUGGEST, query, 0,
                            "已辨識作品／演員作品，或辨識服務不可用，未呼叫 AI。"));
                }
                return complete(!candidates.isEmpty() ? Status.AI_CANDIDATES
                        : formal.isEmpty() ? Status.NO_RESULTS : Status.RESULTS);
            } catch (FallbackCalls.Stopped stopped) {
                trace.add(new Trace(stage, "", 0, message(stopped.status)));
                return complete(stopped.status);
            }
        }

        Outcome complete(Status status) {
            boolean ordinarySearchLimit = status == Status.LIMIT_REACHED && searches >= searchLimit
                    && verifications < policy.maxVerificationCalls();
            if (ports.broadenSearch() == null || recognition == Recognition.UNAVAILABLE
                    || !formal.isEmpty() || !candidates.isEmpty() || broadenSearchCalls != 0
                    || !(status == Status.NO_RESULTS || ordinarySearchLimit)) return finish(status);
            stage = Stage.BROADEN_SCOPE;
            var term = BroadenScope.query(query);
            if (term.isEmpty() || !searched.add(term.get())) {
                trace.add(new Trace(stage, query, 0, "擴大範圍查詢過長或已搜尋，未額外送出。"));
                return finish(status);
            }
            try {
                // Independent extra allowance: do not increase the normal search or AI limits.
                broadenSearchCalls++;
                searches++;
                List<SearchResult> raw = call(() -> ports.broadenSearch().search(term.get(), 50));
                extensions = BroadenScope.collect(raw, limit);
                trace.add(new Trace(stage, term.get(), 0, "真人影集補救無已驗證結果，額外搜尋一次；整理 "
                        + extensions.size() + " 筆延伸結果（不在收錄範圍、未經作品驗證），未列入正式結果。"));
            } catch (FallbackCalls.Stopped stopped) {
                trace.add(new Trace(stage, term.get(), 0, message(stopped.status)));
                return finish(stopped.status);
            }
            return finish(status);
        }

        List<SearchResult> lookup(Stage next, String term) {
            return lookup(next, term, null);
        }

        List<SearchResult> lookup(Stage next, String term, Long expectedTvId) {
            stage = next;
            String normalized = processor.normalize(term);
            if (normalized.isBlank() || normalized.length() > FallbackPolicy.MAX_QUERY_CHARS
                    || !searched.add(normalized)) {
                trace.add(new Trace(stage, normalized, 0, "查詢空白、過長或已搜尋過，未再次送出。"));
                return List.of();
            }
            if (searches >= searchLimit) throw new FallbackCalls.Stopped(Status.LIMIT_REACHED);
            searches++; // Failed requests also consume the budget.
            List<SearchResult> raw = call(() -> ports.search().search(normalized, 50));
            List<SearchResult> accepted = new ArrayList<>();
            Set<String> seenUrls = new HashSet<>();
            int invalidUrl = 0, wrongCategory = 0, outOfScope = 0, duplicate = 0, lowScore = 0, unverified = 0;
            for (SearchResult row : raw.stream().limit(50).toList()) {
                if (row == null || !safeUrl(row.url())) { invalidUrl++; continue; }
                if (request.category() != null && request.category() != row.category()) { wrongCategory++; continue; }
                var decision = scope.evaluate(row);
                if (decision.action() == ScopeFilter.Action.EXCLUDE) {
                    outOfScope++;
                    trace.add(new Trace(stage, normalized, 0, decision.reason().message()));
                    continue;
                }
                if (!seenUrls.add(ResultMerger.canonicalUrl(row.url()))) { duplicate++; continue; }
                if (ranking.score(row) < policy.minimumScore()) { lowScore++; continue; }
                if (verifications >= policy.maxVerificationCalls()) throw new FallbackCalls.Stopped(Status.LIMIT_REACHED);
                verifications++;
                var context = new VerificationQuery(query, normalized, next, expectedTvId);
                if (call(() -> ports.verifyResult().test(context, row))) accepted.add(row);
                else unverified++;
            }
            trace.add(new Trace(stage, normalized, accepted.size(), "已用「" + normalized + "」搜尋；檢查 "
                    + Math.min(50, raw.size()) + " 筆：無效網址 " + invalidUrl + "、分類不符 " + wrongCategory
                    + "、範圍排除 " + outOfScope + "、重複 " + duplicate + "、低於分數門檻 " + lowScore
                    + "、身分／相關性未通過 " + unverified + "、通過 " + accepted.size() + "。"));
            return accepted;
        }

        void addActorPages(long tvId, List<SearchResult> pages) {
            actorGroups.computeIfAbsent(tvId, ignored -> new ArrayList<>()).addAll(pages);
            formal.addAll(pages);
        }

        boolean enough() {
            return merger.deduplicate(formal).size() >= Math.min(limit, policy.requiredResults());
        }

        <T> T call(Callable<T> action) {
            T value = FallbackCalls.invoke(action,
                    Math.min(policy.callTimeout().toNanos(), deadline - System.nanoTime()));
            if (value == null) throw new FallbackCalls.Stopped(Status.PROVIDER_ERROR);
            return value;
        }

        Outcome finish(Status status) {
            String message = message(status) + (extensions.isEmpty() ? ""
                    : " 已另列延伸結果：不在收錄範圍、未經作品驗證。");
            trace.add(new Trace(Stage.DONE, query, merger.deduplicate(formal).size(), message));
            List<String> hints = status == Status.NO_RESULTS && extensions.isEmpty()
                    ? List.of("請試完整原文劇名、已知別名，或補充角色與劇情線索。") : List.of();
            return new Outcome(status, message, ActorResultOrder.arrange(formal, actorGroups.values(), limit), candidates, trace, hints,
                    searches, aiCalls, verifications, extensions, broadenSearchCalls);
        }
    }

    private List<String> terms(List<String> raw, int maximum) {
        var result = new LinkedHashSet<String>();
        for (String term : raw) {
            if (result.size() >= maximum) break;
            String normalized = processor.normalize(term);
            if (!normalized.isBlank() && normalized.length() <= FallbackPolicy.MAX_QUERY_CHARS) result.add(normalized);
        }
        return List.copyOf(result);
    }

    private List<ScoredSearchResult> rank(List<SearchResult> rows, int limit) {
        return ranking.rank(merger.deduplicate(rows), limit);
    }

    private static boolean safeUrl(String url) {
        if (url.matches("/demo/documents/[a-z0-9-]+")) return true;
        try {
            URI parsed = URI.create(url);
            return parsed.getHost() != null && parsed.getUserInfo() == null
                    && ("http".equalsIgnoreCase(parsed.getScheme()) || "https".equalsIgnoreCase(parsed.getScheme()));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String message(Status status) {
        return switch (status) {
            case RESULTS -> "已取得通過範圍與相關性驗證的結果。";
            case AI_CANDIDATES -> "已重新搜尋驗證 AI 候選；「可能是」與正式結果分開顯示。";
            case NO_RESULTS -> "完成補救後仍找不到已驗證的相關結果。";
            case AMBIGUOUS -> "查詢對應多個作品或演員，請先選擇；未自行猜測。";
            case EMPTY_QUERY -> "請輸入影集名稱或線索。";
            case QUERY_TOO_LONG -> "請使用 300 字以內的查詢。";
            case LIMIT_REACHED -> "已達本次搜尋或驗證次數上限，停止補救。";
            case PROVIDER_ERROR -> "搜尋或驗證服務無法使用，已停止補救且未重試。";
            case TIMEOUT -> "補救流程逾時，已停止等待且未重試。";
            case INTERRUPTED -> "補救流程已中斷。";
        };
    }
}
