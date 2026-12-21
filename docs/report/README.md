# 期末報告骨架（D 維護）

建立：2026-12-08（同日依 A 回覆更新），依 `main` `4e1d9b7`。這是**大綱與素材對照**，不是完成的報告。

- 每一節列出：要寫什麼、素材在哪個檔案、由誰提供、目前狀態。
- 「狀態」只描述 repo 裡已有的東西；沒合併的 PR、沒跑的評估一律寫「待」，不預填數字。
- 詳細版草稿（第 0～8、10、11 節已寫）：[report-draft.md](report-draft.md)。
- 英文翻譯版（依 `ca601bb` 的中文草稿逐節翻譯，第 0～12 節）：[report-draft-en.md](report-draft-en.md)。中文版之後若有修改，英文版要跟著改。
- 報告裡的每個數字都要能對到 `evaluation/results.md`、`notes/stage-reports/` 或測試紀錄（任務檔 D 第 2 階段規則）。

## 待確認與已決定事項

| 項目 | 結果 | 狀態 |
| --- | --- | --- |
| 報告格式、頁數、語言 | A 向老師確認中；書面報告先寫詳細，之後再依規定刪改 | 待確認 |
| 報告與程式繳交日期 | demo 12/17 已確定；報告日期 A 向老師確認中 | 待確認 |
| demo 長度 | 每組 5 分鐘（六階段各約 40 秒、緩衝 30 秒，備案不計時） | 已決定（A，12/08） |
| 簡報工具 | Canva，四人共同編輯 | 已決定（A，12/08） |
| 講者 | 一人主講，腳本寫成單人版本；主講人待定 | 主講人待確認 |
| B、C 段落 | 可直接引用，D 最後統一語氣、刪除重複 | 已決定（A，12/08） |
| 組員姓名（B、C、D） | A 補進 `CONTRIBUTING.md` 分工表 | 待 A |

---

## 0. 開頭：老師六階段對照表

任務檔規定報告開頭放這張表。內容依 `docs/DEMO_STAGES.md`，狀態更新到 2026-12-08。

| 階段 | 老師要求 | 程式位置 | 已合併 | 畫面（D） | demo 步驟 |
| --- | --- | --- | --- | --- | --- |
| 1 | Rank web pages by keywords | `ranking/KeywordFrequency`、`RankingAlgorithm`（整頁 K） | #57、#62、#64 | 分數說明顯示標題／摘要／內文次數：#84 待合併 | `docs/presentation/demo-script.md` 第 1 階段 |
| 2 | Rank web sites by keywords | `sitetree/`（BFS、後序加總，C） | #70、#73、#74 | 「網站排名」按鈕＋樹狀顯示：#84 待合併 | 第 2 階段 |
| 3 | Re-rank Google web sites by keywords | `originalRank`／`originalQuery`（A） | #57 | 並列「重排後／原始名次」：#84 待合併 | 第 3 階段 |
| 4 | Derive relative keywords | `query/RelatedKeywordDeriver`（B） | #80 | 相關關鍵字按鈕：#84 待合併 | 第 4 階段 |
| 5 | Webrize your search engine | Spring Boot＋`static/` | 已完成 | 已完成 | 第 5 階段 |
| 6 | Mobilize your search engine | `static/style.css` | #72 待合併 | 375／414px＋真手機截圖已附在 #72 | 第 6 階段 |

## 1. 專題動機與範圍

- 要寫：為什麼做「全球真人劇情影集」搜尋；不收錄電影、動畫、綜藝、實境；輸入語言與來源國家分開。
- 素材：`docs/PROJECT_SPEC.md` §1–§2（10 項決策）、§4。
- 撰寫：D（整理）　狀態：素材齊全，待撰寫。

## 2. 系統架構與搜尋流程

- 要寫：查詢正規化 → 影集辨識 → 本地倒排索引／網頁搜尋 → URL 去重 → Top-K 排名 → 補救流程。
- 素材：`docs/PROJECT_SPEC.md` §5、`docs/IMPLEMENTATION_MAP.md`、`docs/fallback/design.md`。
- 圖：系統流程圖、類別圖、循序圖（`docs/diagrams/`，D 依實際程式畫；未做的功能標「規劃中」）。
- 撰寫：D　狀態：圖待畫。

## 3. 資料結構與複雜度

- 要寫：HashMap 倒排索引、HashSet 去重、PriorityQueue Top-K、網站樹 BFS 佇列與後序走訪、相關關鍵字的 HashMap 計數與 PriorityQueue 取前幾名。
- 素材：`docs/IMPLEMENTATION_MAP.md`「Structures that can be demonstrated」、`docs/fallback/report-sections.md` 二、`docs/aliases/related-keywords.md`「演算法」、`evaluation/IndexBenchmark.java`＋`benchmark-sample.json`（倒排索引 vs 逐筆掃描）。
- 撰寫：D 整合，A／B／C 確認各自段落　狀態：素材齊全，待撰寫。

