# 任務 A：整合、外部服務（Tavily、Brave、Gemini、TMDB）、網頁搜尋

負責人：A（Allison，jl09dev）。先讀 `CONTRIBUTING.md`、`docs/STATUS.md` 與 `docs/PROJECT_SPEC.md`。

**第 0 階段（整合）必須最先完成並合併**，B、C、D 才能開始寫程式。
**Tavily、Brave、Gemini 與 TMDB 的金鑰只由 A 申請、只存在 A 的電腦。** 組員一律用假資料開發；真實服務的驗證由 A 在整合時進行。

---

## 第 0 階段：把分支鏈合併進 main（分支 `A/team-rules`）

1. 這個分支已經疊在最新的 `nightly/2026-11-29-url-canonical-tests` 上，並加入本規則與四份任務檔。
2. 在 GitHub 開 PR：`A/team-rules` → `main`，標題「A: 整合 11/3–11/29 功能分支並加入團隊規則」。
3. 等 Java CI 通過；本機 `.\mvnw.cmd clean verify` 再跑一次，記下測試數量。
4. 這個 PR 用 **Create a merge commit** 合併（保留 Codex／nightly 的 commit 歷史；之後的 PR 才用 Squash）。
5. 合併後到 PR #1–#11 各留言「已透過整合 PR 合併進 main」並關閉；舊分支先保留，期末後再刪。
6. 在群組通知 B、C、D：`git checkout main && git pull` 後開工。
7. 在 GitHub 開 Labels：`question`、`shared-change`、`bug`；把 B、C、D 的姓名與帳號填進 `CONTRIBUTING.md` 第 1 節。

**驗收**：`main` 的 README 顯示追劇雷達；`clean verify` 通過；B、C、D 都能從 `main` 開分支。

## 第 0 階段同時進行：課程規準（P0-03）

- 向老師／助教取得 2026 年的：期末評分規準、demo 日期與形式、報告與程式上傳期限、是否一定要有 Tree／BFS／HTML 解析、是否要和 LLM 比較、AI 工具揭露方式。
- 結果寫進 `docs/STATUS.md`，並通知 C（網站樹）與 D（報告、LLM 比較）。課程網站目前只有 2023 年版本，不能直接當成今年的規準。

---

## 第 0.5 階段：付費服務開通與基礎搭建（分支 `A/live-foundation`）

目標：在 A 的電腦上用真實 Brave 與 AI 跑通最小流程，確認可行後，C 再把補救流程做完整。

### 開通（A 本人操作，不經過 AI）
1. Brave Search API：讀最新條款與方案，確認可否顯示、混合、重新排序結果與快取限制，寫進 `docs/SOURCE_POLICY.md`；申請金鑰並在後台設定每月上限。
2. AI API：和全組確認使用哪一家與預算，申請金鑰並在後台設定每月花費上限。
3. 兩個金鑰只設在自己電腦的環境變數（名稱見 `.env.example`），不要貼進任何 AI 對話。

### 基礎搭建（可交給本機 Claude Code，只做到能小範圍測試）
1. `BraveHttpTransport`（實作現有 `BraveTransport`）與 `brave-live` 選項：金鑰從環境變數讀取、逾時、每次搜尋最多 1 個 Brave 請求、429／錯誤誠實回傳、不重試。
2. 新資料夾 `ai/`：`AiFallbackService` 的真實實作，每次搜尋最多 1 次 AI 請求，只要求回傳 1–3 個候選影集名稱或關鍵字（固定 JSON 格式），格式錯誤或逾時就回傳空清單。
3. 最小補救流程（之後由 C 的完整版取代）：**辨識不到影集時**呼叫 AI 一次，對每個候選用 Brave 重新搜尋，有結果的候選以「可能是：○○（AI 推測）」顯示；都沒有就誠實顯示找不到與建議。
4. 用量上限：每次啟動程式後 Brave 與 AI 各有呼叫次數上限（設定值，預設保守），超過就停用並顯示原因。
5. `.env.example` 加入變數名稱；全部用假的 transport／假 AI 寫測試，測試不連網路。

