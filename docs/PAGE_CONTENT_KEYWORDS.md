# Tavily 整頁模式：一致的關鍵字權重與原始名次

## 模式與資料契約

`search.web.tavily.include-raw-content`／`TAVILY_INCLUDE_RAW_CONTENT` 預設 false。關閉時保留原標題＋摘要 coverage K、沒有 keywordEvidence，Brave／本地分數也不變。

開啟時，同一次搜尋中**所有 Tavily 結果**都走下列公式，包括沒有 raw_content 的頁面。缺少／null／空白／非字串 raw_content 只代表 bodyMatches=0，仍計算標題與摘要次數，**不回退到 coverage=100 的舊分數**。因此沒有內文的頁面不會因走不同公式而獲得優勢。PageContent 在缺內文時仍為 null；keywordEvidence 在開啟模式一律提供，bodyMatches=0 也可能表示內文存在但沒有關鍵字。

同一個 basic Search 請求取 raw_content，不另送 Extract／Map。內文只在 Java 的 SearchResult.pageContent() 傳給 B；不序列化整頁內文到 API。API 保留計數證據與原始名次，前端由 D 處理。

## 公式、常數與理由（A/keyword-weight）

常數位於 ranking.KeywordFrequency：TITLE_WEIGHT=5、SNIPPET_WEIGHT=3、BODY_WEIGHT=1、COVERAGE_WEIGHT=0.75、SATURATION=20、MAX_SCORE=100。

```
coverage = 舊算法的標題＋摘要 query-term coverage，0..100
W = 5 × titleMatches + 3 × snippetMatches + 1 × bodyMatches
frequency = 100 × (1 − exp(−W / 20))
K = 0.75 × coverage + 0.25 × frequency       （四捨五入到小數 1 位）
Score = 0.45K + 0.30M + 0.15S + 0.10F
```

- a=0.75：coverage 為主要訊號，頻次固定占 25%，不再只填 coverage 剩餘空間；coverage=100 時仍可依 W 拉開 K。完整 coverage 的最低 K=75，半 coverage 即使重複再多也最多 62.5，維持完整命中優先。
- S=20：W=20 時取得頻次部分約 63%、W=60 約 95%；避免長文／重複字詞無限制加分。這是初始設計，不聲稱經人工品質評估校準。
- 同 coverage 的 W 增加時，數學公式嚴格遞增；顯示保留一位小數，極接近飽和時可能同分。M/S/F 與四因素權重、補救門檻 45 不變；不用 Tavily 的 answer 或 score。
- 計數沿用 NFKC、大小寫正規化、查詢詞去重與 Latin 完整詞界；CJK 計完整查詢詞的非重疊次數，不重複加 bigram。keywordEvidence 保留真實次數及 W，不把加權總和冒充出現次數。

#62 的舊公式 `coverage + (100−coverage)×0.5×(1−exp(−W/20))` 在 coverage=100 時必為 100，#63 已觀察到內文次數無法影響這些頁面的 K；本次改為兩部分固定加權。

## #63 Breaking Bad 前五筆 W 的離線換算

來源：[2026-12-03 實測報告](../notes/stage-reports/2026-12-03-tavily-raw-content-live.md)。只使用報告已公開的數字作公式運算，**沒有重新連線實測**。這五列 coverage 都為 100。

| #63 原重排名次 | 實際 W | #62 K | 新 K | 新 K 對總分的貢獻（0.45K） | 僅依新 K 排名 |
|---|---:|---:|---:|---:|---:|
| 1 | 50 | 100 | 97.9 | 44.055 | 2 |
| 2 | 103 | 100 | 99.9 | 44.955 | 1 |
| 3 | 26 | 100 | 93.2 | 41.940 | 4 |
| 4 | 10 | 100 | 84.8 | 38.160 | 5 |
| 5 | 30 | 100 | 94.4 | 42.480 | 3 |

右欄只比較 K；正式總排序還受原本 M/S/F 影響，不能把這張換算表當作新一輪網站排名實測。

## 對補救門檻 45 的影響

- coverage=100、W=5：frequency≈22.12，新 K=80.5。若是一詞完整標題命中，M=100，即使 S=0、F=0，總分 `0.45×80.5+0.30×100=66.225`，仍通過 45；有離線回歸測試固定此案例。
- 只有 K 不保證通過：同樣 K=80.5，若 M=S=F=0，總分只有 36.225，不通過。不能宣稱所有 coverage=100 的頁面都必然過門檻。
- 部分命中例：coverage=50、W=5，K=43.0；M=50、S=70、F=0 時總分 44.85，低於 45，可能因此進補救。這是新權重的實際取捨，不偷偷降低門檻或補滿結果。
- 只有內文命中時 coverage=0，K 最多 25，避免靠重複詞把沒有標題／摘要關聯的頁面推到高分。

## 原始名次與離線示範

`result.originalRank` 是 Tavily results[] 的 1-based 位置，略過無效頁後仍保留缺號；`originalQuery` 區分原查詢／擴展詞／AI 候選。D 要按 originalQuery 分組，不能把不同回應的第 1 名混成單一榜單。去重保留勝出版本的名次與證據，快取與分類切換保留欄位；本地與 Brave 的名次為 null。

離線示範：`--search.web.provider=tavily-fixture --search.web.tavily.include-raw-content=true --ai.provider=none --metadata.tmdb.enabled=false`。fixture 使用 .example 與 [假資料]。

本次自動測試只用假資料與 loopback，沒有任何真實 Tavily／Gemini／TMDB 呼叫。包含 coverage=100 的 W 單調案例、缺內文同公式、開關隔離、原始名次保留、真實 W 離線換算與門檻 45。
