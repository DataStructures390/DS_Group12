# 網站樹與關鍵字網站排名（P2-07）

2026-12-04；12/17 demo 第 2 階段。基底 main `6bc8a88`；只用自寫假資料驗證，未呼叫真實 API。

## 結構與流程

- `sitetree/SiteNode`：不可變的 URL、實際標題、本頁分數、contentAvailable、子節點；不保留內文。
- `SiteTreeBuilder`：ArrayDeque 實作 Queue，以 BFS 逐層讀 PageSource；根深度 0，最多到深度 2。
  HashSet 在入隊時登記 canonical URL，fragment／預設 port／host 大小寫等沿用 ResultMerger 規則。
  每棵最多 20 頁，包含根與內文取不到的頁面；僅接受 HTTP(S)、無帳密、與根完全相同 host，排除子網域。
- `SiteScorer`：實作既有 SiteRankingSource。只考慮輸入前 3 筆，根網址去重；不以第 4 筆補位。
  同 host 的不同根路徑仍是不同樹，各自有 20 頁上限。網站分數由高到低輸出，同分沿用搜尋順序。
- `SiteTreeConfiguration`：延後註冊 contributor，尊重明確的測試／使用者 bean，再讓 A 的 NoOp 退讓。
  注入共用 PageSource；建立 bean 不取頁、不另開 HTTP client／額度。

BFS 優先處理靠近根的頁面，頁數不足時保留較淺層。重複或循環連結只歸入第一次發現的父節點，
因此得到的是有界「發現樹」，不是整個網站，也不宣稱 Map 發現的連結就是 HTML 的直接父子關係。
來源無子連結即停止展開；內文取不到仍可發現其子頁，但本頁為 0，不拿搜尋摘要猜內文。

## 計分與後序走訪

本頁直接呼叫 `KeywordFrequency.calculate(query, page.title(), "", page.text()).score()`，沿用第 1 階段算法。
PageContent 沒有 snippet，因此傳空字串；不把內文重複當摘要。沒有內文／內文空白則固定 0 並標未取得，
已取得但關鍵字未命中的頁面可為有效零分。沒有 Extract 標題就保留空字串，不從內文猜標題。

網站總分以後序走訪計算：`S(node) = pageScore(node) + CHILD_DECAY × Σ S(child)`。
`CHILD_DECAY = 0.5`，讓每多一層的影響減半，根／第一層／第二層權重為 1／0.5／0.25。
這是可解釋的初始設計，沒有宣稱經實驗校準；不改 KeywordFrequency 或既有四因素排名。
先求完每個子樹的分數，再累加至父節點。本頁分數保持原值，網站總分可以超過 100，不截斷或冒充百分比。

## 成本與界線

令 V 為收錄頁數（≤20）、E 為檢視連結數（每個被展開節點最多 20）：BFS 除 URL 解析與文字計分外為
O(V+E)，Queue／HashSet／樹為 O(V)。後序走訪 O(V)，遞迴堆疊 O(depth)（最多 3 個節點）。
文字計分成本沿用 KeywordFrequency，隨查詢詞及標題／內文長度增加，不宣稱取網頁為常數時間。

每棵至多 20 次 content 與 20 次 childLinks，三棵保守至多 60＋60 次 callback；達頁數上限或深度 2 不再 Map。
依 PageSource 現行保守預留，一個 Extract 最多預留 1、limit=20 的 Map 最多預留 2；
每棵保守界線 60、三棵 180 個預留 credits，**不是實際帳單，也不是准許支出**。
共享 PageSource 的程序上限仍為預設 60，達上限後由來源阻擋 HTTP，不能保證三棵都能完整取得。
DEMO_STAGES 的每棵約 6／三棵約 18 是估計，不能當多節點 BFS 的保證上限；已在 #69 提醒 A。

只由既有 GET `/api/site-ranking?q=...` 按需觸發；一般 `/api/search` 不建樹。
沿用 A 的查詢排名快取（預設 300 秒／256 筆、同查詢併發合併）與共享 PageSource 快取，不新增快取或重試。
PageSource 的 Optional.empty 無法細分封鎖／額度／失敗，故只標「內文未取得」，不推斷失敗原因。
PageSource.status 是程序全域診斷，不將其差值當作某頁／某位使用者的獨立成本。

## API 交接與離線驗收

沿用 model/SiteRanking 的 rootUrl、siteScore、root，不改 A 的 controller/service/model。
2026-12-05：A 的 [#73](https://github.com/DataStructures390/DS_Group12/pull/73) 已交付公開節點的 contentAvailable。
SiteScorer 現在逐層傳入內部旗標，title 保留實際值或空字串，不再附加未取得內文的占位文字。
有效零分頁為 true，取不到／空白內文為 false 且本頁為 0；D 應以欄位呈現狀態。
此為 [#69](https://github.com/DataStructures390/DS_Group12/issues/69) 的 C 轉接收尾，不宣稱完成 UI／真實服務驗收。

SiteTreeTest 涵蓋三層 fixture 的實際 BFS 順序、共享計分、失敗與有效零分、空內文、無子頁、
循環／跨父重複、URL 正規化、跨 host／子網域／危險網址、深度及 20 頁截斷、後序與衰減、前 3 筆、
根去重不補第 4 筆、總分排序／同分、不可變輸出、NoOp、Spring 退讓、按需端點與快取、並行隔離。
所有內容與 URL 都是 fixture／.example；測試不是網路相關性評估或帳單實測。
2026-12-05 的搜尋與 PageSource fixture 已對齊 drama.example；tavily-fixture 加 page fixture
可透過實際搜尋端點取得完整三層樹，無須另注入假 SearchService。整站整合測試會同時核對
根／孫節點可用、unavailable 為 false，以及 leaf 有效零分為 true。

重現：`./mvnw -Dtest=SiteTreeTest test`；完整驗證：`./mvnw clean verify`。
完整數量與交付狀態見 [report.md](report.md) 本次段落。A 真實成本／延遲與 D 展示畫面仍需後續驗收。
