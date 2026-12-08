# 系統流程圖與循序圖（D 維護）

依 `main` `4e1d9b7` 的實際程式畫（2026-12-08）。類別名稱對照 [class-diagram.md](class-diagram.md)。

- 補救流程每一階段的細節（停止條件、演員作品多樣性）以 C 的 [report-sections.md](../fallback/report-sections.md) 為準，這裡只畫主幹。
- 圖用 Mermaid 寫，GitHub 會直接畫成圖；要放進報告或 Canva，可以在 GitHub 頁面截圖，或貼到 <https://mermaid.live> 匯出。

## 1. 一般搜尋流程（`GET /api/search`）

```mermaid
flowchart TD
    A[使用者輸入查詢] --> B[SearchController]
    B --> C[DefaultSearchService]
    C --> D[FallbackIntegration]
    D --> E{空白、超過 300 字<br/>或演員 ID 不合法？}
    E -- 是 --> E1[回傳錯誤訊息，不呼叫外部服務]
    E -- 否 --> F{快照快取<br/>同一查詢 300 秒內？}
    F -- 命中 --> R
    F -- 沒有 --> G[本地資料集搜尋<br/>Popular／Curated：MetadataSearchIndex<br/>本地示範：InvertedIndex]
    G --> H{本地資料認得<br/>這部影集？}
    H -- 否 --> I[演員辨識<br/>是演員就查參演影集]
    H -- 否 --> J{影集辨識<br/>同名多部？}
    J -- 是 --> J1[回傳 AMBIGUOUS<br/>列出候選讓使用者選]
    J -- 否 --> K
    H -- 是 --> K
    I --> K
    K[FallbackEngine 有界補救] --> K1[原查詢]
    K1 --> K2[已查核別名]
    K2 --> K3[演員參演作品]
    K3 --> K4[作品＋心得／影評]
    K4 --> K5[AI 建議候選<br/>每次搜尋最多 1 次]
    K1 & K2 & K3 & K4 & K5 --> W[WebSearchClient<br/>Tavily 或 Brave，經 CachedWebSearchClient]
    W --> S[ScopeFilter 範圍過濾<br/>排除電影、動畫、綜藝、實境]
    S --> V[ResultVerifier 作品身分驗證]
    V --> M[ResultMerger<br/>HashSet 網址去重]
    M --> P[RankingAlgorithm<br/>0.45K＋0.30M＋0.15S＋0.10F<br/>PriorityQueue 取前 K 筆]
    P --> O[OutOfScopeCollector<br/>被排除的網頁另列延伸結果]
    O --> R[回應：正式結果、AI 候選、演員、延伸結果、trace]
    R --> X[RelatedKeywordDeriver<br/>從前幾名網頁內文算相關關鍵字]
    X --> Y[JSON 回傳給網頁]
```

說明：

- 足夠的結果出現後，補救流程會提早結束，不一定每一階段都跑（見 C 的文件）。
- AI 只產生候選劇名，候選一樣要經過網頁搜尋、範圍過濾和作品驗證，通過的才以「可能是：○○（AI 推測）」顯示，和正式結果分開。
- 相關關鍵字只用已取得的網頁內文，不另外抓網頁。

## 2. 網站排名流程（`GET /api/site-ranking`，第 2 階段）

```mermaid
flowchart TD
    A[使用者按「網站排名」] --> B[SearchController.siteRanking]
    B --> C[SiteRankingService]
    C --> D{網站排名快取<br/>同一查詢？}
    D -- 命中 --> Z[回傳 3 個網站的樹]
    D -- 沒有 --> E[SearchService.search<br/>取最終排名前 3 筆]
    E --> F[SiteScorer：根網址去重]
    F --> G[SiteTreeBuilder BFS<br/>ArrayDeque 佇列＋HashSet 已造訪<br/>深度 2、每棵最多 20 頁]
    G --> H[PageSource<br/>content 取內文、childLinks 取子連結]
    H --> I[KeywordFrequency<br/>每頁算本頁分數<br/>取不到內文標 contentAvailable=false]
    I --> J[SiteScorer.score 後序走訪<br/>網站分數＝本頁＋0.5×子網頁小計]
    J --> K[依網站分數排序]
    K --> Z
```

## 3. 循序圖：一次一般搜尋

```mermaid
sequenceDiagram
    actor U as 使用者
    participant UI as 網頁 app.js
    participant SC as SearchController
    participant DS as DefaultSearchService
    participant FI as FallbackIntegration
    participant FE as FallbackEngine
    participant WS as WebSearchClient
    participant RA as RankingAlgorithm
    participant RK as RelatedKeywordDeriver

    U->>UI: 輸入查詢、按搜尋
    UI->>SC: GET /api/search?q=...&limit=10
    SC->>DS: search(q, limit, category, personId)
    DS->>FI: search(...)
    FI->>FI: 檢查快照快取
    FI->>FE: search(Request)
    loop 每個補救階段（足夠就停）
        FE->>WS: search(查詢詞)
        WS-->>FE: 候選網頁
        FE->>FE: ScopeFilter、驗證、ResultMerger 去重
    end
    FE->>RA: rank(candidates, k)
    RA-->>FE: 前 K 筆（PriorityQueue）
    FE-->>FI: Outcome（結果、AI 候選、trace）
    FI-->>DS: SearchResponse
    DS->>RK: relatedKeywords(q, 前幾名結果)
    RK-->>DS: 相關關鍵字
    DS-->>SC: SearchResponse
    SC-->>UI: JSON
    UI-->>U: 顯示結果、名次並列、相關關鍵字
```
