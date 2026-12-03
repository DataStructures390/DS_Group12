# 整頁關鍵字 K 與 Tavily 原始名次

對照 DEMO_STAGES.md 第 1、3 階段。本分支只做離線驗證；真實延遲與 credits 留待 page-source、page-content-keywords、verify-same-title 都合併後的 A/tavily-live-report（Tavily 總上限 100 credits、AI 30）。沒有實測資料可填時不假稱已完成。

## 啟用與資料流

`search.web.tavily.include-raw-content`（環境變數 `TAVILY_INCLUDE_RAW_CONTENT`）預設 false；開啟後，同一個 basic Search 請求送 include_raw_content=true。使用 Search 回傳的 raw_content，**不另送 Extract／Map**。

離線示範可選 `--search.web.provider=tavily-fixture --search.web.tavily.include-raw-content=true --ai.provider=none --metadata.tmdb.enabled=false`。fixture 的 raw_content 為 [假資料]，沒有真實內文或網址。

內文放在 `SearchResult.pageContent()`（共用 sources.PageContent），供 B 在 Java 層使用。為避免每次 API 搜尋送出整頁文字，這個欄位不作 JSON 序列化；API 提供 keywordEvidence 的次數與加權總和，供 D 呈現解釋。缺少／null／空白／非字串內文，或設定關閉時，完全退回原本標題＋摘要的 query-term coverage K；不是把 K 設 0。

## K 常數與算法

常數定義在 `ranking.KeywordFrequency`：TITLE_WEIGHT=5、SNIPPET_WEIGHT=3、BODY_WEIGHT=1、MAX_SCORE=100。

```
weightedTotal = 5 × titleMatches + 3 × snippetMatches + 1 × bodyMatches
K = min(100, weightedTotal)
Score = 0.45K + 0.30M + 0.15S + 0.10F
```

這組次數權重為初始設計，沒有聲稱經真實品質評估校準。M/S/F 定義及四因素權重不變，不使用 Tavily answer／score。

計數前做 NFKC 與大小寫正規化；查詢取不重複的文字／數字詞，分開 Latin、CJK 與其他字母腳本。Latin／數字詞須有完整詞邊界（dark 不計入 darkness），CJK 用完整查詢詞的非重疊出現次數，不另加 bigram 次數；沒有斷詞模型或詞幹推論。每個欄位加總所有查詢詞的出現次數。

例如查詢 dark，標題出現 2 次、摘要 1 次、內文 3 次，K=5×2+3×1+1×3=16。K 到 100 時飽和，但 keywordEvidence 仍保留真實 titleMatches／snippetMatches／bodyMatches／weightedTotal，方便審查，不把超過 100 的總和改寫成出現 100 次。

## 原始順序交給 D 的欄位

- `results[].result.originalRank`：Tavily results[] 的 1-based 原始位置，無效頁略過後保留缺號，不重編名次。
- `results[].result.originalQuery`：該次 Tavily 請求的正規化查詢。**每份搜尋回應各有自己的原始排名**，擴展詞／AI 候選的第 1 名不是原查詢的第 1 名。D 必須按 originalQuery 分組展示，不能直接把所有 originalRank 當同一份原始全域榜單。
- 去重保留最高專案分數的那筆及其原始名次／查詢；快取與分類切換保留這些欄位。不是重新計算一份 provider rank。
- Brave／本地資料沒有 Tavily 原始名次，欄位為 null，不猜造。

## 與其他 PR 的關係

本分支從 main 獨立開出。若 A/page-source 尚未合併，本分支只帶入與該 PR **逐位元相同的 PageContent record**，不帶入 PageSource 實作、設定或其測試，避免疊分支；先合併介面 PR 後，這個共用檔案的差異自然消失。

自動測試均使用 fake transport、.example fixture 或 loopback 假 Search API；沒有真實 Tavily、AI 或 TMDB 呼叫。原始名次與分數證據的前端呈現由 D 後續處理。
