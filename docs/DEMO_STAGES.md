# 12/17 Demo 六階段對照（Beat Google）

來源：老師課堂投影片「Project Demo on Dec. 17 — Beat Google」（A 於 2026-12-03 拍照記錄）。本文件是全組對照表，由 A 維護。

## 老師的六個階段與目前狀況（2026-12-03）

| 階段 | 老師要求 | 狀況 | 現在的程式 | 還差什麼 | 負責 |
| --- | --- | --- | --- | --- | --- |
| 1 | Rank web pages by keywords | 部分 | `RankingAlgorithm` 四因素 0.45K＋0.30M＋0.15S＋0.10F；K 只用標題與摘要 | K 改用整頁文字（Tavily `include_raw_content`），依關鍵字出現次數與權重計分 | A |
| 2 | Rank web sites by keywords | 未做 | 無 | 以搜尋結果網址為根建網站樹，BFS 取子網頁，後序走訪加總子網頁分數得到網站分數 | C（A 提供 `PageSource`） |
| 3 | Re-rank Google web sites by keywords | 完成 | Tavily（預設）／Brave 結果用四因素重新排名，`ResultMerger` 去重 | demo 時說明「以 Tavily 取代 Google 當原始排名」，並並列原始順序與重排後順序 | A（顯示：D） |
| 4 | Derive relative keywords by top-ranked web sites | 未做 | 只有 TMDB 別名延伸（`KeywordExpander`），不是從網頁內容算出 | 從前幾名網頁內文統計共同出現的詞，扣除停用詞與劇名，輸出「相關關鍵字」 | B |
| 5 | Webrize your search engine | 完成 | Spring Boot＋`static/` 網頁介面 | 無 | — |
| 6 | Mobilize your search engine | 部分 | 已有窄版排版 | 375px 實測、截圖、修正水平捲軸與按鈕大小 | D（D 無回應時改由 A 的 Codex） |

## 共用介面（A 先合併，B、C 才能開工）

分支 `A/page-source`：

```java
// sources/PageSource.java
public interface PageSource {
    /** 整頁文字；取不到回傳 Optional.empty()，不丟例外。 */
    Optional<PageContent> content(String url);
    /** 某網址底下的子網頁網址（同網域），最多 limit 個；取不到回傳空清單。 */
    List<String> childLinks(String rootUrl, int limit);
}
record PageContent(String url, String title, String text) {}
```

- 真實實作：`TavilyPageSource`（Extract 取內文、Map 取子連結），金鑰只在 A 的電腦。
- 假實作：`FixturePageSource`，讀 `src/main/resources/fixtures/page-source-fixture.json`，網址用 `.example`，內文標「[假資料]」，含：一個 3 層的小網站、一頁取不到、一頁沒有子連結。
- 設定：`search.page.provider=none|fixture|tavily-live`，預設 `none`；組員用 `fixture`。
- 搜尋結果的整頁文字（第 1、4 階段要用）也透過同一個 `PageContent` 傳遞，B 不需要自己呼叫 Tavily。

### 第 2／4 階段整合接口（A/integration-hooks）

```java
// service/：B／C 的類別只要實作並註冊為 Spring bean，NoOp 會自動退讓。
List<RelatedKeyword> RelatedKeywordSource.relatedKeywords(String query, List<SearchResult> topResults);
List<SiteRanking> SiteRankingSource.rankSites(String query, List<SearchResult> topResults);
// model/：pageCount 是出現於幾個不同網頁，不是同一頁的詞頻。
record RelatedKeyword(String term, int pageCount) {}
record SiteRanking(String rootUrl, double siteScore, SiteNode root) {}
record SiteNode(String url, String title, double pageScore, List<SiteNode> children) {}
```

**B 怎麼接**：在 B 的資料夾實作 `RelatedKeywordDeriver implements RelatedKeywordSource`，用 `@Component` 或 B 自己的 `@Bean` 註冊。每次 `SearchService.search`（含快照命中、分類／演員參數）完成後收到最終重排的唯讀結果，數量依搜尋 limit（最多 50）；由 B 選取前幾名，讀 `SearchResult.pageContent()` 的既有內文，缺內文略過。不呼叫 Extract／Map、不重新抓網頁。回傳的詞放在 `/api/search` 的 `relatedKeywords`；沒有 B bean 時固定為 `[]`。沒有相關詞不等於已找到替代影集。

