# Your Honor 空結果：A 的候選身分接線修正

## 離線找到的原因

#63 的 Your Honor 原查詢與相關詞都沒有正式結果，AI 清理後候選 0；並未出現 #58 的同名待確認補充。讀取該次既有資料庫的 original_title 亦找不到 Your Honor。這些只是既有紀錄的只讀檢查，本次沒有再次呼叫真實服務。

離線用合成的 Your Honor 2018 KR／2020 US 候選與 .example 頁面重現：

1. A 的 FallbackIntegration 只從本地 catalog 取得 known 身分，原查詢沒有先做 TMDB 精確名稱候選查詢。
2. 原查詢階段的 ResultVerifier 因沒有 expected identity 直接 REJECT，尚未進同名 PENDING；放寬 #58 不會補出缺少的身分，反而可能誤收。
3. AI 就算回傳原字串 Your Honor，C 的 AiSuggestions.clean 會去重原查詢，避免無限重查，因此候選可為 0。這是正常保護，本 PR 不改 C。
4. A 的舊 TmdbClient.resolveSeries 只有 Optional，HttpTmdbClient 遇多筆精確同名回 empty；單靠這個介面也不能把兩部作品帶給使用者。B 的 VerifiedSeriesResolver 沿用此契約，並非它把候選資料刪壞。

修正前的重現測試預期 AMBIGUOUS、實際 NO_RESULTS；另一個診斷測試證明缺身分是 REJECT、pendingReasons 為空。只改 A，不改 B 的 alias/person/VerifiedSeriesResolver 或 C 的 fallback/。

## 新行為與使用者選擇

- 新增只讀 TmdbClient.seriesCandidates：一頁、精確名稱、最多 20 筆、去重 ID，保留年份／國家及候選是否完整；錯誤不重試，不回傳原始回應。
- 新增 SeriesCandidate 與 SearchResponse.seriesCandidates。遇到多部同名，Search API 回 AMBIGUOUS，沿用「請補國家或年份」說明，在 message 直接列可重搜文字，例如 `Your Honor (2018 KR)`、`Your Honor (2020 US)`，不是空白 NO_RESULTS。現有頁面會顯示 response.message，不需修改 D 的 static/。
- 使用者在原搜尋框輸入所列文字即可選擇；年份或國家仍不唯一、查無符合選擇、候選未完整時，繼續列候選，不選第一筆。不把此清單當已驗證網頁結果，也不冒稱已做專用下拉選單。
- 選定唯一外部候選後，仍按 ID 取得 scope-checked 影集資料，比對 ID／名稱／國家。已查核的本地候選可直接沿用 catalog 身分，不必連線。未驗證的影集不直接進正式結果。
- 網頁用原劇名搜尋，驗證明確綁定所選 TV ID；所有同名候選都註冊進本次驗證器，缺少區別證據維持待確認、錯年份不通過。沒有放寬 #58。
- 原輸入字串是快照 key 的一部分，2018／2020 選擇分開快取；同名候選也會保留在快照中。

此修正處理 /api/search 的候選與選擇。獨立 /api/series metadata 面板仍沿用原保守 resolver；沒有變更 B 的 resolver、沒有更改前端版面。API 提供結構化候選給後續呈現，現有使用者可透過訊息中的完整選擇文字重搜。

## 次數與邊界

本地認不出的查詢在進 actor／AI 前最多多 1 次 search/tv；A/demo-prep 將範圍查核移至同名判斷前，每個精確候選最多 1 次 details（搜尋一頁最多 20 筆，因此前置辨識最多 21 個 TMDB 請求）。同次選定時重用已查核 details，不再查一次；符合範圍的多部同名未選時不送網頁搜尋或 AI。這些是 TMDB metadata 請求，不是 Tavily credits。本地已辨識的單一作品、明確 personId 演員選擇及 provider=none 的路徑維持原行為。TMDB 暫時失敗回 PROVIDER_ERROR，不當作無結果、不隱藏重試；診斷只記原因。

候選頁數大於 1／無法確認完整時不自動選擇，避免把一頁當完整全集。缺年份或國家時可能需要更多資訊，不猜造資料。外部候選的年代／國別依服務資料；不以本次合成測試斷言真實 Your Honor 的完整版本清單。

## 離線驗證

全部使用 fake identities（9002018／9002020 等）、[假資料] 頁面、.example URL 與 loopback 假 TMDB，沒有真實 Tavily／Gemini／TMDB 呼叫或新別名資料。覆蓋公開搜尋 API、候選清單、依所列文字選擇、年份／國家不符、同年不同國、候選未完整、錯 ID、壞日期／國別、失敗不重試、快照與選後缺年份不放行。

main 基準為 639 個測試；本分支執行 `.\mvnw.cmd clean verify`：653 個測試，0 failures、0 errors、0 skipped，BUILD SUCCESS。本次沒有開 PR 或合併，由 Claude 審查與開 PR。


## A/demo-prep 的離線回歸補強

修正前單一動畫／實境候選可被 details 排除，但多筆候選在查 details 前就回 AMBIGUOUS，可能擋住 Bryan Cranston 演員路徑或獄方／芒果的 AI 補救。新流程先逐筆沿用 resolveSeriesById 的 Scripted／Miniseries 與非 Animation／Documentary／Reality／Talk／News 範圍查核，再決定同名；沒有合格候選就繼續演員／AI，候選頁不完整且仍有合格作品時不自動選第一筆。本地已查核 catalog 不新增請求，故障仍誠實回報且不重試；不改 B／C 的規則。

新測試均為合成候選、.example 頁面與 loopback TMDB；沒有宣稱真實服務確實存在名為獄方／芒果的動畫或實境作品。涵蓋演員路徑、單筆／多筆範圍外作品、混合候選、未完整清單及實際 HttpTmdbClient 的範圍判斷。


本分支開工基準 clean verify：657 個測試；完成後 clean verify：670 個測試，0 failures／errors／skipped。離線 fixture 本機 API 檢查：Breaking Bad 回 RESULTS、11 筆結果（其中 6 筆 Tavily 均帶 keywordEvidence 與 originalRank），AI／TMDB 請求均為 0；切換分類命中快照，新增網頁／AI／TMDB 請求均為 0。僅本機 loopback 與假資料，真實服務呼叫 0 次。使用 Codex 完成程式、測試與文件；未修改 B／C／D，未開 PR 或合併。