## 4. 排名公式（第 1、3 階段）

- 要寫：`0.45K + 0.30M + 0.15S + 0.10F`；整頁模式的 K（標題 5、摘要 3、內文 1 加權，coverage 0.75＋頻次飽和 0.25）；原始名次與重排後名次。
- 素材：`docs/PROJECT_SPEC.md` §7、`docs/PAGE_CONTENT_KEYWORDS.md`、`notes/stage-reports/2026-12-03-tavily-raw-content-live.md`。
- 撰寫：A 提供、D 整合　狀態：素材齊全；權重未經實驗校準，要照實寫。

## 5. 多語言別名與演員搜尋（B）

- 要寫：TMDB 熱門 500 部自動匯入譯名、涵蓋率與一致率、台灣譯名補缺漏、同名風險；演員名字列出參演影集。
- 素材：`docs/aliases/coverage.md`、`docs/aliases/tmdb-titles-import.md`、`docs/aliases/actor-search.md`、`docs/aliases/PROGRESS-B.md`。
- 撰寫：B　狀態：素材已在 repo，可直接引用（A 確認），D 統一語氣。

## 6. 補救流程與網站樹（C，第 2 階段）

- 要寫：多階段補救、AI 只給候選再驗證、次數上限；網站樹 BFS（深度 2、每棵最多 20 頁）、本頁分數與後序加總（子網頁 ×0.5）、按需觸發與 credits 上限。
- 素材：`docs/fallback/report-sections.md`（C 已寫成報告段落，可直接放入）、`docs/fallback/scope-filter.md`、`docs/fallback/site-tree.md`。
- 撰寫：C　狀態：段落已完成，可直接引用（A 確認），D 統一語氣、刪除與第 3 節重複的部分。

## 7. 相關關鍵字（B，第 4 階段）

- 要寫：取前 8 名網頁內文、斷詞、文件頻率、n-gram 合併、排除劇名與停用詞、至少 2 頁才保留。
- 素材：`docs/aliases/related-keywords.md`、`notes/stage-reports/2026-12-07-stage2-4-live.md` 一。
- 撰寫：B　狀態：素材齊全。

## 8. 網頁介面與手機版（D，第 5、6 階段）

- 要寫：分類頁籤、來源標記、分數說明、三種狀態（載入中／錯誤／無結果）、鍵盤操作、演員與「可能是」區塊和正式結果分開、延伸結果標示；手機 375／414px 量測方法（scrollWidth 對 clientWidth、44px 點擊區）與真手機截圖。
- 素材：PR #72、PR #84 的說明與截圖。
- 撰寫：D　狀態：待 #72、#84 合併後補電腦與手機截圖。

## 9. 評估

- 要寫：45 題題庫的八種類型與判斷依據；EvalRunner 收集方式；人工標註規則；Precision@5、命中率、無結果率、平均延遲；Tavily 與 Brave 比較；延伸結果不計分。
- 素材：`evaluation/queries.md`、`evaluation/EVAL_RUNNER.md`、`docs/EVALUATION_NOTES.md`、`docs/fallback/evaluation-subset.md`。
- 第 9 節比較 12/12 基準輪與 12/21 交付版的 45 題實測。D 在 12/15 完成基準輪標註。新版仍有服務失敗與網頁待評，詳見[評估紀錄](../../evaluation/results.md)。
- 撰寫：D　狀態：已寫。Tavily 與 Brave 比較沒有做（9.4 節）。

## 10. 外部服務、成本與合規

- 要寫：Tavily 主要、Brave 備用、Gemini 只給候選、TMDB 標示；不爬 PTT／Dcard；每月額度與每次搜尋上限；真實實測的 credits 與延遲。
- 素材：`docs/SOURCE_POLICY.md`、`docs/DEMO_STAGES.md`「Tavily 用量上限」、`notes/stage-reports/` 的 live 報告（12/03、12/04、12/07）。
- 撰寫：A 提供、D 整合　狀態：素材齊全。

## 11. 限制與未來工作

- 要寫：S／F 在本地資料為 0、權重未校準、中文演員名限制、同名作品、fixture 不代表真實品質、網站樹 credits 限制。
- 素材：各節素材檔裡的「限制」段落（如 `docs/fallback/report.md`「限制」、`docs/IMPLEMENTATION_MAP.md`「What is deliberately not claimed」）。
- 撰寫：D 整合　狀態：待撰寫。

## 12. 分工與 AI 工具揭露

- 要寫：四人分工（`CONTRIBUTING.md` 第 1 節）、各自 PR 清單、每個 PR 說明裡寫的 AI 工具。
- 撰寫：D 依 PR 紀錄整理，各自確認　狀態：已寫，待組員確認。
