# PageSource Tavily live 實測（2026-12-04）

## 範圍與版本

- A 授權：本輪 Tavily 最多 **20 credits**；3 個根頁各一次 `childLinks(root, 10)`，再對回傳連結中 5 個不同子網址各一次 `content(url)`。不重試、不追加根頁、不直接抓 Wikipedia。
- 分支：`A/page-source-live`，從已合併 #66 的 `main`（`eb25d7f`）建立；不包含尚待合併的 `A/integration-hooks`。
- 執行時間：2026-12-04 01:03:37 起，Asia/Taipei（UTC+08:00）；Java 21，編譯目標 Java 17。
- 使用既有 `PageSourceConfiguration` 的 `search.page.provider=tavily-live`、`search.page.tavily.max-credits=20`、15 秒逾時、300 秒快取、capacity 256。只建立 PageSource，不啟動搜尋、AI、TMDB 或其他服務。
- 測試 harness 與編譯產物放在 repo 外的作業系統暫存目錄，未加入版本控制。harness 委派既有 HttpClient，僅觀測 HTTP 狀態、results 數量與 usage.credits；不改變 request／response、API 端點、逾時或重試行為。金鑰僅在程序環境變數中使用，未輸出或寫入檔案。
- 3 個 Map 依下表順序執行。從各組實際 childLinks 回傳清單依序輪取，去重，取到 5 個無 query 的網址後停止；沒有為了改善結果挑選或補抓別的頁面。

## 逐次結果

下表 latency 是呼叫既有 Java PageSource 方法的端到端毫秒數；內文長度是 `PageContent.text().length()` 的 UTF-16 code units，不是 token 或位元組。`provider result pages` 為該次成功回應中的 results 數量，未保存內容。Map 的「成功」表示沒有 PageSource problem，Extract 則表示取得非空 PageContent。

| operation | URL | HTTP | success | returned child links | provider result pages | text UTF-16 length | latency ms | usage credits | problem |
|---|---|---:|---|---:|---:|---:|---:|---:|---|
| Map | https://en.wikipedia.org/wiki/Breaking_Bad | 200 | true | 9 | 10 | - | 6270 | 1 | none |
| Map | https://en.wikipedia.org/wiki/Stranger_Things | 200 | true | 9 | 10 | - | 4770 | 1 | none |
| Map | https://en.wikipedia.org/wiki/Dark_(TV_series) | 200 | true | 9 | 10 | - | 3221 | 1 | none |
| Extract | https://en.wikipedia.org/wiki/Mannix_season_4 | 200 | true | - | 1 | 4718 | 260 | 0 | none |
| Extract | https://en.wikipedia.org/wiki/Stranger_Things:_Halloween_Sounds_from_the_Upside_Down | 200 | true | - | 1 | 1575 | 240 | 0 | none |
| Extract | https://en.wikipedia.org/wiki/Category:Fiction_about_black_holes | 200 | true | - | 1 | 2529 | 2136 | 0 | none |
| Extract | https://en.wikipedia.org/wiki/Producers | 200 | true | - | 1 | 2039 | 250 | 0 | none |
| Extract | https://en.wikipedia.org/wiki/Category:Use_American_English_from_November_2025 | 200 | true | - | 1 | 13385 | 1317 | 1 | none |

- 共 **8 次 HTTP 請求、8 次 HTTP 200、0 次失敗、0 次重試**，取得 5／5 份非空內文。
- Map 原始回傳合計 30 頁；PageSource 正規化、同 host 篩選、去重與排除根網址後，回傳 27 個 childLinks（每個根頁 9 個）。limit 是上限，沒有為了補滿 10 個多送請求。
- 本輪沒有重複呼叫相同方法／網址，所以未用真實 API 再驗快取命中或併發；既有離線測試涵蓋這些行為。不把快取設定成已實測命中。

## Credits：分開記錄實際回報、官方計價與預留額度

官方文件於 2026-12-04 核對：[Credits & Pricing](https://docs.tavily.com/documentation/api-credits)、[Map](https://docs.tavily.com/documentation/api-reference/endpoint/map)、[Extract](https://docs.tavily.com/documentation/api-reference/endpoint/extract)。本輪 Map 不帶 instructions，Extract 為 basic。

| 項目 | 成功量 | 依官方計價換算 | API usage.credits 合計 | PageSource 保守預留 |
|---|---:|---:|---:|---:|
| Map | 30 個供應商回傳頁面 | 30 ÷ 10 = 3 credits | 3 | 3 |
| Extract basic | 5 個成功網址 | 5 ÷ 5 = 1 credit | 1 | 5 |
| 合計 | 8 次請求 | **4 credits** | **4 credits** | **8／20 credits** |

8 次回應均有 usage 回報。前四次單 URL Extract 各回報 0，第五次回報 1；不能把前四次的 0 當成免費。Map 必須以供應商 30 頁計價，不能使用前端過濾後的 27 個連結來低估費用。本輪 API 回報與官方計價換算一致；未另登入帳務後台核對月帳單，沒有把預留 8 說成實際消耗。指定 8 次已完成，因此停止；未用完的授權額度不繼續使用。

## 發現與待評估問題（本 PR 不修程式）

1. **Wikipedia 的同 host Map 並不保證劇集相關性或 HTML 父子關係。** Breaking Bad 的結果中選到 `/wiki/Mannix_season_4`、`/wiki/Producers`，Dark 的結果選到 `/wiki/Category:Fiction_about_black_holes`，Stranger Things 的第二筆選到維護分類頁。這些 URL 來自這輪實際回傳，不是另外搜尋／虛構；不能據此宣稱「同一影集的 10 個子頁」已完成驗收。`TavilyPageSource` 只做同 host、根頁排除與網址去重，沒有路徑／影集相關性過濾；C 建樹時必須評估導覽／分類頁與關聯範圍。若之後要改 Map 篩選或 PageSource 契約，另開修正 PR，本次不動。
2. **9／10 並非額外請求失敗。** 已觀測 API results 每次為 10、既有 PageSource 回傳每次為 9。其處理會排除根頁、重複與不符合條件的網址；harness 只記錄過濾前後數量，未保存逐筆過濾原因，因此不能斷定少掉的那一筆是哪一種情形。本輪不重試補滿，也不調高 limit。
3. 本輪沒有遇到 Java 例外、HTTP 錯誤、空內文、額度越界或快取實作故障；這不代表所有網站、語言、403／429／逾時情境均通過真實驗收。沒有繞過登入或反爬限制。

## 離線驗證與提交界線

- 開工前 `main`：`.\mvnw.cmd clean verify`，**670 tests，0 failures／errors／skipped**。
- 報告完成後 `.\mvnw.cmd clean verify`：**670 tests，0 failures／errors／skipped，BUILD SUCCESS**（2026-12-04 01:05:39 +08:00）。live 的 8 次請求另外記錄，不充當 JUnit 數量。
- 本 PR 只新增本報告，不修改 TavilyPageSource、其他 A 程式或 B／C／D 檔案；不提交金鑰、整頁原文、服務原始回應或暫存 harness。
- AI 工具：Codex，用於執行受限實測、統計與報告；測值來自實際呼叫。
