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
