# 目前進度總覽

更新：2026-11-30。依 GitHub 上所有分支、PR 與 CI 紀錄整理。整合 PR 合併進 `main` 後，由 A 維護這份文件。

## 版本狀態

- 第 0 階段整合已完成：2026-11-30 合併 PR #12（`A/team-rules`，merge commit `38eeaa0`），11/3–11/29 的整條分支鏈（PR #1 … #11、`fix/scheme-relative-result-urls`、`chore/rename-dramaradar`、`feat/brave-search-fixture`、`docs/progress-board-2026-11-17`、`nightly/2026-11-19` … `2026-11-29`）都已在 `main` 裡。
- 同日晚間合併 PR #14（`A/tavily-actor-plan`，merge commit `6f8b99c`）：只改規則與任務檔（Tavily、演員找影集），沒有改程式。
- **B、C、D 可以開工**：`git checkout main && git pull`，再從 `main` 開自己的分支。
- 尚未合併：PR #13（`A/live-foundation`，Brave 與 Gemini 連線、最小 AI 補救流程）。在它合併前，`main` 沒有 `ai/` 資料夾與 `brave-live` 選項。
- PR #1–#11 已隨 PR #12 併入 `main`；這些 PR 在 GitHub 上是否已關閉，以 GitHub 頁面為準。
- 本機測試紀錄：2026-12-01 以 `main`（`6f8b99c`，程式與 11/29 相同）的程式執行 `clean verify`，224 個測試全部通過。

## 已完成

| 項目 | 說明 |
| --- | --- |
| Java／Maven 架構 | Java 17、Spring Boot 3.5.7、Maven Wrapper、JUnit、GitHub Actions CI |
| 本地搜尋核心 | 倒排索引（HashMap／HashSet）、URL 去重、PriorityQueue Top-K、四因素排名 45／30／15／10 |
| SQLite | 影集、別名、證據、文件；交易、遷移、持久化索引 |
| 三部人工核對影集 | Breaking Bad、Stranger Things、Dark，15 個語言／字體版本（12 篇文章） |
| TMDB | 影集資訊區（Breaking Bad 已即時驗證）；熱門 500 部 2026-11-16 實際匯入（英文與原文名稱可搜尋，期限 2027-05-16） |
| 網頁搜尋（Brave） | 只有假資料版：回應轉換、網域分類、S／F 計分、先篩選再取 Top-K；沒有真實連線 |
| 介面 | 追劇雷達 DramaRadar：分類頁籤、分數說明、手機窄版、空白查詢重設、只在真的沒結果時顯示提示 |
| 11/19–11/29 修正 | 查詢長度上限（QUERY_TOO_LONG）、同名影集說明、TMDB 國家順序比對、快取到期測試、API 參數測試、URL 去重規則測試、不再顯示固定來源文字 |

## 還沒完成（已分給四人，見 `docs/tasks/`）

| 項目 | 負責 | Backlog |
| --- | --- | --- |
| 確認老師評分規準、demo 與報告日期 | A | P0-03 |
| Brave 與 AI 開通、最小補救流程（PR #13，A 本機實測完成，待合併） | A | P2-04、P3-02 |
| 加入 Tavily 作為主要網頁搜尋（老師要求） | A | 新增 |
| 演員作品資料來源（TMDB person，給 B） | A | 新增 |
| 網頁結果混入 curated／popular 模式 | A | P2-05 |
| PTT／Dcard 20 筆覆蓋實測 | A | SOURCE_POLICY |
| 30 部熱門影集的繁中／簡中／日／韓別名 | B | P2-03 |
| 搜尋演員名字列出參演影集 | B | 新增 |
| 別名匯入與跨語言辨識（「絕命毒師」找到 Breaking Bad） | B | P2-03、P3-03 |
| 範圍過濾（排除電影、動畫、無關網頁） | C | P2-06 |
| 完整多階段補救、AI 建議品質與「可能是」候選 | C | P3-01、P3-02 |
| 網站樹與 BFS（只在老師要求時） | C | P2-07 |
| 測試題庫、Precision@5、命中率評估 | D | P3-04 |
| 介面：載入／錯誤狀態、鍵盤操作、TMDB 標示、補救結果顯示 | D | P3-05 |
| 期末報告、類別圖、簡報、demo 腳本、LLM 比較 | D | P3-06 |

## 2026-11-30 新增決策

- Brave 與 AI 付費服務由 A 一人開通與持有金鑰；組員用假實作開發。
- 辨識不到影集時才呼叫 AI（每次搜尋最多 1 次），不以網頁結果筆數判斷，避免「芒果」被無關網頁擋住。
- AI 推測、重新搜尋確認過的影集，以「可能是：○○（AI 推測）」延伸結果顯示（符合規格 Q6 的清楚標示）；確認不到就誠實顯示找不到。

- （晚間追加）老師要求加上 Tavily API：Tavily 為主要網頁搜尋來源，Brave 保留備用，以設定切換，不同時查兩家；Tavily 的 AI 答案與分數不用於結果與排名。
- （晚間追加）新增「搜尋演員名字列出參演影集」：以 TMDB 演員作品清單為準，不靠 AI 猜；A 提供資料來源介面，B 做辨識邏輯，C 納入補救流程，D 加 5 筆演員題與介面區塊。為平衡工作量，B 的別名由 50 部減為 30 部。

## 等外部確認

- 老師的 2026 年評分規準與日期：課程網站目前只有 2023 年版本（當時 demo 在 1/4、程式與報告 1/11 上傳），今年的日期要問老師。
- Brave 方案與條款：是否允許混合與重新排序、儲存限制、費用上限。
- AI 服務：已選 Gemini（免費方案）。
- 老師「加上 Tavily」的範圍：只用搜尋，或也要用 Extract／Map 做網站樹（影響 C 的條件任務）。
- Tavily 條款：是否允許重新排序、儲存結果。
