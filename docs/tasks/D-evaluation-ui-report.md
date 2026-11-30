# 任務 D：評估、介面與期末文件

負責人：D（待填）。先讀 `CONTRIBUTING.md`、`docs/STATUS.md`、`docs/PROJECT_SPEC.md`、`docs/IMPLEMENTATION_MAP.md`、`evaluation/LOCAL_REGRESSION.md`。

目標：用真實的測試證明系統好不好用，把介面做到能 demo，並完成報告與簡報。

---

## 第 0 階段（不寫程式，可立即開始）

- 安裝 JDK 17 以上與 Git，跑 `.\mvnw.cmd clean verify` 與三種模式的 demo（demo、curated、brave-fixture）。
- 開始寫測試題庫 `evaluation/queries.md`（見下方）。

---

## 第 1 階段：測試題庫（分支 `D/eval-queries`）

建立 **45 筆**查詢，每筆寫預期影集（TMDB TV ID）與判斷依據：

| 類型 | 筆數 | 例子 |
| --- | --- | --- |
| 正式劇名（英文） | 6 | Breaking Bad |
| 中文譯名 | 6 | 絕命毒師 |
| 日文、韓文名稱 | 6 | 오징어 게임 |
| 劇名＋心得／影評 | 6 | 怪奇物語 心得 |
| 劇情描述（需要補救） | 6 | 一個化學老師開始販毒 |
| 範圍外（電影、動畫、綜藝） | 5 | 進擊的巨人 |
| 刁鑽詞與錯字 | 5 | 芒果、Braking Bad |
| 演員名字（台、韓、美） | 5 | Bryan Cranston、郁方 |

- 預期結果要有依據（例如 TMDB 頁面）；不確定的寫「待確認」，不要猜。跨語言與演員案例和 B 一起確認。

## 第 1 階段：評估程式（P3-04，分支 `D/eval-runner`）

- 在 `evaluation/` 寫單一 Java 檔（`java evaluation/EvalRunner.java` 就能跑），呼叫正在執行的 `/api/search`，對題庫逐筆查詢。
- 輸出：每筆前 5 名、是否命中、Precision@5、命中率、無結果率、平均延遲；有 AI 補救的查詢另外記錄「可能是」候選是否正確。
- 組員電腦沒有金鑰，用假資料模式測流程；真實服務的評估由 A 在自己電腦用同一支程式跑，結果交給 D。結果存到 `evaluation/generated/`（不提交）並把摘要表寫進 `evaluation/results.md`。
- 人工判斷「相關／不相關」的欄位要人填，不能由程式或 AI 自動判定。

- 真實服務評估時，同一份題庫分別用 Tavily 與 Brave 各跑一次（由 A 在自己電腦跑），報告比較兩家。

**驗收**：題庫 45 筆都能跑完；摘要表的數字可以重現；沒有虛構分數。

## 第 1 階段：介面改善（P3-05，分支 `D/ui-polish`）

修改 `src/main/resources/static/`：

- 載入中、錯誤、無結果三種狀態清楚區分。
- 鍵盤可以完成搜尋與切換分類；手機寬度（約 375px）不出現水平捲軸。
- 結果顯示來源標記（本地／Tavily 網頁／Brave 網頁／TMDB），TMDB 與 Tavily 依各自規定標示。
- 演員查詢的顯示：「○○ 演出的影集」區塊與一般結果分開；同名演員要能選擇。
- 補救流程的顯示：「改用 Breaking Bad 搜尋」與「可能是：○○（AI 推測）」要和正式結果分開、清楚標示，不能看起來像正式結果（需要 API 新欄位時開 Issue 給 A）。

**驗收**：附手機與電腦截圖；鍵盤操作實測紀錄；三種狀態都能重現。

---

## 第 2 階段：報告、圖與簡報

- `docs/report/`：期末報告骨架（依老師規準），整合四人的段落；每個數字都要能對到 `evaluation/results.md` 或測試紀錄。
- `docs/diagrams/`：類別圖與系統流程圖（照實際程式，不畫沒做的功能，或清楚標示「規劃中」）。
- `docs/presentation/`：簡報與 demo 腳本（5–10 分鐘、要用哪些查詢、出錯時的備案）。
- LLM 比較（P3-06，老師要求時才做）：同一份題庫分別問 LLM 和本系統，記錄方法與結果。
- 在 demo 前一天主持一次全組彩排。