**C 怎麼接**：在 `sitetree/` 實作 `SiteRankingSource` 並註冊 bean；注入現有唯一的 `PageSource`，不要自行 `new TavilyPageSource` 或另開額度。只在 `GET /api/site-ranking?q=...` 收到請求時建樹；傳入最終排名前 3 筆，C 負責根網址去重、BFS、深度 2／每棵最多 20 頁與後序加總。`pageScore` 是本頁分數，`siteScore` 是網站加總，A 不代算或改寫 C 的分數。共用 `search.page.tavily.max-credits` 的程序級上限與 PageSource 內文／子連結快取；同一 q 的完整排名另外沿用 `search.page.cache-seconds`（300 秒）及 `cache-capacity`（256），相同查詢的同時請求只建一次。失敗拋出時不快取、不自動重試；空白或超長 q 不呼叫來源。沒有 C bean 時回傳 `[]`，不宣稱網站樹已完成。

這次只交付接口與離線假實作驗證，不增加 D 的按鈕或實作 B／C 演算法。上方早期「尚無 API」的界線，在本接口 PR 合併後以本節為準；NoOp 空清單仍不是演算法交付。普通搜尋永遠不呼叫 `SiteRankingSource`。

## Tavily 用量上限

免費方案每月 1,000 credits。官方計價（2026-12-03 查 docs.tavily.com）：Search basic 1 credit／次；Extract basic 每 5 個成功網址 1 credit；Map 每 10 個成功頁面 1 credit。

| 用途 | 上限 | 預估 |
| --- | --- | --- |
| 一般搜尋（含整頁文字） | 每次搜尋 1 個 Search 請求 | 1 credit |
| 網站樹 | 只對前 3 名結果建樹；深度 2、每棵樹最多 20 頁 | 每棵約 2（Map）＋4（Extract）＝6 credits，每次搜尋最多約 18 |
| 程式啟動後總上限 | `search.page.tavily.max-credits`，預設 60 | 超過就停用網站樹並在介面說明 |

網站樹結果要快取（沿用 `CachedWebSearchClient` 的作法），同一查詢重搜不再扣 credits。網站樹預設**只在使用者按「網站排名」時才建**，不是每次搜尋都建。

## 時程（demo 12/17 週四）

| 日期 | 要完成 | 負責 |
| --- | --- | --- |
| 12/05（五） | `A/page-source` 合併（介面＋假資料＋設定）；STATUS 與任務檔更新 | A |
| 12/08（一） | 第 1 階段整頁文字 K 分數合併；Tavily 真實實測 credits 與延遲 | A |
| 12/10（三） | B 第 4 階段、C 第 2 階段開 PR（全部用假資料測試） | B、C |
| 12/11（四） | D 手機版 PR、45 題題庫 | D |
| 12/12（五） | A 接進搜尋流程並用真實服務實測 | A |
| 12/14（日） | 用題庫跑真實評估，結果交 D | A、D |
| 12/16（三） | 全組彩排，確認 demo 查詢與備案 | 全組 |
| 12/17（四） | Demo | 全組 |

## Demo 時每一階段要展示什麼

1. 搜尋 Breaking Bad，點分數說明，看得到 K 是由整頁關鍵字次數算出來的。
2. 按「網站排名」，看得到網站樹（根網址、子網頁、各自分數、加總）。
3. 同一查詢並列「Tavily 原始順序」與「我們重排後順序」。
4. 結果上方顯示「相關關鍵字」，點一個會再搜尋。
5. 用電腦瀏覽器操作。
6. 用手機（或瀏覽器手機模式 375px）操作同一流程。

## 第 1／3 階段程式交接（A/page-content-keywords，待 PR 合併）

整頁 K 常數、回退行為、originalRank／originalQuery 與 API 次數證據見 [PAGE_CONTENT_KEYWORDS.md](PAGE_CONTENT_KEYWORDS.md)。本分支完成離線驗證；真實延遲／credits 尚未測，依 A 最新順序延至三項 PR 合併後統一執行，不提前填測值。


## Demo 腳本草稿（以已合併 #64／#65 為基準）

本節取代上方早期「待合併」的第 1／3 階段說明；是操作草稿，沒有在本次呼叫真實服務或補寫實測數字。第 1 階段整頁 K 與第 3 階段原始名次欄位已存在；網站樹、相關關鍵字、手機驗收仍依下表等待負責人的 PR。不把規劃中的按鈕或 API 當成已完成。

