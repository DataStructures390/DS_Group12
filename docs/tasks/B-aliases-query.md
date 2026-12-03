# 任務 B：多語影集別名、跨語言辨識、演員找影集

負責人：B（待填）。先讀 `CONTRIBUTING.md`、`docs/STATUS.md`、`docs/PROJECT_SPEC.md`、`docs/POPULAR_CATALOG.md`、`docs/CURATED_COLLECTION.md`。

目標：
1. 使用者輸入「絕命毒師」「브레이킹 배드」「ブレイキング・バッド」都能辨識成同一部 Breaking Bad，而且**熱門 500 部都要涵蓋**。目前熱門 500 部只存英文與原文名稱，所以「絕命毒師」在 popular 模式找不到。
   - 做法（2026-12-01 改）：**用程式從 TMDB 的翻譯資料自動匯入 500 部的各語言劇名**；人工查核改為「標準答案與補缺漏」，不再一部一部手動查到 30 部。
2. 使用者輸入演員名字（例如「郁方」「Bryan Cranston」），列出他真正參演過的真人影集。

B 不需要任何金鑰：演員資料由 A 提供的 `PersonCreditsSource` 介面取得，開發時用它的假實作。

## 已和 B 確認的規則（2026-12-01，A 記錄）

1. **一致率的範圍**：TMDB 翻譯與人工查核的一致率，只比對**在本機熱門 500 部資料庫內**的影集。報告要寫明實際比對的部數，以及各語言的比對筆數。
2. **語言對應**：人工查核的 `zh-Hant` 對 TMDB 的 `zh-TW`，`zh-Hans` 對 `zh-CN`。只和 `zh-HK` 相同的另外列出，**不算一致**。
3. **演員作品排序**：演出集數（`episodeCount`）2 集以下算**客串**；主演排在客串前面，同一組內再依首播年份由新到舊排列。

A 提供的資料來源（分支 `A/tmdb-translations`、`A/tmdb-person-source`）：

- `TmdbClient.tvTranslations(tvId)`、`tvAlternativeTitles(tvId)`；假資料 `TmdbFixtureClient`（TV ID 900001–900003：一部缺 zh-TW、兩部共用一個 zh-CN 譯名）。
- `PersonCreditsSource.searchPerson(名字)`：每位候選有 TMDB person ID、名字、also_known_as、知名部門、熱門度，最多 3 位。
- `PersonCreditsSource.tvCredits(personId)`：每部參演影集有 TMDB TV ID、劇名、原名、類型 ID、首播日期、角色名、`episodeCount`。同一部劇多個角色時合併成一筆（角色名以「 / 」連接，集數取較大值）。
- 假資料 `FixturePersonCreditsSource`（person ID 800001–800004）：800001 有主演、客串 1 集、2 集（客串上限邊界）、動畫與實境作品；800002 與 800003 同名；800004 只演電影，`tvCredits` 為空。

---

## 第 0 階段（不寫程式，可立即開始）

- 安裝 JDK 17 以上與 Git，clone repo，跑 `.\mvnw.cmd clean verify` 與 curated 模式 demo。
- 在 `docs/aliases/series-research.md` 開始查核別名（見下方格式）。

---

## 第 1 階段：TMDB 翻譯自動匯入（分支 `B/tmdb-translations-import`，等 A 的 `A/tmdb-translations` 合併後開始）

1. 擴充 `PopularCatalogImporter`／`PopularCatalogImportCommand`：對熱門資料庫裡每一部影集，用 A 提供的 `tvTranslations` 與 `tvAlternativeTitles` 取得各語言劇名，存進別名表。
   - 至少涵蓋：zh-TW、zh-HK、zh-CN、ja、ko、en；其他語言有就一起存。
   - 每筆記錄來源為「TMDB 翻譯」或「TMDB 其他名稱」、語言／地區、取得時間；和人工查核（`VERIFIED`）的別名分開標示，人工查核優先。
   - 沿用熱門匯入的續跑、交易與 6 個月期限規則；空白、重複的名稱略過。
   - 同一個名稱對到多部影集時，照現有規則列出所有候選。
2. 測試全部用 A 提供的假資料，不連網路。
3. 真正的匯入由有自己 TMDB 金鑰、並自己同意 TMDB 條款的人在本機執行（B 或 A），資料庫檔不提交、不互傳。

**驗收**：匯入後 popular 模式搜尋「絕命毒師」「브레이킹 배드」「ブレイキング・バッド」以及任選 5 部其他熱門劇的台灣譯名都找得到；所有測試不連網路。

## 第 1 階段：涵蓋率與準確度檢查程式（分支 `B/alias-coverage`）

1. 寫一個指令（例如 `alias-coverage`），讀本機熱門資料庫，輸出：
   - 每部影集有哪些語言的劇名、缺哪些（特別是 zh-TW、ja、ko）。
   - 整體涵蓋率：有 zh-TW 名稱的比例、有 ja 的比例、有 ko 的比例。
   - 同一名稱對到多部影集的清單（同名風險）。
2. 準確度：拿人工查核的別名（下一節）和 TMDB 翻譯比對，算出各語言的一致率，列出不一致的項目。
3. 詳細清單輸出到本機（不提交）；摘要寫進 `docs/aliases/coverage.md`。

**驗收**：摘要表的數字可以用指令重現；一致率與缺漏清單交給 D 寫進報告。

## 第 1 階段：人工查核（標準答案與補缺漏，分支 `B/alias-data`）

人工查核的目的改為兩個：**當標準答案**（檢查 TMDB 翻譯準不準）與**補 TMDB 的缺漏**（特別是台灣譯名）。不需要再擴充到 30 部。

