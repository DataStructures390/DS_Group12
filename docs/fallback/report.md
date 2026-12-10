# C 交付報告與報告段落

期末報告正文請見 [搜尋補救流程與網站樹排名](report-sections.md)（2026-12-05）；下方為按日期保留的交付與驗證紀錄。

## 2026-12-10：最後的擴大範圍階段（#88）

C 新增 BROADEN_SCOPE，真人影集補救無正式／已驗證 AI 結果時，使用原查詢加影視類型詞搜尋一次。
不增加 AI 呼叫；普通搜尋上限不改，另有最多一次搜尋額度，沿用單次與總逾時。結果僅以媒體類型標示，
不帶 score／seriesId，不列正式或 AI 候選，不增加評估分數。實作與 A 接線見 [broaden-scope.md](broaden-scope.md)。
基底 main cb26aa3，開工前 clean verify 783 筆通過；本次 806 筆全通過，新增 23 筆離線測試，0失敗／錯誤／略過。
只改 C 的 fallback／測試／文件，未使用真實服務。A 的 callback／公開API／快取與 D 分組呈現交接在
[#89](https://github.com/DataStructures390/DS_Group12/issues/89)；未接線前主網站不啟用額外搜尋，不假稱網站已驗收。

## 2026-12-05：接上 contentAvailable（#73 後續）

SiteScorer 改用公開 SiteNode 的五參數建構子，逐層傳入 contentAvailable，移除標題占位文字。
取不到／空白內文為 false 且本頁 0 分；有內文但關鍵字未命中仍為 true。標題保留來源值或空字串。
同步更新 C 的驗收斷言與既有 FixtureSiteRankingIntegrationTest 中仍依賴舊占位文字的斷言，
沒有修改 A 的正式程式。對齊後的 tavily-fixture／page fixture 已驗證完整三層樹及有效零分／取不到頁的差異。
基底 main 2ec7251；開工前與修改後 clean verify 均為 700 筆全通過，0 failures／errors／skipped。
修改前更新 C 斷言有 4 筆失敗，修正後通過；無真實 API 呼叫。下方早期「API 欄位待補／fixture 未對齊」
屬歷史狀態，以本段及 [site-tree.md](site-tree.md) 更新為準。

## 2026-12-04：必做網站樹（P2-07）

老師 12/17 demo 第 2 階段確認後，已在 C/site-tree 完成 SiteNode、SiteTreeBuilder、SiteScorer，
以及對接既有按需 API 的 Spring 註冊。根深度 0、Queue BFS 到深度 2、每棵最多 20 頁、HashSet 去重、
同 host、搜尋前 3 筆，缺內文固定 0 並標示。每頁直接呼叫 KeywordFrequency.calculate，
網站分數以後序走訪加總，子層乘 0.5。理由、複雜度、快取與 credits 上限見 [site-tree.md](site-tree.md)。
開工前完整測試 680 筆通過；最終 clean verify 695 筆通過（新增 15 筆），失敗／錯誤／略過皆為 0。
全部使用 fixture／.example，不呼叫真實 API；原有 A/B/C 測試仍通過。
另實際啟動離線網站並呼叫 /api/site-ranking：3 個搜尋根網址沒有對應 PageSource 內容，
均回傳 0 分與內文未取得標示；重搜輸出一致。完整三層樹由 fixture 單元及 MockMvc 端點測試驗證。
公開節點缺少 contentAvailable 欄位，已開 [#69](https://github.com/DataStructures390/DS_Group12/issues/69)；
目前在 API title 附明確的內文未取得狀態文字，未猜造頁名。真實服務成本／延遲及 D 的畫面仍待驗收。
下方早期 Tree/BFS 的「未實作／條件未確認」只保留作歷史，以本段為準。

## 2026-12-03：演員作品結果分散

依 A 回覆與 B 的作品排序，演員查詢在總搜尋最多 6 次的額度內，先查前 3 部已確認參演作品。
每部先選一筆已驗證且不重複的頁面，再依既有 45/30/15/10 分數補齊；主演／年份順序由 B 決定。
不足時只回傳實際查到的頁面，錯誤與額度用完仍保留先前已驗證結果。
本次只改 C 的 fallback 程式、測試與文件；[交接說明](actor-diversity.md) 列出 A 必須保留結果順序的整合修正。
開工前完整測試 545 筆通過；修改後 `clean verify` 556 筆通過，失敗／錯誤／略過均為 0。
新增 11 筆離線回歸測試。網站排序尚待 A 接入與實測，不能宣稱已完成網站驗收。
#48 的提示保持原樣，真實服務重跑結果待 A 回報。

### 限制：中文演員名查不到

TMDB 無法對上中文演員名（例如「郁方」）時，先接受資料涵蓋限制，不由 AI 猜測建立演員身分。
AI 推測的作品即使搜到並通過作品身分驗證，也不代表該演員有參演；一律列在「可能是：○○（AI 推測）」候選區。
沒有獨立的參演證據就維持「未確認參演」，不顯示「已確認參演」；沒有驗證結果的候選不顯示。
因此這類查詢的演員作品召回率仍受 TMDB 中文名／別名涵蓋影響，本次不宣稱已解決。

## 2026-12-02：#44 合併後追蹤

#19／#21／#23 與 A 的 #44 均已合併；下方 2026-12-01 的獨立模組紀錄保留作歷史證據。
本次 [實測分析](live-followup.md) 改善正式劇名提示並加入候選篩選計數，沒有放寬作品驗證。
最新本機完整測試 529 筆通過（原基準 525），新提示的真實效果仍待 A 重跑，不能預先宣稱改善。
演員結果分散策略在當時待 A/B 討論，現以 12/03 段落為準；[給 D 的 16 題子集](evaluation-subset.md) 同本次 PR 提供，待 D 確認。
本段的「最新」只指本次 C 變更，後續請以對應版本的測試紀錄為準。

## 2026-12-01 原始交付紀錄

日期：2026-12-01。基底：main `6f8b99c`。工具：Codex，協助實作、測試、文件與離線驗收。

## 完成範圍

| 任務 | 交付 | 狀態 |
| --- | --- | --- |
| P2-06 | ScopeFilter、標題／摘要規則、理由與 65 筆測試 | 獨立模組完成；網站接入待 A |
| P3-01 | 別名→演員→相關詞→AI 的有界狀態機、逐筆驗證、紀錄與錯誤處理 | 獨立模組完成；真實來源轉接待 A/B |
| P3-02 | 提示、格式／候選清理、重新搜尋、參演確認狀態 | 獨立模組完成；真實效果待 A 實測 |
| C/D 挑戰題 | 10 筆提案與紀錄欄位 | 待 D 確認、A 執行；NOT RUN |
| 第 2 階段報告 | 本文與設計、操作文件 | C 的段落完成，整合入期末報告由 D/A 處理 |
| P2-07 Tree/BFS | 未實作 | 條件未確認；等待老師規準，不宣稱完成 |

## 方法與限制（可供期末報告整合）

搜尋先由標題與摘要篩選明顯範圍外類型，保留／排除／待確認皆附理由。
保留討論文不等於已確認相關：每筆仍需獨立身分／相關性證據，不能因網域可信就當作正確。
狀態機依序使用原查詢、已查核別名、演員作品、相關詞，再於無法辨識影集時使用一次 AI。
每步都有設定上限與等待期限，過濾、驗證、網址去重後才計算是否足夠，並沿用既有四因素排名。
AI 不生成正式網址、不決定排名；候選必須重新搜尋、篩選與驗證，另列「可能是」。
演員作品保留 TV ID，同名不同 ID 不自行挑選；AI 演員候選沒有參演證據時顯示「未確認參演」。
這些措施限制錯誤傳播與請求數，但不證明搜尋品質已達標。摘要規則可能漏判、指代可能錯誤，
候選正確性與正式的 Precision@5 仍需 A/D 用真實來源與人工標註評估。

## 實際驗證

- 環境：macOS、Java 25.0.2，所有專案及離線展示以 Java 17 語法／編譯目標驗證。
- 開工前完整測試 289 筆通過；最終 `clean verify` 335 筆通過，失敗／錯誤／略過皆為 0。
- C 測試共 111 筆：ScopeFilter 65、AiSuggestions 15、FallbackEngine 31；其餘原有 224 筆仍通過。
- 覆蓋原查詢足夠、別名才足夠、演員最多 3 部、角色／作品歧義、已辨識不使用 AI、
  無關水果結果、AI 不存在／動畫候選、參演未確認／不符、查詢／網址去重、分類先於 Top-K、
  搜尋／驗證額度、錯誤不重試、逾時取消、中斷、並行請求隔離與輸出不可變。
- 修正兩個先由失敗測試確認的邊界：JSON 後接垃圾文字、無搜尋額度時仍呼叫 AI。
- 9 個離線展示以目前程式實際產生紀錄；不呼叫真實搜尋／AI，沒有假稱人工或網站驗收通過。

| 離線情境 | 實際狀態 | 搜尋／AI 次數 |
| --- | --- | --- |
| 原查詢足夠 | RESULTS | 1 / 0 |
| 別名才足夠 | RESULTS | 2 / 0 |
| 演員取前 3 部 | RESULTS | 4 / 0 |
| AI 候選驗證成功 | AI_CANDIDATES | 4 / 1 |
| 全部找不到 | NO_RESULTS | 3 / 1 |
| AI 動畫候選被排除 | NO_RESULTS | 4 / 1 |
| 演員 AI 候選未確認參演 | AI_CANDIDATES，另標未確認參演 | 4 / 1 |
| 搜尋服務錯誤 | PROVIDER_ERROR | 1 / 0 |
| 搜尋額度用完 | LIMIT_REACHED | 1 / 0 |

## 重現

在專案根目錄（macOS）執行：

```bash
./mvnw clean verify
./mvnw dependency:build-classpath -Dmdep.outputFile=target/runtime-classpath.txt -DincludeScope=runtime
java --class-path "target/classes:$(cat target/runtime-classpath.txt)" docs/fallback/FallbackDemo.java
java --class-path target/classes docs/fallback/ScopeFilterReview.java
```

輸出為 `target/fallback-acceptance.md`（9 個流程）及 `target/scope-filter-review.md`（8 個人工題）。
均為自寫假資料；target 是建置產物，clean 後須重新產生。
本次使用的暫存 Maven 快取操作見 [scope-filter.md](scope-filter.md)。

## 尚未完成的外部驗收

- A 確認正式設定、逐筆證據與 PersonCreditsSource 轉接、公開 API 欄位，接入 DefaultSearchService。
- A 在有金鑰的環境實測 Tavily／Gemini／TMDB，回報結果與實際費用。
- D 確認挑戰題、人工相關性與手機／鍵盤／補救顯示，取得真正網站截圖。
- 人工檢查表尚未由使用者簽核；沒有替使用者填寫判斷。
- 全程只修改 C 擁有的 fallback 程式、同目錄測試與 docs/fallback，沒有新增 Maven 相依套件。

詳細契約與轉接需求見 [design.md](design.md)，真實測試題提案見 [challenge-cases.md](challenge-cases.md)。