### 共用啟動參數（先用離線假資料彩排）

在 repo 根目錄的 PowerShell 執行；JDK 17 以上。資料庫放 repo 外。此組參數明確關閉 TMDB 與 AI，網頁／PageSource 都使用 fixture，即使電腦已有金鑰也不呼叫真實服務。

```powershell
New-Item -ItemType Directory -Force "$env:USERPROFILE\tvsearch-data" | Out-Null
$env:SEARCH_COLLECTION = 'curated'
$env:CURATED_DATABASE = "$env:USERPROFILE\tvsearch-data\demo-curated.sqlite"
$env:LOCAL_DEMO_ENABLED = 'false'
$env:WEB_SEARCH_PROVIDER = 'tavily-fixture'
$env:TAVILY_INCLUDE_RAW_CONTENT = 'true'
$env:PAGE_SOURCE_PROVIDER = 'fixture'
$env:TMDB_ENABLED = 'false'
$env:AI_PROVIDER = 'none'
.\mvnw.cmd spring-boot:run
```

開 `http://localhost:8080`，另開瀏覽器開發者工具的 Network → `/api/search` → Preview。以下六步的「共用參數」均包含 `TAVILY_INCLUDE_RAW_CONTENT=true`。API 是既有回應，不需另外下載網頁；完整內文 `pageContent` 不會序列化給瀏覽器。

若日後 A 另行授權真實 demo，才將 `WEB_SEARCH_PROVIDER=tavily-live`、`SEARCH_COLLECTION=popular`、`POPULAR_DATABASE` 指到 repo 外既有且有效的熱門資料庫、`TMDB_ENABLED=true`；需要 AI 補救才將 `AI_PROVIDER=gemini`。沿用程序環境中的金鑰，不貼值。保留 `TAVILY_INCLUDE_RAW_CONTENT=true`，`PAGE_SOURCE_PROVIDER=none` 直到 C／B 的整合 PR 完成。真實輸出會變動，不能承諾下列假資料頁或固定順序也存在於 live。

### 六階段逐步操作

| 階段 | 查詢／操作 | 啟動參數 | 畫面要指給老師看的內容 | 已存在的 API 欄位／目前界線 |
| --- | --- | --- | --- | --- |
| 1：以關鍵字排網頁 | 輸入 `Breaking Bad`；展開結果的分數說明，Network 看 `/api/search?q=Breaking%20Bad&limit=50` | 共用參數 | 指出本地與標 `[假資料]` 的 Tavily 頁面，找 Tavily 頁的 K／M／S／F；計數細節目前須看 API，未做逐欄 UI | `results[].result.keywordEvidence` 的 `titleMatches`／`snippetMatches`／`bodyMatches`／`weightedTotal`；`keywordRelevance` 是 K，`results[].score` 是總分。K=0.75×coverage＋0.25×100×(1−exp(−W/20))，W=5×標題＋3×摘要＋內文；缺內文算 0，不回舊公式。詳見 [公式文件](PAGE_CONTENT_KEYWORDS.md) |
| 2：以關鍵字排網站 — **等 C／B 的 PR**（C 建網站樹，B 後續關鍵字共用頁面） | 保留 `Breaking Bad`；本階段只交代待整合，不操作不存在的「網站排名」按鈕 | 共用參數，`PAGE_SOURCE_PROVIDER=fixture` | 說明現在只有 PageSource 基礎；可指 [PageSource 文件](PAGE_SOURCE.md) 的 `https://drama.example/` 三層假網站、無子連結頁及取不到頁。網址是假資料，不在瀏覽器導航或爬取 | 只有 Java `PageSource.content`／`childLinks` 與 `PageContent(url,title,text)`，尚無公開網站樹／網站加總排名 API；本次不虛構欄位 |
| 3：重排搜尋來源原始順序 | 同一個 `Breaking Bad` 回應，先依 `originalQuery` 分組，再比較 Tavily 原始名次與回傳陣列順序 | 共用參數 | 口頭說明「Tavily 代替 Google 提供原始候選，我們用四因素重排」；現有 UI 有分數，並排榜單尚未做，以 Network 示範 | `results[].result.originalRank` 是原始 results[] 的 1-based 名次；`originalQuery` 是該次來源查詢；`results[].score`／陣列順序是重排結果。本地名次為 null、去重後可能缺號；不同 originalQuery 的名次不可直接混成一張原始榜單 |
| 4：從前幾名網站推相關詞 — **等 C／B 的 PR**（B 相關關鍵字，C 網站樹） | 輸入 `絕命毒師`，目前只能展示既有別名／結果；不宣稱產生了網頁統計相關詞 | 共用參數 | 指結果與來源標示，區分「已核對別名延伸」和仍待做的「從內文統計相關關鍵字」；沒有可點的相關詞區塊可展示 | `trace[].stage`／`trace[].query` 可辨識實際走過的 `ALIASES` 等階段；`keywordEvidence` 是查詢命中次數，不是相關詞清單。沒有已合併的相關關鍵字 API 欄位 |
| 5：網站化 | 電腦瀏覽器搜尋 `Breaking Bad` → `絕命毒師` → `Squid Game`，切換「網友討論／影集資訊」等分類，重搜同一查詢 | 共用參數 | 展示搜尋框、分類、來源、可展開分數與流程說明；fixture 連結為 .example，不能當真實可開文章。重搜／分類可重用 5 分鐘快照 | `query`／`status`／`message`、`results[].result.source`／`url`／`category`、`trace[]`、`diagnostics.snapshotHit`／`webRequests`／`aiRequests`／`tmdbRequests`／`cacheHits`；命中快照時新增請求為 0 |
| 6：手機化 — **等 D** | 瀏覽器切換 375px，搜尋 `Breaking Bad`，操作分類及分數說明 | 共用參數 | 目前有窄版排版；實際檢查水平捲軸、按鈕大小、長標題與流程說明。手機驗收與修正仍等 D，不宣稱已全部通過 | 同 `/api/search` 欄位；沒有手機專用 API，也沒有本次新增的手機截圖或驗收數字 |

