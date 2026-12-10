# C 完整補救模組：設計與整合契約

對應 P2-06、P3-01、P3-02；更新 2026-12-03。
原始模組已由 #44 接入網站；本次演員分散排序的 A 接入事項見下方及 [交接說明](actor-diversity.md)。

## 實作與分工

| 程式 | 責任 |
| --- | --- |
| ScopeFilter | 標題與摘要類型篩選；[規則、誤判與操作](scope-filter.md) |
| AiSuggestions | 提示內容、JSON 格式檢查、清理及候選去重 |
| FallbackEngine | 階段順序、提早結束、候選驗證、分類、去重、既有 Top-K 排名 |
| FallbackPolicy | 必須由整合端明確指定的門檻、次數與逾時；沒有自動啟用的正式預設值 |
| FallbackPorts | A／B 功能的轉接入口，不預先編造 PersonCreditsSource 的簽章 |
| FallbackTypes | 正式結果、AI 候選、參演確認、階段紀錄及錯誤狀態 |
| FallbackCalls | 有界執行緒池、單次及總等待期限、中斷與安全錯誤處理 |

C 沒有改動 A 的 service/model/controller、B 的 query/person 或 D 的前端。

## 狀態與結束條件

| 階段 | 行為 | 結束／下一步 |
| --- | --- | --- |
| ORIGINAL | 原查詢，分類與範圍篩選、外部證據驗證、去重 | 結果足夠就結束；未辨識的演員查詢先完成演員階段 |
| ALIASES | 使用 B 已查核的別名 | 足夠就結束（演員查詢例外）；重複詞不再搜尋 |
| ACTOR | 尚未辨識為作品時，詢問 B 的演員辨識，最多取前 3 部 | 同名演員停止請使用者選；額度內先查完前 3 部，每部先選一頁再補齊 |
| RELATED_TERMS | 使用已知作品名稱加「心得」「影評」 | 足夠就結束 |
| AI_SUGGEST | 僅 UNRECOGNIZED、且未取得已確認演員作品時使用 AI | 最多 1 次、最多 3 個候選 |
| VERIFY | 候選重新搜尋、範圍篩選與獨立驗證 | 每候選最多顯示 3 筆；一候選足夠就停止後續候選查詢 |
| BROADEN_SCOPE | #88：正式與已驗證 AI 都空時，原查詢加影視類型詞搜尋 | A 接線後獨立額外最多 1 次；僅進延伸區，詳 [交接](broaden-scope.md) |
| DONE | 回傳結果、候選、建議、原因、次數與紀錄 | 不再發出請求 |

AMBIGUOUS 不任選作品；UNAVAILABLE 不當成辨識失敗呼叫 AI。
最新版 STATUS 的「辨識不到才呼叫 AI」落實為 AI 條件：已辨識但不足仍可用別名／相關詞補救。
只有已驗證、通過分數門檻及去重的結果才計入「足夠」；原始筆數多不會略過 AI。
少量已驗證結果即使不足，也可於結束時回傳，不假稱完全找不到。

## 次數與期限

- actor 固定最多 3 部；AI 固定最多 1 次、候選最多 3 個、每詞最多 100 字。
- 設定 maxAliasQueries 為 0–5、maxRelatedQueries 為 0–2；0 代表不執行該類搜尋。
- maxSearchCalls 為 1–20；演員查詢另取 min(6, maxSearchCalls)。失敗也計數；原查詢、別名、演員、相關詞、AI 候選共用此上限。
- 演員作品沿用 B 的順序（主演在前，再依年份）；空作品不補造頁面。每部先取分數最高的未重複頁面，剩餘名額依固定公式分數補齊。
- maxVerificationCalls 為 1–1000；獨立證據驗證的呼叫也受限。
- 每次最多讀取搜尋來源的前 50 筆候選，分類／去重在最終 Top-K 之前。
- requiredResults 為 1–50，實際足夠門檻不超過使用者請求數；minimumScore 為 0–100。
- 每次搜尋一個 Session，計數與資料互不共用；A 的啟動期間服務配額仍需另外生效。
- callTimeout 最多 1 分鐘，totalTimeout 最多 5 分鐘；每次等待取兩者剩餘較小值。
- 共用有界池 4 執行緒、最多 4 個排隊任務。逾時取消並要求中斷，飽和時安全失敗，不增生執行緒。
- 無法強制停止不理會中斷的第三方程式；A 的 HTTP adapter 仍須設定自身逾時與配額。
- 搜尋／驗證錯誤、429、逾時不自動重試；例外文字不放進結果，以免洩漏金鑰。

