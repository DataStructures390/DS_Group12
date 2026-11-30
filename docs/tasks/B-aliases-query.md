# 任務 B：多語影集別名、跨語言辨識、演員找影集

負責人：B（待填）。先讀 `CONTRIBUTING.md`、`docs/STATUS.md`、`docs/PROJECT_SPEC.md`、`docs/POPULAR_CATALOG.md`、`docs/CURATED_COLLECTION.md`。

目標：
1. 使用者輸入「絕命毒師」「브레이킹 배드」「ブレイキング・バッド」都能辨識成同一部 Breaking Bad。目前熱門 500 部只存英文與原文名稱，所以「絕命毒師」在 popular 模式找不到。
2. 使用者輸入演員名字（例如「郁方」「Bryan Cranston」），列出他真正參演過的真人影集。

B 不需要任何金鑰：演員資料由 A 提供的 `PersonCreditsSource` 介面取得，開發時用它的假實作。

---

## 第 0 階段（不寫程式，可立即開始）

- 安裝 JDK 17 以上與 Git，clone repo，跑 `.\mvnw.cmd clean verify` 與 curated 模式 demo。
- 在 `docs/aliases/series-research.md` 開始查核別名（見下方格式）。

---

## 第 1 階段：別名資料（分支 `B/alias-data`）

1. 從熱門 500 部中挑 **30 部**真人劇情影集，涵蓋至少 5 個製作國家（美、韓、日、台、英等）。（因為加了演員功能，從原本 50 部減為 30 部。）
2. 每部查核繁中（台灣）、簡中、英文、日文、韓文名稱。每個別名都要附來源網址與查核日期。
   - 可用來源：Wikipedia 各語言版的條目標題、官方串流平台作品頁、官方宣傳。
   - 查不到就留空並寫「待確認」；不要用機器翻譯；不同地區譯名不同就都列出。
3. 同名或翻拍作品（例如美版與英版 The Office）要列出所有 TMDB TV ID，標「同名風險」。
4. 先交 5 部請 A 確認格式，再完成其餘 25 部。

資料檔：`src/main/resources/data/aliases/popular-aliases.json`（程式讀取）與 `docs/aliases/series-research.md`（人看的查核紀錄）。

```json
{ "tmdbTvId": 1396, "language": "zh-Hant", "alias": "絕命毒師",
  "source": "https://zh.wikipedia.org/wiki/...", "checkedAt": "2026-12-03", "status": "VERIFIED" }
```

**驗收**：30 部都有 TMDB TV ID；每個有填的別名都有來源與日期；缺漏誠實標記。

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

## 第 2 階段

- 和 D 一起建立 5 筆演員查詢測試案例（台、韓、美各至少一位），附預期影集與 TMDB 依據。
- 和 D 一起建立 15 筆跨語言測試案例（例如韓文查美劇、中文查日劇），附預期的 TMDB TV ID 與依據（P3-03）。
- 寫報告的「多語辨識與演員找影集」段落：資料來源、資料結構（HashMap 別名 → 影集 ID、演員 → 作品清單）、同名處理、覆蓋率與限制。
