# 類別圖（D 維護）

依 `main` `4e1d9b7` 的實際程式畫（2026-12-08）。路徑都在 `src/main/java/com/group12/tvsearch/` 底下。

- 只畫搜尋流程的主要類別與它們真正持有的欄位／呼叫關係。匯入指令（`*Command`、`Popular*Importer`）、Brave／TMDB 的傳輸細節、Spring 設定類別（`*Configuration`）省略。
- 欄位型別照程式寫；方法只列跟流程有關的。
- 圖用 Mermaid 寫，GitHub 會直接畫成圖；要放進報告或 Canva 時，可以在 GitHub 頁面截圖，或貼到 <https://mermaid.live> 匯出 PNG／SVG。

## 1. 一般搜尋（`GET /api/search`）

```mermaid
classDiagram
    direction LR

    class SearchController {
        +search(q, limit, category, personId) SearchResponse
        +siteRanking(q) List~SiteRanking~
    }
    class SearchService {
        <<interface>>
        +search(query, limit, category, personId) SearchResponse
    }
    class DefaultSearchService {
        -FallbackIntegration integration
        -RelatedKeywordSource relatedKeywords
    }
    class FallbackIntegration {
        -WebSearchClient web
        -KeywordExpander aliases
        -AiSuggester ai
        -FallbackSearchCache~String,SearchResponse~ snapshots
        +search(query, limit, category, personId) SearchResponse
    }
    class FallbackEngine {
        -FallbackPolicy policy
        -FallbackPorts ports
        -ScopeFilter scope
        -RankingAlgorithm ranking
        -ResultMerger merger
        +search(Request) Outcome
    }
    class ScopeFilter {
        +evaluate(SearchResult) Decision
    }
    class ResultVerifier
    class OutOfScopeCollector

    class LocalSearchProvider {
        -InvertedIndex index
        -Map~String,LocalDocument~ documents
        +search(query) List~SearchResult~
    }
    class CuratedSearchProvider {
        -MetadataSearchIndex index
    }
    class PopularSearchProvider {
        -MetadataSearchIndex index
        -Map~String,Set~Series~~ aliases
    }
    class InvertedIndex {
        -Map~String,Set~String~~ postings
        -Map~String,Set~String~~ documentTerms
        +addDocument(id, text)
        +search(query) Set~String~
    }
    class MetadataSearchIndex {
        +search(query, limit, category) SearchResponse
    }

    class WebSearchClient {
        <<interface>>
        +search(normalizedQuery, limit) List~SearchResult~
    }
    class CachedWebSearchClient
    class TavilyWebSearchClient {
        -TavilyResultMapper mapper
    }
    class TavilyResultMapper
    class BraveWebSearchClient
    class NoOpWebSearchClient

    class KeywordExpander {
        <<interface>>
    }
    class AliasKeywordExpander
    class AiSuggester {
        <<interface>>
        +suggestQueries(normalizedQuery) List~String~
    }
    class GeminiAiSuggester
    class FixtureAiSuggester
    class NoOpAiSuggester

    class ResultMerger {
        +deduplicate(candidates) List~SearchResult~
        +canonicalUrl(url)$ String
    }
    class RankingAlgorithm {
        +score(SearchResult) double
        +rank(candidates, k) List~ScoredSearchResult~
    }
    class KeywordFrequency {
        +calculate(query, title, snippet, body)$ Calculation
    }

    class RelatedKeywordSource {
        <<interface>>
        +relatedKeywords(query, topResults) List~RelatedKeyword~
    }
    class RelatedKeywordDeriver {
        -AliasCatalog aliases
        -Set~String~ stopwords
    }
    class NoOpRelatedKeywordSource

    SearchController --> SearchService
    SearchService <|.. DefaultSearchService
    DefaultSearchService --> FallbackIntegration
    DefaultSearchService --> RelatedKeywordSource
    FallbackIntegration ..> FallbackEngine : 每次搜尋建立
    FallbackIntegration ..> ResultVerifier : 作品驗證
    FallbackIntegration ..> OutOfScopeCollector : 延伸結果
    FallbackIntegration --> LocalSearchProvider
    FallbackIntegration --> CuratedSearchProvider
    FallbackIntegration --> PopularSearchProvider
    FallbackIntegration --> WebSearchClient
    FallbackIntegration --> KeywordExpander
    FallbackIntegration --> AiSuggester
    FallbackEngine --> ScopeFilter
    FallbackEngine --> ResultMerger
    FallbackEngine --> RankingAlgorithm
    LocalSearchProvider --> InvertedIndex
    CuratedSearchProvider --> MetadataSearchIndex
    PopularSearchProvider --> MetadataSearchIndex
    WebSearchClient <|.. CachedWebSearchClient
    WebSearchClient <|.. TavilyWebSearchClient
    WebSearchClient <|.. BraveWebSearchClient
    WebSearchClient <|.. NoOpWebSearchClient
    CachedWebSearchClient --> WebSearchClient : 包住真正的來源
    KeywordExpander <|.. AliasKeywordExpander
    AiSuggester <|.. GeminiAiSuggester
    AiSuggester <|.. FixtureAiSuggester
    AiSuggester <|.. NoOpAiSuggester
    TavilyWebSearchClient --> TavilyResultMapper
    TavilyResultMapper ..> KeywordFrequency : 整頁 K
    RelatedKeywordSource <|.. RelatedKeywordDeriver
    RelatedKeywordSource <|.. NoOpRelatedKeywordSource
```

