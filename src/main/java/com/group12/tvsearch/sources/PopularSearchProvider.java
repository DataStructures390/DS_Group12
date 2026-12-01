package com.group12.tvsearch.sources;

import com.group12.tvsearch.alias.AliasCatalog;
import com.group12.tvsearch.indexing.MetadataSearchIndex;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.query.QueryProcessor;
import com.group12.tvsearch.ranking.RankingAlgorithm;
import com.group12.tvsearch.service.SearchResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Explicit offline collection; no imports or provider calls are triggered by application startup. */
@Component
@ConditionalOnProperty(name = "search.collection", havingValue = "popular")
public class PopularSearchProvider {
    private static final Logger LOG = LoggerFactory.getLogger(PopularSearchProvider.class);
    private final PopularCatalogStore store;
    private final MetadataSearchIndex index;
    private final List<String> examples;
    private final Map<String, Set<Series>> aliases = new HashMap<>();
    private final Map<Long, List<MetadataDocument>> documents = new HashMap<>();
    private final QueryProcessor processor = new QueryProcessor();
    private final RankingAlgorithm ranking = new RankingAlgorithm();
    private final int count;
    private final long aliasedCount;
    private final long tmdbTitledCount;

    @org.springframework.beans.factory.annotation.Autowired
    public PopularSearchProvider(@Value("${search.popular.database:data/tmdb-popular.sqlite}") String database)
            throws SQLException, IOException {
        this(new PopularCatalogStore(Path.of(database), 500, false, Clock.systemUTC()),
            AliasCatalog.fromClasspath());
    }

    public PopularSearchProvider(PopularCatalogStore store) throws SQLException {
        this(store, AliasCatalog.empty());
    }

    /**
     * Checked aliases stay in memory; the TMDB cache database is never modified by them. A name that
     * is both checked and from TMDB is one candidate; a name of several series keeps all of them.
     */
    public PopularSearchProvider(PopularCatalogStore store, AliasCatalog aliasCatalog) throws SQLException {
        this.store = store;
        var snapshot = store.snapshot();
        count = snapshot.series().size();
        if (count == 0) throw new SQLException("Catalog is empty; run the approved import first");
        index = new MetadataSearchIndex(store.repository);
        var identities = new HashMap<Long, Series>();
        snapshot.series().forEach(series -> {
            identities.put(series.id(), series);
            aliases.computeIfAbsent(processor.normalize(series.originalTitle()), ignored -> new HashSet<>()).add(series);
        });
        snapshot.aliases().forEach(entry -> aliases.computeIfAbsent(
            processor.normalize(entry.alias().title()), ignored -> new HashSet<>()).add(identities.get(entry.alias().seriesId())));
        snapshot.documents().forEach(document -> documents.computeIfAbsent(
            document.seriesId(), ignored -> new ArrayList<>()).add(document));
        aliasCatalog.rejected().forEach(rejection ->
            LOG.warn("別名檔第 {} 筆未採用：{}", rejection.position(), rejection.reason()));
        var localAliases = aliasCatalog.restrictedTo(identities.keySet()).aliases();
        localAliases.forEach(alias -> aliases.computeIfAbsent(
            processor.normalize(alias.title()), ignored -> new HashSet<>()).add(identities.get(alias.tmdbTvId())));
        aliasedCount = localAliases.stream().map(alias -> alias.tmdbTvId()).distinct().count();
        var tmdbTitles = PopularTranslationStore.load(store);
        tmdbTitles.forEach(title -> {
            var series = identities.get(title.seriesId());
            if (series != null) aliases.computeIfAbsent(
                processor.normalize(title.title()), ignored -> new HashSet<>()).add(series);
        });
        tmdbTitledCount = tmdbTitles.stream().map(PopularTranslationStore.Title::seriesId).distinct().count();
        examples = snapshot.series().stream().limit(3).map(Series::originalTitle).toList();
    }

    public int count() { return count; }
    public List<String> examples() { return examples; }
    public boolean fresh() {
        try { store.requireFresh(); return true; }
        catch (SQLException e) { return false; }
    }
    public Set<Series> candidates(String query) {
        return fresh() ? Set.copyOf(aliases.getOrDefault(processor.normalize(query), Set.of())) : Set.of();
    }
    public String description() {
        return "TMDB 熱門候選中已通過範圍檢查的 " + count
            + " 部影集基本資料；本地快取，只有影集資訊分類。其中 " + aliasedCount
            + " 部另有已查核的多語別名"
            + (tmdbTitledCount == 0 ? "" : "、" + tmdbTitledCount + " 部有 TMDB 提供的譯名")
            + "；尚未接上即時網頁搜尋。";
    }
    public SearchResponse search(String query, int limit, ResultCategory category) {
        if (!fresh()) return new SearchResponse(query, "CATALOG_EXPIRED",
                "影集資料快取已過期或無法讀取，請更新資料庫後重新啟動。", List.of());
        var named = candidates(query);
        if (!named.isEmpty()) return exactMatches(query, named, limit, category);
        var response = index.search(query, limit, category);
        var rows = response.results().stream().map(row -> {
            var s = row.result();
            return new ScoredSearchResult(new SearchResult(s.url(), s.title(), s.snippet(), "TMDB_CATALOG", s.category(),
                s.keywordRelevance(), s.seriesRelevance(), s.sourceRelevance(), s.freshness()), row.score());
        }).toList();
        if (rows.isEmpty()) {
            // Keep the index's own explanation for non-match statuses such as AMBIGUOUS_SERIES;
            // the catalog description does not tell the user why nothing was returned.
            return new SearchResponse(query, response.status(),
                "NO_RESULTS".equals(response.status()) ? description() : response.message(), rows);
        }
        return new SearchResponse(query, "TMDB_CATALOG_RESULTS", description(), rows);
    }

    /**
     * The whole query is a recorded name, so it fully covers the name fields: K and M are 100,
     * the same value the index gives an exact title. Several owners are all listed, never chosen.
     */
    private SearchResponse exactMatches(String query, Set<Series> named, int limit, ResultCategory category) {
        var found = new ArrayList<SearchResult>();
        for (var series : named) {
            for (var d : documents.getOrDefault(series.id(), List.of())) {
                if (category != null && d.category() != category) continue;
                found.add(new SearchResult(d.url(), d.title(), d.body(), "TMDB_CATALOG", d.category(), 100, 100, 0, 0));
            }
        }
        if (found.isEmpty()) return new SearchResponse(query, "NO_RESULTS", description(), List.of());
        var rows = ranking.rank(found, limit);
        if (named.size() == 1) return new SearchResponse(query, "TMDB_CATALOG_RESULTS", description(), rows);
        return new SearchResponse(query, "AMBIGUOUS_SERIES", "此名稱對應多個影集（共 " + named.size()
            + " 部），系統不會代為挑選；請用原名、製作國家與首播日期分辨。", rows);
    }
}