第 5 階段可另備兩組「已合併功能」說明；離線 fixture 沒有下列真實 metadata／AI 回應，不用空畫面假裝成功：

- 同名影集：真實環境可查 `Your Honor`。多部候選時 `status=AMBIGUOUS`，`message` 列出選擇文字，`seriesCandidates[]` 提供 `tvId`、`title`、`originalTitle`、`year`、`originCountry`、`firstAirDate`、`selectionQuery`；將回應列出的 `selectionQuery` 貼回搜尋框。不要預設現場必有 2018／2020 兩筆，依實際資料顯示；現有 UI 顯示訊息，沒有專用選單。`/api/series` 資訊面板仍是獨立保守辨識流程。
- 演員與補救：真實環境可查 `Bryan Cranston`，指 `actor.status`／`candidates`／`selectedPersonId`／`series` 與演出作品；查 `獄方`、`芒果` 時看 `trace` 與 `diagnostics.aiRequests`，有驗證成果才顯示 `aiCandidates[].label`／`results`，失敗就誠實顯示找不到。AI 上限每次搜尋 1 次，不能把候選文字當已驗證網址。純離線彩排以回歸測試證據說明，不承諾 fixture 提供演員或 AI。

### 服務掛掉時的備案

1. Tavily／TMDB／AI 不可用：停止應用，重套上方完整離線參數再啟動（`tavily-fixture`、`TMDB_ENABLED=false`、`AI_PROVIDER=none`、curated 資料庫、`PAGE_SOURCE_PROVIDER=fixture`）。只切 Tavily 不會順便關掉其他服務，所以必須一起設定；重啟亦清除記憶體快照。
2. 保持 `TAVILY_INCLUDE_RAW_CONTENT=true`，仍能用 Breaking Bad 示範 K 的標題／摘要／內文次數與原始名次。當場說明是假資料／.example，不當成真實檢索或真實服務驗收。
3. 網頁來源完全停用：`WEB_SEARCH_PROVIDER=none`、`PAGE_SOURCE_PROVIDER=none`，其餘沿用離線參數；展示 curated 本地結果與既有倒排索引，承認此時沒有 Tavily 重排／內文證據。
4. 額度／逾時／未連接訊息照實保留，不重試洗掉錯誤，不臨時提高上限。`/api/collection.message` 可看來源與現有用量說明，單次新增請求看 `/api/search.diagnostics`；不展示金鑰、整頁文字或服務原始回應。既有 live 報告只當歷史佐證，不當現場即時結果。