## 2. 網站排名（`GET /api/site-ranking`，第 2 階段）

```mermaid
classDiagram
    direction LR

    class SearchController
    class SiteRankingService {
        -SearchService search
        -SiteRankingSource source
        -FallbackSearchCache~String,List~SiteRanking~~ cache
        +rankSites(query) List~SiteRanking~
    }
    class SiteRankingSource {
        <<interface>>
        +rankSites(query, topResults) List~SiteRanking~
    }
    class SiteScorer {
        +MAX_ROOTS$ int = 3
        +CHILD_DECAY$ double = 0.5
        -SiteTreeBuilder builder
        +score(SiteNode) double
    }
    class NoOpSiteRankingSource
    class SiteTreeBuilder {
        -PageSource source
        +build(query, rootUrl) SiteNode
    }
    class PageSource {
        <<interface>>
        +content(url) Optional~PageContent~
        +childLinks(rootUrl, limit) List~String~
    }
    class TavilyPageSource
    class FixturePageSource
    class NoOpPageSource
    class KeywordFrequency {
        +calculate(query, title, snippet, body)$ Calculation
    }
    class SiteRanking {
        <<record>>
        rootUrl
        siteScore
        root
    }
    class SiteNode {
        <<record>>
        url
        title
        pageScore
        children
        contentAvailable
    }

    SearchController --> SiteRankingService
    SiteRankingService --> SearchService : 取前 3 名結果
    SiteRankingService --> SiteRankingSource
    SiteRankingSource <|.. SiteScorer
    SiteRankingSource <|.. NoOpSiteRankingSource
    SiteScorer --> SiteTreeBuilder
    SiteTreeBuilder --> PageSource
    SiteTreeBuilder ..> KeywordFrequency : 本頁分數
    PageSource <|.. TavilyPageSource
    PageSource <|.. FixturePageSource
    PageSource <|.. NoOpPageSource
    SiteScorer ..> SiteRanking : 產生
    SiteRanking --> SiteNode : root
    SiteNode --> SiteNode : children
```

## 3. 各資料結構在哪個類別

| 資料結構 | 類別與欄位 | 用途 |
| --- | --- | --- |
| `HashMap<String, Set<String>>` | `InvertedIndex.postings`、`documentTerms` | 詞 → 文件 ID 的倒排索引；文件 → 詞（刪除／更新用） |
| `HashSet<String>` | `ResultMerger.deduplicate` 內的 `seen` | 正規化網址去重 |
| `PriorityQueue<ScoredSearchResult>` | `RankingAlgorithm.rank` 內的 `heap` | 只保留分數最高的 K 筆 |
| `ArrayDeque`（佇列）＋`HashSet` | `SiteTreeBuilder.build` 內的 `queue`、`seen` | 網站樹的 BFS 與避免重複造訪 |
| 遞迴後序走訪 | `SiteScorer.score` | 先算完子網頁小計再加到父頁 |
| `HashMap`＋`PriorityQueue` | `RelatedKeywordDeriver` | 詞的網頁數統計、取前 8 個相關關鍵字 |
| `LinkedHashMap`（存取順序，超過容量移除最久沒用的） | `FallbackSearchCache`：`FallbackIntegration.snapshots`、`CachedWebSearchClient`、`SiteRankingService.cache`、`TavilyPageSource` | 同一查詢在設定秒數內（預設 300 秒）重搜不再呼叫外部服務 |

## 4. 和規格建議類別的對照

`docs/PROJECT_SPEC.md` §6 列了建議類別；實際程式的對應如下，名稱不同的照實際名稱寫。

| 規格建議 | 實際類別 |
| --- | --- |
| `Series`、`SeriesAlias`、`SearchResult` | `model/Series`、`model/SeriesAlias`、`model/SearchResult` |
| `InvertedIndex` | `indexing/InvertedIndex`（本地）、`indexing/MetadataSearchIndex`（SQLite 資料集） |
| `QueryProcessor`、`KeywordExpander` | `query/QueryProcessor`、`query/KeywordExpander`（實作 `alias/AliasKeywordExpander`） |
| `SeriesResolver` | `sources/VerifiedSeriesResolver`、`ai/SeriesRecognizer` |
| `WebSearchClient` | `sources/WebSearchClient`（Tavily／Brave／快取／NoOp 實作） |
| `TMDBClient` | `sources/TmdbClient`（`HttpTmdbClient`、`TmdbFixtureClient`、`NoOpTmdbClient`） |
| `SearchResultMerger` | `ranking/ResultMerger` |
| `RankingAlgorithm` | `ranking/RankingAlgorithm`＋`ranking/KeywordFrequency` |
| `AIFallbackService` | `service/AiFallbackService`、`ai/AiSuggester`，流程在 `fallback/FallbackEngine` |
| `SearchService`、`SearchController` | `service/SearchService`（`DefaultSearchService`）、`controller/SearchController` |
