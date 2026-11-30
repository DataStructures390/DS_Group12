# 第 0.5 階段：Brave 與 AI 基礎搭建（A/live-foundation）

更新：2026-11-30。負責：A。這是最小可用版本，之後由 C 的完整補救流程（`fallback/`）取代補救部分。

## 做了什麼

| 項目 | 檔案 | 說明 |
|---|---|---|
| Brave 真實連線 | `sources/BraveHttpTransport.java` | `GET https://api.search.brave.com/res/v1/web/search`，金鑰放 `X-Subscription-Token` 標頭，讀環境變數 `BRAVE_SEARCH_API_KEY`。每次呼叫 1 個請求、`count` 最多 20、查詢最多 600 字；逾時 5 秒；401／403／429／其他錯誤誠實回報，不重試 |
| 選項 | `sources/WebSearchConfiguration.java` | `search.web.provider=brave-live`（另有 `none`、`brave-fixture`） |
| AI | `ai/GeminiAiSuggester.java` | Gemini Interactions API：`POST https://generativelanguage.googleapis.com/v1beta/interactions`，金鑰放 `x-goog-api-key`，讀 `GEMINI_API_KEY`；`store: false`、JSON schema 限制最多 3 個候選；逾時 10 秒；失敗或格式錯誤回傳空清單 |
| AI 選項 | `ai/AiConfiguration.java` | `ai.provider=gemini`（預設 `none`）；模型 `ai.gemini.model`，預設 `gemini-3.5-flash-lite`；`ai.gemini.thinking-level=minimal` |
| 次數上限 | `ai/CallBudget.java` | 每次啟動：Brave 30 次（`BRAVE_MAX_CALLS`）、AI 10 次（`AI_MAX_CALLS`）；送出前就計數，失敗也算；用完停用並顯示原因，重新啟動才重置 |
| 補救流程 | `service/DefaultSearchService.java` | 見下一節 |
| 顯示 | `static/app.js`、`style.css`（D 的檔案，整合者同意的最小修改） | 「可能是：○○（AI 推測）」區塊與正式結果分開；D 之後可重新設計 |

C 的 `service/AiFallbackService` 介面沒有修改；`ai/AiSuggester` 繼承它並多回傳失敗原因。
B 的 `VerifiedSeriesResolver` 只讀取、沒有修改。

## Gemini 官方文件查核（2026-11-30）

- 文件說 `generateContent` 為 legacy 但仍完整支援，建議新開發使用 Interactions API，所以採用 Interactions。
- REST 範例的 `Api-Revision` 標頭值為 `2026-05-20`。
- `gemini-3.5-flash-lite`：官方描述為適合「simple data processing」，價格頁標示免費方案 Free of charge；支援 `thinking_level: minimal`（官方建議分類等簡單任務用 minimal）。`gemini-3.8-flash` 不支援 minimal。
- **免費方案的資料會被用來改進 Google 產品**（價格頁 "Used to improve our products"：Free = Yes、Paid = No）。送出的內容只有使用者的搜尋詞與固定提示，不含金鑰或其他資料。
- 文件沒有完整原始回應範例，所以解析時接受 `output_text`，或 `steps[]` 中 `type` 為 `model_output` 的 `content[].text`。實測時若格式不同，候選會是空的，請回報。

## 最小補救流程

只在 demo 模式、本地示範資料沒有結果、改查網頁時執行（混入 curated／popular 模式是第 1 階段 P2-05）。

1. 用 Brave 搜尋原查詢（1 次）。
2. 以下情況不呼叫 AI：AI 未啟用；使用者選了「全部」以外的分類；網頁搜尋未連接或失敗（沒辦法驗證候選）；影集辨識未啟用（TMDB 關閉）；查詢已辨識為某部影集。
3. **辨識不到影集**時呼叫 AI 1 次。判斷依據是 B 的 `VerifiedSeriesResolver`（別名＋TMDB），不看網頁結果筆數，所以「芒果」回來很多水果網頁仍會呼叫 AI。
4. AI 回傳最多 3 個候選，逐一用 Brave 重新搜尋；有結果的才以「可能是：○○（AI 推測）」顯示，每個最多 3 筆，與正式結果分開。沒結果的候選不顯示，只在說明文字列出。
5. 因此一次搜尋最多 1＋3＝4 個 Brave 請求、1 個 AI 請求，都算進上限。

## 在 A 的電腦實測

金鑰只在自己的 PowerShell 視窗設定，不要貼進任何 AI 對話。辨識影集需要 TMDB 金鑰。

```powershell
$env:BRAVE_SEARCH_API_KEY = "<你的 Brave 金鑰>"
$env:GEMINI_API_KEY = "<你的 Gemini 金鑰>"
$env:TMDB_READ_ACCESS_TOKEN = "<你的 TMDB Token>"
.\mvnw.cmd -q clean package
java -jar target/tvseries-search-0.1.0-SNAPSHOT.jar --search.web.provider=brave-live --ai.provider=gemini --metadata.tmdb.enabled=true
```

驗收：

| 查詢 | 預期 |
|---|---|
| Breaking Bad | 真實網頁結果；沒有「可能是」區塊（沒有呼叫 AI） |
| 獄方 | 呼叫 AI 1 次；若候選重新搜尋有結果，出現「可能是：○○（AI 推測）」 |
| 芒果 | 即使正式結果是水果網頁，仍呼叫 AI；有沒有候選依 AI 與搜尋實際結果而定 |
| 不設金鑰 | 顯示「尚未設定 Brave 金鑰（BRAVE_SEARCH_API_KEY），網頁搜尋未連接」，不呼叫 AI |

首頁下方「關於搜尋資料」會顯示 Brave 本次啟動已用次數。實測結果與花費記錄到 `docs/STATUS.md`。

## 驗證

本機 `.\mvnw.cmd clean verify`：252 個測試全部通過（新增 28 個）。新測試全部使用本機 127.0.0.1 假伺服器或假實作，不連外網；Spring 測試以內嵌屬性把金鑰設為空白，即使電腦有設定金鑰也不會送出請求。

## 實測紀錄（2026-11-30，A 的電腦，brave-live＋gemini＋TMDB）

| 查詢 | 實際結果 |
|---|---|
| 芒果 | 正式結果為 Brave 網頁（芒果 TV 等）；TMDB 未確認影集；AI 補救照常執行，沒有被網頁結果擋住 |
| 郁方 | TMDB 未確認；AI 呼叫一次，「可能是：台灣靈異事件」「可能是：家有仙妻」等候選經 Brave 重新搜尋後顯示，與正式結果分開 |
| 屁眼、蜘蛛 | 沒有出現推測影集（AI 未提出可確認的候選），符合規格對一般名詞的處理 |
| 不設金鑰 | 在本機預覽確認：顯示「尚未設定 Brave 金鑰…網頁搜尋未連接」，並略過 AI 補救 |

觀察到、留給後續的問題：

- 「家有仙妻」候選中出現 2005 年同名電影的維基百科頁，分數高於電視劇頁；系統目前只依網域分類，尚未分辨電影與影集（C 的範圍過濾 P2-06）。
- AI 候選只確認「搜得到網頁」，不確認演員是否真的參與演出，因此標示為 AI 推測。演員 → 作品若要可靠，可考慮改用 TMDB 人物資料（新功能，待 A 決定）。
- 第一版提示對演員名稱沒有提出候選，已改為明確說明查詢可能是演員、角色或劇情；之後的提示品質由 C 負責（P3-02）。
- 實際花費待 A 於 Brave 與 Google AI Studio 後台確認後補記到 `docs/STATUS.md`。