1. 已經查好的影集（目前約 22 部）保留，當作標準答案。
2. 依涵蓋率檢查程式的缺漏清單，優先補「熱門但缺台灣譯名」的影集；每筆都要附來源網址與查核日期（Wikipedia 各語言版、官方串流平台作品頁、官方宣傳）。
3. 查不到就寫「待確認」；不要用機器翻譯；不同地區譯名不同就都列出。
4. 同名或翻拍作品（例如美版與英版 The Office）要列出所有 TMDB TV ID，標「同名風險」。

資料檔：`src/main/resources/data/aliases/popular-aliases.json`（程式讀取）與 `docs/aliases/series-research.md`（人看的查核紀錄）。

```json
{ "tmdbTvId": 1396, "language": "zh-Hant", "alias": "絕命毒師",
  "source": "https://zh.wikipedia.org/wiki/...", "checkedAt": "2026-12-03", "status": "VERIFIED" }
```

**驗收**：每部都有 TMDB TV ID；每個有填的別名都有來源與日期；缺漏誠實標記；補缺漏的項目在涵蓋率報告中看得到改善。

## 第 1 階段：別名接進搜尋（分支 `B/alias-search`）

1. 在新資料夾 `alias/` 寫載入器：讀 `popular-aliases.json`，用 TMDB TV ID 對應到熱門資料庫中的影集；格式錯誤、缺來源的資料要拒絕並說明原因。
2. 修改 `PopularSearchProvider`（及 `VerifiedSeriesResolver`，如需要）：查詢先比對別名，再找到同一部影集。
3. 一個別名對到多部影集時，回傳所有候選並沿用現有的「同名影集說明」，不要自己挑一部。
4. `query/KeywordExpander`：辨識出影集後，把它的其他語言名稱加入查詢詞，讓網頁搜尋也能找到其他語言的文章（實際接進搜尋服務時開 Issue 給 A）。
5. 測試用假的小型資料庫與假別名檔，不需要真實 500 部資料。

**驗收**：popular 模式搜尋「絕命毒師」「브레이킹 배드」「ブレイキング・バッド」都找到 Breaking Bad；同名別名顯示多個候選；所有測試不連網路。

## 第 1 階段：演員找影集（分支 `B/actor-search`，等 A 的 `PersonCreditsSource` 合併後開始）

1. 在新資料夾 `person/` 寫 `ActorRecognizer`：用 `PersonCreditsSource.searchPerson` 判斷查詢是不是演員名字。
   - 只有名字明確對到演員時才當成演員查詢；同時像劇名又像人名時（例如劇名就是人名），劇名優先，演員結果放在另一區。
   - 同名的多位演員要全部列出讓使用者選，不能自己挑一位。
2. 用 `tvCredits` 取得參演作品，**只留真人劇情影集**：排除動畫、實境、談話、新聞、綜藝類型（用 TMDB 類型判斷，規則寫在程式常數與文件中）；客串一集的作品要能和主演作品區分或排在後面。
3. 輸出「○○ 演出的影集」清單（最多 10 部，依知名度或首播年份排序，排序規則寫清楚），每部附 TMDB TV ID，讓後面的流程用劇名繼續搜網頁。
4. 測試全部用 `FixturePersonCreditsSource` 假資料：一位演員、同名多位演員、只演過電影的演員、查不到的名字。
5. 中文演員名在 TMDB 不一定查得到（A 會實測並回報）；查不到時不要自己猜，交給 C 的補救流程。
6. 實際接進搜尋服務時開 Issue 給 A（`shared-change`）。

**驗收**：用假資料搜演員名字，列出正確的參演影集、沒有動畫或綜藝；同名演員顯示多位候選；所有測試不連網路。A 用真實 TMDB 實測「Bryan Cranston」能列出 Breaking Bad。

---

## 必做：從排名前幾名的網頁找相關關鍵字（demo 第 4 階段，分支 `B/related-keywords`）

2026-12-03 新增：老師 12/17 demo 投影片第 4 階段「Derive relative keywords by top-ranked web sites」。詳見 `docs/DEMO_STAGES.md`。

1. 在 `query/` 新增 `RelatedKeywordDeriver`：輸入排名前 5–10 名結果的 `PageContent` 文字（A 的 `PageSource`／搜尋結果提供；沒有整頁文字時用摘要）。
2. 斷詞：英文用空白與標點；中文用 2–3 字的 n-gram（或其他不需外部服務的方法，寫清楚理由）；日文、韓文同理。
3. 用 HashMap 計算每個詞出現在幾個網頁（文件頻率）與總次數；扣除停用詞（清單放 `src/main/resources/data/stopwords/`，附來源）、查詢詞本身與該劇各語言劇名。
4. 用 PriorityQueue 取前 5–8 個，回傳詞與依據（出現在幾個網頁）。
5. 測試用假網頁文字（標「[假資料]」），不連網路。
6. 接進搜尋回應與介面時開 Issue 給 A（`shared-change`），介面顯示由 D 做。

**驗收（12/10 開 PR）**：假資料下輸出穩定、停用詞與劇名被排除、空輸入回傳空清單；報告段落說明演算法與限制（n-gram 會出現無意義片段）。

## 第 2 階段

- 和 D 一起建立 5 筆演員查詢測試案例（台、韓、美各至少一位），附預期影集與 TMDB 依據。
- 和 D 一起建立 15 筆跨語言測試案例（例如韓文查美劇、中文查日劇），附預期的 TMDB TV ID 與依據（P3-03）。
- 寫報告的「多語辨識與演員找影集」段落：資料來源（TMDB 翻譯＋人工查核）、資料結構（HashMap 別名 → 影集 ID、演員 → 作品清單）、同名處理、各語言涵蓋率、TMDB 翻譯與人工查核的一致率、限制（暱稱、錯字、500 部以外的劇交給補救流程與網頁搜尋）。