**驗收（A 在自己電腦實測並截圖）**：Breaking Bad 出現真實網頁結果且沒有呼叫 AI；「獄方」呼叫 AI 一次並顯示標示為 AI 推測的候選結果；「芒果」不會被水果網頁擋住而略過 AI；拔掉金鑰時誠實顯示未連接；`clean verify` 通過。

完成後在 `docs/STATUS.md` 記錄實測結果與花費，通知 C 在這個基礎上做完整補救流程。

---

## 第 0.5 階段（續）：加入 Tavily（老師要求，分支 `A/tavily-search`）

老師要求使用 Tavily API。Tavily 當**主要網頁搜尋來源**，Brave 保留為備用，用 `search.web.provider` 切換；不同時查兩家再合併（費用與複雜度加倍）。

1. 申請 Tavily 金鑰（免費方案每月 1,000 credits、不需信用卡；基本搜尋 1 credit／次），讀最新條款，確認可否顯示、重新排序與儲存結果，寫進 `docs/SOURCE_POLICY.md`。
2. `TavilyWebSearchClient`（實作 `WebSearchClient`）：`POST https://api.tavily.com/search`，金鑰讀 `TAVILY_API_KEY`（`Authorization: Bearer`），`search_depth=basic`、`max_results` 不超過 20、逾時、每次搜尋 1 個請求、不重試，共用 `CallBudget` 次數上限。
3. PTT、Dcard 等討論區用 `include_domains` 搭配 `include_domains_mode=prefer`（優先，不是只限），名單放設定檔。
4. 是否取用 `include_raw_content`（整頁文字）給關鍵字分數 K：先實測延遲與 credits，再決定預設值。
5. **不要用 Tavily 的 `answer`（AI 生成答案）**，也不要用 Tavily 的 `score` 取代我們的四因素排名（最多作為參考欄位）。
6. 新增 `tavily-live` 與 `tavily-fixture`（假資料，給組員開發用，格式比照 `brave-fixture.json`，網址用 `.example`）；`.env.example` 加 `TAVILY_API_KEY`。
7. 測試用假伺服器或假實作，不連網路。

**驗收**：`tavily-live` 搜尋 Breaking Bad 有真實結果；PTT／Dcard 優先設定生效；拔掉金鑰誠實顯示未連接；組員用 `tavily-fixture` 能跑。

**先問老師**：「加上 Tavily」是只用搜尋，還是也要用 Extract（抓網頁內文）、Map／Crawl（找子連結）做網站樹。答案寫進 `docs/STATUS.md` 並通知 C。

## 第 1 階段：TMDB 翻譯資料來源（給 B，分支 `A/tmdb-translations`，最優先）

熱門 500 部目前只存原名與英文名，所以「絕命毒師」這類譯名搜不到。改用 TMDB 自己的翻譯資料自動補齊，不再靠人工一部一部查。

1. 在 `TmdbClient` 加兩個方法（預設回傳空清單，`NoOpTmdbClient` 不用改）：
   - `tvTranslations(tvId)`：`GET /tv/{id}/translations`，回傳每個語言／地區（例如 zh-TW、zh-CN、zh-HK、ja-JP、ko-KR）的劇名。
   - `tvAlternativeTitles(tvId)`：`GET /tv/{id}/alternative_titles`，回傳各地區別名與類型。
2. `HttpTmdbClient` 實作：沿用現有金鑰、逾時與錯誤處理；空白劇名略過；不重試。
3. 提供假實作或假資料（3 部影集、含缺語言與同名的情況，標「[假資料]」），讓 B 不需要金鑰就能開發與測試。
4. 沿用 11/16 熱門匯入的 TMDB 使用條件與 6 個月保存期限；500 部 × 2 次約 1,000 個請求，遵守 TMDB 速率限制。

**這一項要盡早合併**，B 的翻譯匯入依賴它。

## 第 1 階段：演員作品資料來源（給 B，分支 `A/tmdb-person-source`）

B 要做「搜尋演員名字，列出他演過的影集」。TMDB 程式與金鑰在 A，所以由 A 先提供資料來源，B 再做辨識邏輯：

