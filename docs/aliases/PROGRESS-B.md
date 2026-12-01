# 任務 B 進度

更新：2026-12-01 14:30。任務內容見 `docs/tasks/B-aliases-query.md`。

## 總覽

第 1 階段進行中：別名載入器（#15）已合併進 `main`，其他別名搜尋的程式已寫完、等待審查。別名改為從 TMDB 翻譯自動匯入熱門 500 部（2026-12-01 任務檔更新），人工資料不再擴充到 30 部。翻譯匯入與演員找影集都要等 A 的資料來源合併後才開始。

| 項目 | 狀態 | 分支／PR |
| --- | --- | --- |
| 別名載入器與驗證 | 已合併（2026-12-01） | `B/alias-loader`，PR #15 |
| popular 搜尋接上別名、列出同名影集 | 已寫完，待審查 | `B/alias-search`，PR #17 |
| `KeywordExpander` | 已寫完，待審查；尚未接進搜尋服務 | `B/keyword-expander`，PR #18 |
| 人工查核別名（標準答案與補缺漏） | 22 部、87 筆，維持現狀，待合併；之後依缺漏清單補台灣譯名 | `B/alias-data`，PR #16 |
| TMDB 翻譯自動匯入 | 未開始，等 A 的 `A/tmdb-translations` | 預計 `B/tmdb-translations-import` |
| 涵蓋率與準確度檢查 | 未開始，等翻譯匯入 | 預計 `B/alias-coverage` |
| 演員找影集 | 未開始，等 A 的 `PersonCreditsSource` | 預計 `B/actor-search` |
| 第 2 階段（測試案例、報告段落） | 未開始 | — |

## PR 與測試

| PR | base | Java CI | 本機 `clean verify`（2026-12-01） |
| --- | --- | --- | --- |
| #15（已合併） | `main` | 通過 | 260 個測試通過（合併後的 `main` 也是 260 個） |
| #17 | `main` | 通過 | 268 個測試通過 |
| #18 | `B/alias-search` | 通過 | 278 個測試通過 |
| #16 | `B/alias-search` | 通過 | 268 個測試通過 |

- #17、#18、#16 都是 open，和目前的 `main` 試合併沒有衝突，尚未指定審查者。
- 合併順序：#17 → #18 → #16。#16 維持現狀合併，不用補到 30 部。
- #17 的 base 已改為 `main`；#18、#16 的 base 仍是 `B/alias-search`。每合併一個，下一個要先改 base 為 `main`，由 B 同步並等 CI 通過後再合併。
- 下一個 PR 改好 base 之前，先不要刪除 B 的分支。

## 別名資料

JSON 共 22 部、87 筆，當作檢查 TMDB 翻譯的標準答案。其中主要收錄 15 部、7 個國家／地區：

- 美（6）：Breaking Bad、Stranger Things、Game of Thrones、The Office、Wednesday、Better Call Saul
- 英（4）：Peaky Blinders、The Crown、Black Mirror、Downton Abbey
- 韓：Squid Game；日：Oshin；法：Lupin；德：Tatort；港：A Kindred Spirit

另外 7 部：Dark（B 的本機清單搜尋不到）、Pili 霹靂布袋戲（布偶戲），以及 5 部只用來判斷同名的影集。

待確認的語言：Tatort（繁中、簡中、日）、The Office（日）、A Kindred Spirit（日、韓）。

不再為了湊到 30 部新增影集；先前找的 25 部候選沒有寫入 JSON 或 `series-research.md`。之後只依涵蓋率檢查的缺漏清單，補 TMDB 缺的台灣譯名。

## 驗收狀態

| 驗收項目 | 狀態 |
| --- | --- |
| 「絕命毒師」「브레이킹 배드」「ブレイキング・バッド」都找到 Breaking Bad | 自動測試通過；用真實熱門資料庫開網頁實測待補 |
| 同名別名顯示多個候選 | 自動測試通過（假資料） |
| 格式錯誤、缺來源的別名會被拒絕並說明原因 | 自動測試通過 |
| 每個已填別名都有來源與日期 | 已收錄的資料通過載入器檢查 |
| 每部都有 TMDB TV ID | 22 部都有；ID 待 A 確認 |
| TMDB 翻譯匯入、涵蓋率與一致率 | 未開始 |
| 演員查詢 | 未開始 |

## 等 A 回覆

1. 別名資料的格式與 TMDB ID 是否可以。
2. B 的本機清單中，以台灣為第一製作國家的只有 Pili（布偶戲），台灣作品要不要另外加？
3. 搜「The Office」「Lupin」時，清單外的同名影集會被濾掉，popular 模式只列出清單內那一部，是否接受？（由程式碼推論，尚未實測）
4. `A/tmdb-translations` 與 `PersonCreditsSource` 何時可用？

## 下一步

1. A 審查 #17；合併後 #18、#16 的 base 改為 `main`，B 同步並等 CI 通過。
2. 用真實熱門資料庫實測「絕命毒師」並截圖，補到 #17。
3. `A/tmdb-translations` 與 #17 合併後，開始 `B/tmdb-translations-import`。
4. 翻譯匯入與 #16 合併後，開始 `B/alias-coverage`；B 在本機用自己的 TMDB 金鑰匯入，再把涵蓋率報告摘要給 A。
5. 依缺漏清單補台灣譯名。
6. 開 `shared-change` Issue，請 A 把 `KeywordExpander` 接進 `DefaultSearchService`。
7. `PersonCreditsSource` 合併後，開始 `B/actor-search`。
8. 和 D 建立 5 筆演員題與 15 筆跨語言題。