測試與 demo 使用「別名 2 次、相關詞 2 次、搜尋 11 次、驗證 100 次、至少 3 筆、45 分、
每次 1 秒、全程 10 秒」作為合成案例設定，**不是已校準的正式產品數值**。
A 應在整合時明確選定設定，C 不更動共用 application.properties。

## A 的接入方式

```java
var engine = new FallbackEngine(policy, ports);
var outcome = engine.search(new FallbackTypes.Request(query, category, actorQuery, limit));
```

FallbackPorts 各欄位需要的轉接：

1. search：現有 WebSearchClient。由 A 包裝本地＋目前選定的 Tavily 或 Brave，不同時查兩家。
   每次 callback 計一次邏輯搜尋；callback 若內部發多個 HTTP 請求，A 須另計真實次數。
2. aliases：現有 KeywordExpander，可接 B 的 AliasKeywordExpander。
3. recognition：作品身分辨識；同名回 AMBIGUOUS，服務不可用回 UNAVAILABLE。
4. actors：B 的輸出轉為 ActorMatches，每部 ActorWork 保留 TV ID 與劇名。順序由 B 決定，C 只取前 3 部。
   去重以 TV ID 為準；不同 ID 同名時停止請使用者選，避免只靠名稱認錯作品。
5. verifyResult：接收 VerificationQuery（原查詢、改寫詞、階段、演員作品的預期 TV ID）與這筆網頁。
   提供逐筆相關性／作品身分證據；KEEP 與 REVIEW 都須通過此步。
   不可在正式環境直接回 true，或把高排名／可信網域當成同作品證據。
6. participation：actorQuery 為 true 時，對 AI 候選用 PersonCreditsSource 及作品 ID 核對參演。
   查不到回 UNCONFIRMED，明確不符回 REJECTED；服務錯誤需誠實拋錯而非捏造未查到。
7. ai：現有 AiFallbackService。A 的 AiSuggester 可直接傳入；由 A 套用 AiSuggestions.PROMPT。

所有 callback 必須 thread-safe、配合中斷、明確傳遞錯誤。C 使用背景執行緒；
不應依賴 request thread 的 ThreadLocal，也不要傳入不支援跨執行緒的資料庫連線。
舊 search() 會吞掉錯誤時，A 應用 searchOutcome() 包裝，將 failed 明確轉成例外，
避免把未設定金鑰、429 或斷線當成功的空結果。此方法只在 A 分支存在，C 不改介面。

## API 與介面交接

- 演員 results 已完成每部一頁的優先排序，A 合併本地結果時須保留順序，不能再對整池 rank()。
- results 是正式結果；aiCandidates 是獨立的 AI 推測區，不混入正式排名。
- Candidate.label() 回傳「可能是：○○（AI 推測）」；演員情境另顯示 participation.label()。
- 無法核對參演時顯示「未確認參演」；REJECTED 不顯示為候選。
- trace 供 D 顯示「改用…搜尋」等紀錄；不含原始金鑰或服務例外。
- 失敗可帶先前已驗證的部分結果，須同時呈現停止原因，不能當全部成功。
- 空結果有搜尋建議；歧義、錯誤、逾時與次數限制有不同狀態。

請 A 以 shared-change Issue 確認上述轉接、正式設定與 API 欄位，再接進 DefaultSearchService。
本文件把未定設定留給整合端，沒有替 A 修改規格或共用檔案。

## 尚需團隊完成的驗收

- A：接入真實 Tavily／TMDB／Gemini，確認條款與額度並跑真實查詢。
- B：提供演員／別名來源；D：確認挑戰題與畫面、手機、鍵盤驗收。
- [10 筆挑戰查詢](challenge-cases.md) 是待 A/D 查核的提案，沒有虛構實測分數或正確答案。
- Tree/BFS 只有老師要求才做；仍未確認，故未擅自實作。若需要，只透過 A 的 Tavily Extract／Map 介面。
