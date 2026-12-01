package com.group12.tvsearch.service;

import com.group12.tvsearch.ai.AiSuggester;
import com.group12.tvsearch.ai.AiSuggestionOutcome;
import com.group12.tvsearch.ai.NoOpAiSuggester;
import com.group12.tvsearch.ai.SeriesRecognizer;
import com.group12.tvsearch.model.AiCandidateResult;
import com.group12.tvsearch.model.ScoredSearchResult;
import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.model.WebSearchOutcome;
import java.util.ArrayList;
import com.group12.tvsearch.query.QueryProcessor;
import com.group12.tvsearch.ranking.RankingAlgorithm;
import com.group12.tvsearch.ranking.ResultMerger;
import com.group12.tvsearch.sources.WebSearchClient;
import com.group12.tvsearch.sources.LocalSearchProvider;
import com.group12.tvsearch.sources.CuratedSearchProvider;
import com.group12.tvsearch.sources.PopularSearchProvider;
import java.util.Optional;
import com.group12.tvsearch.model.ResultCategory;
import org.springframework.beans.factory.annotation.Autowired;
import java.util.List;
import org.springframework.stereotype.Service;

/** Local demonstration first; external NoOp behavior remains explicit. */
@Service
public class DefaultSearchService implements SearchService {
    /** Upper bound for returned results; also the candidate pool requested from web search. */
    static final int MAX_LIMIT = 50;
    /** Same bound as the search box (maxlength) and /api/series QUERY_TOO_LONG. */
    static final int MAX_QUERY_LENGTH = 300;
    private final WebSearchClient web;
    private final QueryProcessor processor;
    private final ResultMerger merger;
    private final RankingAlgorithm ranking;
    private final LocalSearchProvider local;
    private final Optional<CuratedSearchProvider> curated;
    private final Optional<PopularSearchProvider> popular;
    private final AiSuggester ai;
    private final SeriesRecognizer recognizer;
    /** Results kept per confirmed AI candidate; the formal list keeps the requested limit. */
    static final int MAX_AI_CANDIDATE_RESULTS = 3;

    public DefaultSearchService(WebSearchClient web, QueryProcessor processor,
                                ResultMerger merger, RankingAlgorithm ranking) {
        this(web, processor, merger, ranking, null, Optional.empty());
    }

    public DefaultSearchService(WebSearchClient web, QueryProcessor processor,
                                ResultMerger merger, RankingAlgorithm ranking,
                                LocalSearchProvider local) {
        this(web, processor, merger, ranking, local, Optional.empty());
    }

    public DefaultSearchService(WebSearchClient web, QueryProcessor processor,
                                ResultMerger merger, RankingAlgorithm ranking,
                                LocalSearchProvider local, Optional<CuratedSearchProvider> curated) {
        this(web, processor, merger, ranking, local, curated, Optional.empty());
    }

    public DefaultSearchService(WebSearchClient web, QueryProcessor processor,
                                ResultMerger merger, RankingAlgorithm ranking,
                                LocalSearchProvider local, Optional<CuratedSearchProvider> curated,
                                Optional<PopularSearchProvider> popular) {
        this(web, processor, merger, ranking, local, curated, popular,
            new NoOpAiSuggester(), query -> SeriesRecognizer.Recognition.UNAVAILABLE);
    }

    @Autowired
    public DefaultSearchService(WebSearchClient web, QueryProcessor processor,
                                ResultMerger merger, RankingAlgorithm ranking,
                                LocalSearchProvider local, Optional<CuratedSearchProvider> curated,
                                Optional<PopularSearchProvider> popular,
                                AiSuggester ai, SeriesRecognizer recognizer) {
        this.web = web;
        this.processor = processor;
        this.merger = merger;
        this.ranking = ranking;
        this.local = local;
        this.curated = curated;
        this.popular = popular;
        this.ai = ai;
        this.recognizer = recognizer;
    }

    @Override
    public SearchResponse search(String query, int limit) {
        return search(query, limit, null);
    }