1. 新增介面 `PersonCreditsSource`（放 `sources/`）：`searchPerson(名字)` 回傳候選演員（TMDB person ID、名字、別名、知名作品）；`tvCredits(personId)` 回傳參演影集（TMDB TV ID、劇名、類型、首播年份）。
2. `TmdbPersonCreditsSource` 實作：TMDB 的 person 搜尋與 person TV credits；遵守 TMDB 標示與快取規定；每次搜尋的呼叫次數有上限。
3. 提供假實作 `FixturePersonCreditsSource`（3–5 位演員的假資料，標「[假資料]」），讓 B 不需要金鑰就能開發。
4. 實測：中文名（例如「郁方」）、韓文名、英文名能不能直接查到，結果寫進 `docs/STATUS.md` 給 B。

**這一項要盡早合併**（第 1 階段第一週內），B 的演員功能依賴它。

## 第 1 階段：網頁結果混入各模式（P2-05，分支 `A/merge-web-results`）

- 目前只有 demo 模式在本地沒結果時才查網頁。改成 curated／popular 模式也能把網頁結果和本地結果一起去重、排名。
- 每筆結果保留來源標記（本地／網頁／AI 推測），介面上看得出來。
- 先用 `brave-fixture` 測試，再用 `brave-live` 實測。

**驗收**：popular 模式搜尋 Squid Game，同時出現影集資訊與網頁結果，同一網址只出現一次。

## 第 1 階段：PTT／Dcard 覆蓋實測（Tavily 與 Brave 比較）

- 依 `docs/SOURCE_POLICY.md` 的 20 筆實驗（5 部影集 × 4 種查詢），分別用 `tavily-live` 與 `brave-live` 查詢，記錄網域、相關性、延遲與用量，比較兩家。
- 只記錄搜尋 API 回傳的資料，不另外抓取網頁內容。結果交給 D 寫進報告。

---

## 第 3 階段：12/17 Demo 六階段（2026-12-03 新增，對照 `docs/DEMO_STAGES.md`）

### `A/page-source`（12/05 前合併，B、C 依賴）
1. 新增 `sources/PageSource`、`PageContent`、`FixturePageSource`（假資料檔 `fixtures/page-source-fixture.json`）、`TavilyPageSource`（Extract／Map）。
2. 設定 `search.page.provider=none|fixture|tavily-live`（預設 `none`）與 `search.page.tavily.max-credits`（預設 60）；超過上限停用並回傳原因，不重試。
3. 測試只用假實作與假伺服器，不連網路。

交付指引（`A/page-source` 分支，待合併）：見 [`../PAGE_SOURCE.md`](../PAGE_SOURCE.md)，含 fixture 網址、設定、失敗診斷、快取與保守 credits 預留。自動測試不呼叫真實 Tavily；live 報告延至 page-source、page-content-keywords、verify-same-title 都合併後再跑。

### `A/page-content-keywords`（第 1 階段，12/08 前）
1. Tavily 搜尋加 `include_raw_content`，把整頁文字放進結果（不另外抓網頁）。
2. K 分數改成：查詢關鍵字在標題、摘要、整頁文字中的出現次數乘上各自權重（權重寫成常數並在文件說明）；開啟整頁模式時所有 Tavily 頁使用同一公式，缺內文只將內文次數設 0；關閉時保留原算法。詳見 `docs/PAGE_CONTENT_KEYWORDS.md`。
3. 在自己電腦實測 10 個查詢的延遲與 credits，寫進 `docs/DEMO_STAGES.md`。

### 第 3 階段展示
- 回應加上 Tavily 原始名次欄位，讓介面能並列「原始順序」與「重排後順序」（介面由 D 做）。

## 第 2 階段：整合與展示

- 依 `CONTRIBUTING.md` 第 10 節審核並合併 B、C、D 的 PR。
- 把 C 的完整補救流程（`fallback/`）接進 `DefaultSearchService`，取代第 0.5 階段的最小流程；把 B 的別名辨識與演員辨識接進搜尋流程（若需要改共用檔案）。
- 用 D 的題庫在自己電腦跑一次真實服務評估（組員沒有金鑰），結果交給 D。
- 準備 demo 環境並跑完整流程：中文／日文／韓文查詢 → 辨識影集 → 演員名字列出參演影集 → 本地＋Tavily 網頁結果 → 分類切換 → 辨識不到時 AI 補救 → 「可能是」候選或誠實的找不到。
- 彙整四人的報告段落，最後檢查報告和程式一致。
