# 任務 B 進度

更新：2026-12-01 13:40。任務內容見 `docs/tasks/B-aliases-query.md`。

## 總覽

第 1 階段進行中：別名搜尋的程式已寫完、等待審查；別名資料完成 15／30 部；演員找影集還沒開始。B 的程式都還沒合併進 `main`。

| 項目 | 狀態 | 分支／PR |
| --- | --- | --- |
| 別名載入器與驗證 | 已寫完，待審查 | `B/alias-loader`，PR #15 |
| popular 搜尋接上別名、列出同名影集 | 已寫完，待審查 | `B/alias-search`，PR #17 |
| `KeywordExpander` | 已寫完，待審查；尚未接進搜尋服務 | `B/keyword-expander`，PR #18 |
| 30 部別名資料 | 進行中，15／30 部 | `B/alias-data`，PR #16 |
| 演員找影集 | 未開始，等 A 的 `PersonCreditsSource` | 預計 `B/actor-search` |
| 第 2 階段（測試案例、報告段落） | 未開始 | — |

## PR 與測試

| PR | base | Java CI | 本機 `clean verify`（2026-12-01） |
| --- | --- | --- | --- |
| #15 | `main` | 通過 | 260 個測試通過 |
| #17 | `B/alias-loader` | 通過 | 268 個測試通過 |
| #18 | `B/alias-search` | 通過 | 278 個測試通過 |
| #16 | `B/alias-search` | 通過 | 268 個測試通過 |

- 四個 PR 都是 open、沒有衝突、尚未指定審查者。#16 還不是 draft。
- 合併順序：#15 → #17 → #18。#16 等 30 部補齊再合併。
- #17、#18、#16 的 base 不是 `main`。每合併一個，下一個要先改 base 為 `main`，由 B 同步並等 CI 通過後再合併。
- 下一個 PR 改好 base 之前，先不要刪除 B 的分支。

## 別名資料

已收錄 15 部、7 個國家／地區：

- 美（6）：Breaking Bad、Stranger Things、Game of Thrones、The Office、Wednesday、Better Call Saul
- 英（4）：Peaky Blinders、The Crown、Black Mirror、Downton Abbey
- 韓：Squid Game；日：Oshin；法：Lupin；德：Tatort；港：A Kindred Spirit

不計入 30 部：Dark（B 的本機清單搜尋不到）、Pili 霹靂布袋戲（布偶戲），以及 5 部只用來判斷同名的影集。

待確認的語言：Tatort（繁中、簡中、日）、The Office（日）、A Kindred Spirit（日、韓）。

剩下 15 部的進度：

- 已從 Wikidata／Wikipedia 找到 25 部候選與基本資料，還沒寫入 JSON 或 `series-research.md`。
- 補查各地譯名進行中；同名影集查詢因 Wikidata 查詢服務限流，尚未完成。
- 候選是否在熱門清單，由 B 在本機核對（TMDB 快取不可提供給 AI 驗證），再選出 15 部。

## 驗收狀態

| 驗收項目 | 狀態 |
| --- | --- |
| 「絕命毒師」「브레이킹 배드」「ブレイキング・バッド」都找到 Breaking Bad | 自動測試通過；用真實熱門資料庫開網頁實測待補 |
| 同名別名顯示多個候選 | 自動測試通過（假資料） |
| 格式錯誤、缺來源的別名會被拒絕並說明原因 | 自動測試通過 |
| 每個已填別名都有來源與日期 | 已收錄的資料通過載入器檢查 |
| 30 部都有 TMDB TV ID | 15 部；ID 待 A 確認 |
| 演員查詢 | 未開始 |

## 等 A 回覆

1. 別名資料的格式與 TMDB ID 是否可以。
2. B 的本機清單中，以台灣為第一製作國家的只有 Pili（布偶戲），台灣作品要不要另外加？
3. 搜「The Office」「Lupin」時，清單外的同名影集會被濾掉，popular 模式只列出清單內那一部，是否接受？（由程式碼推論，尚未實測）
4. `PersonCreditsSource` 何時可用？

## 下一步

1. 傳訊息請 A 審查 #15，並把 #16 改成 draft。
2. B 核對候選、選出 15 部，寫入別名資料並跑測試。
3. 用真實熱門資料庫實測「絕命毒師」並截圖，補到 #17。
4. 開 `shared-change` Issue，請 A 把 `KeywordExpander` 接進 `DefaultSearchService`。
5. #15 合併後，同步 #17、#18。
6. `PersonCreditsSource` 合併後，開始 `B/actor-search`。
7. 和 D 建立 5 筆演員題與 15 筆跨語言題。