    @Override
    public SearchResponse search(String query, int limit, ResultCategory category) {
        String normalized = processor.normalize(query);
        if (normalized.isBlank()) {
            return new SearchResponse(query, "EMPTY_QUERY", "請輸入影集名稱。", List.of());
        }
        if (query.length() > MAX_QUERY_LENGTH) {
            // Rejected before any index lookup or provider request is made.
            return new SearchResponse(query, "QUERY_TOO_LONG",
                    "請使用 " + MAX_QUERY_LENGTH + " 字以內的影集名稱或關鍵字。", List.of());
        }
        int boundedLimit = Math.max(1, Math.min(MAX_LIMIT, limit));
        if (popular.isPresent()) return popular.get().search(query, boundedLimit, category);
        if (curated.isPresent()) return curated.get().search(query, boundedLimit, category);
        List<SearchResult> localCandidates = local == null ? List.of() : local.search(normalized);
        if (!localCandidates.isEmpty()) {
            List<SearchResult> filtered = localCandidates.stream()
                    .filter(r -> category == null || r.category() == category).toList();
            return new SearchResponse(query, filtered.isEmpty() ? "NO_RESULTS" : "LOCAL_DEMO_RESULTS",
                    "本地虛構示範資料；不是即時網頁結果。來源與日期未評分，S/F 為 0。",
                    ranking.rank(merger.deduplicate(filtered), boundedLimit));
        }
        // Ask for the widest candidate pool so category filtering and URL de-duplication
        // happen before Top-K; the web client clamps this to its own per-request maximum.
        WebSearchOutcome primary = web.searchOutcome(normalized, MAX_LIMIT);
        Fallback fallback = aiFallback(query, normalized, primary, category);
        if (primary.failed()) {
            return new SearchResponse(query, "NO_LIVE_SEARCH", "沒有符合的本地文件；" + primary.problem(),
                    List.of(), fallback.candidates(), fallback.notice());
        }
        if (primary.results().isEmpty()) {
            return new SearchResponse(query, "NO_LIVE_SEARCH", "沒有符合的本地文件；" + web.emptyNotice(),
                    List.of(), fallback.candidates(), fallback.notice());
        }
        List<SearchResult> filtered = primary.results().stream()
                .filter(r -> category == null || r.category() == category).toList();
        return new SearchResponse(query, filtered.isEmpty() ? "NO_RESULTS" : "RESULTS_FROM_PROVIDER",
                web.resultNotice(), ranking.rank(merger.deduplicate(filtered), boundedLimit),
                fallback.candidates(), fallback.notice());
    }

    private record Fallback(List<AiCandidateResult> candidates, String notice) {
        static Fallback none(String notice) { return new Fallback(List.of(), notice); }
    }

    /**
     * Minimal fallback (to be replaced by C's full state machine): only when the series is not
     * recognized, ask the AI once for 1-3 candidates and re-search each one on the web. The
     * trigger ignores how many web results came back, so a query such as 芒果 that returns many
     * unrelated pages still reaches the AI. Candidates without web results are not shown.
     */
    private Fallback aiFallback(String query, String normalized, WebSearchOutcome primary,
                                ResultCategory category) {
        if (!ai.enabled()) return Fallback.none(null);
        if (category != null) return Fallback.none("AI 補救只在「全部」分類執行。");
        if (primary.failed()) return Fallback.none("網頁搜尋未連接，無法確認 AI 候選，略過 AI 補救。");
        SeriesRecognizer.Recognition recognition = recognizer.recognize(query);
        if (recognition == SeriesRecognizer.Recognition.RECOGNIZED) return Fallback.none(null);
        if (recognition == SeriesRecognizer.Recognition.UNAVAILABLE) {
            return Fallback.none("影集辨識未啟用或暫時無法使用（需開啟 TMDB），略過 AI 補救。");
        }
        AiSuggestionOutcome suggestion = ai.suggest(normalized);
        if (suggestion.problem() != null) return Fallback.none(suggestion.problem());
        if (suggestion.candidates().isEmpty()) return Fallback.none("辨識不到影集；AI 沒有提出可能的影集。");
        List<AiCandidateResult> confirmed = new ArrayList<>();
        String stopped = null;
        for (String candidate : suggestion.candidates()) {
            WebSearchOutcome outcome = web.searchOutcome(processor.normalize(candidate), MAX_LIMIT);
            if (outcome.failed()) {
                stopped = outcome.problem();
                break;
            }
            List<ScoredSearchResult> ranked = ranking.rank(merger.deduplicate(outcome.results()),
                    MAX_AI_CANDIDATE_RESULTS);
            if (!ranked.isEmpty()) confirmed.add(AiCandidateResult.of(candidate, ranked));
        }
        String notice = confirmed.isEmpty()
                ? "辨識不到影集；AI 推測的「" + String.join("」「", suggestion.candidates())
                    + "」重新搜尋後都沒有找到結果。"
                : "辨識不到影集，已請 AI 推測一次並用網頁搜尋重新確認；下方「可能是」不是正式結果。";
        if (stopped != null) notice += "（部分候選未能確認：" + stopped + "）";
        return new Fallback(confirmed, notice);
    }
}
