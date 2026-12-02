# C 交付報告與報告段落

## 2026-12-02：#44 合併後追蹤

#19／#21／#23 與 A 的 #44 均已合併；下方 2026-12-01 的獨立模組紀錄保留作歷史證據。
本次 [實測分析](live-followup.md) 改善正式劇名提示並加入候選篩選計數，沒有放寬作品驗證。
最新本機完整測試 529 筆通過（原基準 525），新提示的真實效果仍待 A 重跑，不能預先宣稱改善。
演員結果分散策略待 A/B 討論；[給 D 的 16 題子集](evaluation-subset.md) 同本次 PR 提供，待 D 確認。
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
