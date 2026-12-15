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
import com.group12.tvsearch.query.KeywordExpander;
import com.group12.tvsearch.sources.NoOpWebSearchClient;
import org.springframework.beans.factory.annotation.Value;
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

/** Merge local and bounded web candidates; external NoOp behavior remains explicit. */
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
    private final KeywordExpander expander;
    private final int maxExtraQueries;
    private com.group12.tvsearch.ai.FallbackIntegration integration;
    private RelatedKeywordSource relatedKeywords = new NoOpRelatedKeywordSource();

    @Autowired
    void setRelatedKeywordSource(RelatedKeywordSource source) { this.relatedKeywords=source; }

    private SearchResponse withRelatedKeywords(SearchResponse response) {
        var top=response.results().stream().map(ScoredSearchResult::result).toList();
        return new SearchResponse(response.query(),response.status(),response.message(),response.results(),
            response.aiCandidates(),response.aiNotice(),response.trace(),response.actor(),response.diagnostics(),
            response.seriesCandidates(),relatedKeywords.relatedKeywords(response.query(),top),response.outOfScope(),response.characterHints());
    }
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
        // Legacy collection-only callers remain offline; Spring uses the full constructor below.
        this(curated.isPresent() || popular.isPresent() ? new NoOpWebSearchClient() : web,
            processor, merger, ranking, local, curated, popular,
            new NoOpAiSuggester(), query -> SeriesRecognizer.Recognition.UNAVAILABLE);
    }

    public DefaultSearchService(WebSearchClient web, QueryProcessor processor,
                                ResultMerger merger, RankingAlgorithm ranking,
                                LocalSearchProvider local, Optional<CuratedSearchProvider> curated,
                                Optional<PopularSearchProvider> popular,
                                AiSuggester ai, SeriesRecognizer recognizer) {
        this(web, processor, merger, ranking, local, curated, popular, ai, recognizer, q -> List.of(), 1);
    }

    public DefaultSearchService(WebSearchClient web, QueryProcessor processor,
                                ResultMerger merger, RankingAlgorithm ranking,
                                LocalSearchProvider local, Optional<CuratedSearchProvider> curated,
                                Optional<PopularSearchProvider> popular, AiSuggester ai, SeriesRecognizer recognizer,
                                KeywordExpander expander,
                                @Value("${search.web.max-extra-queries:1}") int maxExtraQueries) {
        if (maxExtraQueries < 0 || maxExtraQueries > 5)
            throw new IllegalArgumentException("額外搜尋次數必須介於 0 與 5。");
        this.web = web;
        this.processor = processor;
        this.merger = merger;
        this.ranking = ranking;
        this.local = local;
        this.curated = curated;
        this.popular = popular;
        this.ai = ai;
        this.recognizer = recognizer;
        this.expander = expander;
        this.maxExtraQueries = maxExtraQueries;
    }

    @Autowired
    public DefaultSearchService(WebSearchClient web, QueryProcessor processor,
            ResultMerger merger, RankingAlgorithm ranking, LocalSearchProvider local,
            Optional<CuratedSearchProvider> curated, Optional<PopularSearchProvider> popular,
            AiSuggester ai, SeriesRecognizer recognizer, KeywordExpander expander,
            @Value("${search.web.max-extra-queries:1}") int maxExtraQueries,
            com.group12.tvsearch.ai.FallbackIntegration integration) {
        this(web,processor,merger,ranking,local,curated,popular,ai,recognizer,expander,maxExtraQueries);
        this.integration=integration;
    }

    @Override
    public SearchResponse search(String query, int limit) {
        return search(query, limit, null);
    }

    @Override
    public SearchResponse search(String query, int limit, ResultCategory category) {
        return withRelatedKeywords(searchBase(query,limit,category));
    }

    private SearchResponse searchBase(String query, int limit, ResultCategory category) {
        if(integration!=null) return integration.search(query,limit,category,null);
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
        // Preserve the existing offline mode, including its statuses, notices and category behavior.
        if (web instanceof NoOpWebSearchClient && (popular.isPresent() || curated.isPresent())) {
            return popular.isPresent() ? popular.get().search(query, boundedLimit, category)
                : curated.get().search(query, boundedLimit, category);
        }
        SearchResponse collection = popular.isPresent() ? popular.get().search(query, MAX_LIMIT, null)
            : curated.isPresent() ? curated.get().search(query, MAX_LIMIT, null) : null;
        List<SearchResult> localCandidates = collection != null
            ? collection.results().stream().map(ScoredSearchResult::result).toList()
            : local == null ? List.of() : local.search(normalized);
        if (web instanceof NoOpWebSearchClient && !localCandidates.isEmpty()) {
            List<SearchResult> filtered = localCandidates.stream()
                    .filter(r -> category == null || r.category() == category).toList();
            return new SearchResponse(query, filtered.isEmpty() ? "NO_RESULTS" : "LOCAL_DEMO_RESULTS",
                    "本地虛構示範資料；不是即時網頁結果。來源與日期未評分，S/F 為 0。",
                    ranking.rank(merger.deduplicate(filtered), boundedLimit));
        }
        // Ask for the widest candidate pool so category filtering and URL de-duplication
        // happen before Top-K; the web client clamps this to its own per-request maximum.
        WebSearchOutcome primary = web.searchOutcome(normalized, MAX_LIMIT);
        List<SearchResult> combined = new ArrayList<>(localCandidates);
        combined.addAll(primary.results());
        String expansionProblem = null;
        if (!primary.failed() && !(web instanceof NoOpWebSearchClient) && maxExtraQueries > 0) {
            var seen = new java.util.HashSet<String>();
            seen.add(normalized);
            int extra = 0;
            for (String title : expander.expand(normalized)) {
                String expanded = processor.normalize(title);
                if (expanded.isBlank() || !seen.add(expanded)) continue;
                if (extra++ >= maxExtraQueries) break;
                WebSearchOutcome outcome = web.searchOutcome(expanded, MAX_LIMIT);
                if (outcome.failed()) {
                    expansionProblem = "額外搜尋失敗，已保留原查詢結果：" + outcome.problem();
                    break;
                }
                combined.addAll(outcome.results());
            }
        }
        Fallback fallback = aiFallback(query, normalized, primary, category);
        if (!combined.isEmpty()) {
            var filtered = combined.stream().filter(r -> category == null || r.category() == category).toList();
            var ranked = ranking.rank(merger.deduplicate(filtered), boundedLimit);
            String message = collection == null ? localCandidates.isEmpty() ? "" : "本地虛構示範資料；不是即時網頁結果。"
                : collection.message().replace("；尚未接上即時網頁搜尋。", "。");
            boolean hasWebResults = combined.size() > localCandidates.size();
            message += (message.isEmpty() ? "" : " ") + (primary.failed() ? primary.problem()
                : hasWebResults ? web.resultNotice() : web.emptyNotice());
            if (expansionProblem != null) message += " " + expansionProblem;
            String status = collection != null && "AMBIGUOUS_SERIES".equals(collection.status()) ? collection.status()
                : ranked.isEmpty() ? "NO_RESULTS" : hasWebResults ? "RESULTS_FROM_PROVIDER"
                : collection == null ? "LOCAL_DEMO_RESULTS" : collection.status();
            return new SearchResponse(query, status, message, ranked, fallback.candidates(), fallback.notice());
        }
        if (primary.failed()) {
            return new SearchResponse(query, "NO_LIVE_SEARCH", "沒有符合的本地文件；" + primary.problem(),
                    List.of(), fallback.candidates(), fallback.notice());
        }
        return new SearchResponse(query, "NO_LIVE_SEARCH", "沒有符合的本地文件；" + web.emptyNotice()
                    + (expansionProblem == null ? "" : " " + expansionProblem),
                    List.of(), fallback.candidates(), fallback.notice());
    }

    @Override public SearchResponse search(String query,int limit,ResultCategory category,Long personId) {
        return integration==null ? search(query,limit,category) : withRelatedKeywords(integration.search(query,limit,category,personId));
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
        if (recognition == SeriesRecognizer.Recognition.AMBIGUOUS)
            return Fallback.none("此名稱對應多個影集，請先確認作品；不執行 AI 補救。");
        if (recognition == SeriesRecognizer.Recognition.UNAVAILABLE) {
            return Fallback.none("影集辨識未啟用或暫時無法使用（需開啟 TMDB），略過 AI 補救。");
        }
        AiSuggestionOutcome suggestion = ai.suggest(normalized);
        if (suggestion.problem() != null) return Fallback.none(suggestion.problem());
        if (suggestion.candidates().isEmpty()) return Fallback.none("辨識不到影集；AI 沒有提出可能的影集。");
        List<AiCandidateResult> confirmed = new ArrayList<>();
        String stopped = null;
        for (String candidate : suggestion.candidates().stream().limit(3).toList()) {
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
