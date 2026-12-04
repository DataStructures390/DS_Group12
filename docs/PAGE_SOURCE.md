# PageSource：給 B／C 的整頁文字與子連結介面

## 使用方式

`PageSource`、`PageContent` 位於 `com.group12.tvsearch.sources`，由 Spring 注入；`new FixturePageSource` 也可供純單元測試使用。沒有新增 Maven 相依。

```java
PageSource source = FixturePageSource.fromClasspath();
Optional<PageContent> page = source.content("https://drama.example/");
List<String> children = source.childLinks("https://drama.example/", 20);
```

`content(url)` 取不到就回 `Optional.empty()`；`childLinks(rootUrl, limit)` 取不到回空清單，不向 B／C 拋出連線、額度或格式例外。空清單也可能代表成功取得一頁但沒有子連結，請配合 `status().problem()` 判讀。

`PageContent(url,title,text)` 的 title 在 Extract 沒提供時為空字串，不從內文猜造；text 保留 Extract 的文字。子連結是 Map 的一層發現結果，不宣稱 Map 已證明 HTML 的直接父子關係；同 host（不含其他子網域）、排除根網址、移除 fragment、去重、保留供應商順序，每次最多 20 個。無效 URL 或 limit<=0 不發請求。

## 設定

| 設定 | 預設 | 說明 |
|---|---|---|
| `search.page.provider` | `none` | `none`／`fixture`／`tavily-live`；環境變數 `PAGE_SOURCE_PROVIDER` |
| `search.page.tavily.max-credits` | `60` | 每次啟動共用 Extract／Map 的保守預留上限；`PAGE_TAVILY_MAX_CREDITS` |
| `search.page.tavily.timeout-seconds` | `15` | 本機 HTTP 完整回應等待期限，逾時取消、不重試 |
| `search.page.cache-seconds` | `300` | 有界記憶體 TTL；0 關閉，期限不隨讀取延長 |
| `search.page.cache-capacity` | `256` | content 與 childLinks 各自的上限；同鍵併發共用一次載入 |

`none` 不需要金鑰、不會連網；`fixture` 讀 `src/main/resources/fixtures/page-source-fixture.json`。fixture 根為 `https://drama.example/`，共 3 層：根 → series → breaking-bad／dark，另有 leaf 無子連結、unavailable 取不到內容；內文與標題標 [假資料]，全部網址是 .example。

`tavily-live` 只讀 `TAVILY_API_KEY`。建立 bean 或啟動應用不發請求；只有呼叫 content／childLinks 才可能送出 API 請求。本 PR 沒有搜尋流程、排名、網站樹端點或前端接線，預設 none。

## 官方 API 與 credits

2026-12-03 核對官方 [Extract](https://docs.tavily.com/documentation/api-reference/endpoint/extract) 與 [Map](https://docs.tavily.com/documentation/api-reference/endpoint/map)：

- Extract：POST `/extract`，一次一個 URL，extract_depth=basic、format=text，不提供 query（避免只取重新排序的片段）。
- Map：POST `/map`，max_depth=1、max_breadth／limit<=20、allow_external=false，指定同 host。Map 沒有 search_depth=basic 參數；不提供 instructions，因此使用一般價而非指令加價。
- 兩者都送 include_usage=true，Bearer 驗證、固定 API 端點、無分頁、不跟隨 HTTP 重新導向、不直接抓網站，403／429／其他錯誤均不重試。診斷不含金鑰或上游回應內容。
- 官方計價：Extract basic 每 5 個成功 URL 為 1 credit；Map 無 instructions 時每 10 個成功頁為 1 credit。官方 usage.credits 可能因累積尚未達 5／10 而回 0，不能因 0 就認定沒有成本。
- 為避免併發或未知失敗成本突破 60，上限採**保守預留**：每個單 URL Extract 預留 1，Map 預留 ceil(limit/10)。發送前原子預留；失敗、逾時或 usage=0 不退回。因此可能比實際 credits 更早停止，不能拿預留數宣稱帳單消耗。
- `status()` 是程序全域診斷：requests、reservedCredits、maxCredits、reportedCredits、usageReports、problem。reportedCredits 只加總實際取得的 usage 回報；usageReports=0 表示尚未取得用量資料，不能當真實用量為 0。problem 為最近操作／目前設定與額度原因，不是每一個併發請求的獨立錯誤。
- content 快取鍵為正規化 URL；childLinks 鍵另含 limit（最大 20）。成功內容與成功空子連結快取；失敗不快取。同鍵命中不預留 credits／不新增 HTTP。額度用完仍可讀到未過期快取。

## 驗證範圍

全部自動測試使用 .example 自寫內容、fixture 與 loopback 假 API。包含型別／格式、HTTP 錯誤不重試、逾時涵蓋 response body、取消／中斷、額度競爭、快取期限／併發及無金鑰啟動。沒有連真實 Tavily，未宣稱 Extract／Map 真實品質、延遲或帳單已驗收。

B 可先用 PageContent.text 統計相關詞；C 可用 childLinks 做自己的 BFS。網站樹的深度、跨頁去重、網站加總分數與按鈕觸發由 C／後續整合處理。本 PR 不實作這些搜尋行為。

## 2026-12-05：Breaking Bad 搜尋 fixture 對齊與 SiteNode 可用性

`tavily-fixture` 的 Breaking Bad 去重後 5 個有效網址對應既有可讀頁：根、series、series/breaking-bad、series/dark、leaf。PageSource 保留原本 6 頁、所有連結與順序；unavailable 仍為 null，leaf 仍有內容但無子連結且不命中 Breaking Bad（有效的零分頁）。只豐富可讀頁文字，raw_content 與對應 PageSource.text 一致。

所有新增文字標 [假資料]，使用虛構人物／場景與 performer、character、setting、theme 等通用欄位詞，並非真實演出關係、劇情或評論。多頁共同詞用來驗證「出現於幾個不同網頁」，不把單頁重複次數當 pageCount。Brave 是獨立 fixture，保留既有假論壇／影評／平台分類案例；Tavily 的分類測試改用仍保留的中文影評案例，沒有為 drama.example 人工提高來源分數。

Issue #69：`SiteNode(url,title,pageScore,children,contentAvailable)` 增加 JSON boolean；原 4 參數建構子保留並預設 true。false 用來明確表示沒有取得內文，不能靠 pageScore=0 推斷（有內容也可能 0 分）。本分支沒有改 C 的 sitetree，C 需自行在建節點時傳入實際可用性。

C 的 #70 已合併，FixtureSiteRankingIntegrationTest 現在使用 C 的實際 SiteScorer／SiteTreeBuilder 與 A 的 fixture，只用測試替身提供 B 的相關詞。C 的 SiteTreeTest 不修改；沿用原六頁的 BFS、取不到頁與有內容但零分頁契約。C 內部有自己的可用性節點，但 toApi 仍呼叫 A 的舊四參數建構子，因此 API 目前 contentAvailable 預設 true，取不到頁仍由標題提示與 0 分標示；C 之後需自行把內部旗標傳入新 DTO。本分支不改 C，模型測試另驗證顯式 false 的 JSON。啟用 raw-content=true、TMDB=false、AI=none，全程離線。

先前分支的 685 個測試僅涵蓋 #70 合併前狀態；本次 rebase 後的完整驗證以最新交付數量為準。

Rebase 到 main 7707702（含 #70、#71）後執行 .\mvnw.cmd clean verify：700 個測試全通過，0 failures／errors／skipped；其中 C 的 SiteTreeTest 15 個全通過，C 的程式與測試未修改。全程離線。
