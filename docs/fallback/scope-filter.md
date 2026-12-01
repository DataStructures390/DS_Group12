# C 第一步：ScopeFilter 範圍過濾

對應 P2-06；分支 `C/scope-filter`。此模組可獨立測試，尚未接入網站。

## 先理解輸入與輸出

`SearchResult` 是一筆搜尋結果。`ScopeFilter.evaluate(result)` 回傳判斷與理由，
不改動原始標題、摘要、網址、分數或分類，也不讀網頁、不呼叫 API。

| action | 意義 | 整合時如何處理 |
| --- | --- | --- |
| KEEP | 標題或摘要有影集類型線索 | 保留，但仍需確認查詢相關性與作品身分 |
| EXCLUDE | 標題或摘要明確標示範圍外類型 | 排除，保留 reason 供紀錄 |
| REVIEW | 證據不足或互相矛盾 | 不直接刪除；留給後續驗證，也不能直接算作已確認結果 |

三種 action 是這版 C 模組的介面設計，不是已新增的 API 狀態。需要 A 整合、D 配合顯示。
`reason` 是穩定的列舉值，`reason.message()` 是繁體中文說明。

## 判斷順序與規則

1. 用 NFKC 統一全形字元，並將英文轉成小寫。
2. 檢查範圍外標示：
   - 電影：`(電影)`、`(2005年電影)`、`(2020 film)`、`[電影]` 等明確標籤。
   - 動畫：`(動畫)`、`(動畫影集)`、`(animated TV series)`、`anime series` 等。
   - 綜藝：`綜藝節目`、`综艺节目`、`variety show`。
   - 實境：`實境節目`、`真人秀`、`reality show/series` 等。
   - 遊戲：`遊戲攻略`、`游戏攻略`、`(video game)` 等。
   - 商品：`周邊商品購買`、`商品售價`、`buy merchandise` 等交易線索。
3. 同時有獨立的影集標示與範圍外標示，回傳 REVIEW，避免誤刪比較文章。
4. 有 `電視劇`、`真人影集`、`迷你劇`、`TV series` 等線索，回傳 KEEP。
5. 其他結果回傳 REVIEW。討論分類另附「不因缺少劇名而刪除」的理由。

本版使用標題、摘要與既有分類，沒有加入未經驗證的真人劇名黑白名單。
一般性的「電影感」「片頭動畫」不觸發電影／動畫排除。

2026-12-01 加入摘要判斷，讀取既有 `SearchResult.snippet`，不直接依賴 Tavily：

- 只接受句首主詞是該標題、`《該標題》`，或「本作／本劇／本頁／This work」等自述。
- 例如「《Harbor Lights》是一部電影。」排除；「本作是真人影集。」保留。
- 只認出目前列出的中英文類型與簡單句型；否定、比較、不確定或問句不作類型證據。
- 提到另一部作品的句子不會用來分類本頁。「這篇影評比較電影與影集」也不會直接排除。
- 若標題與摘要的一般保留／排除方向互相矛盾，或摘要同時自述為影集與電影，回傳 REVIEW。
- 摘要不能消除標題原有的比較／衝突；摘要為空時沿用標題判斷。

這是規則判斷，不是自然語言理解。指代詞可能指錯作品；縮略、引用與長句仍可能誤判。
摘要帶國家／年份或其他修飾語、不同語言、空白格式等未支援句型可能漏判。
A 仍需確認 Tavily `content` 到 `snippet` 的轉換與可使用範圍；本分支沒有聲稱已完成 Tavily 串接。

## 限制與誤判風險

- 這是第一層啟發式篩選，不是完整分類器，也不會辨識作品 ID。
- 「進擊的巨人（動畫）」會排除；只有「進擊的巨人」則標為 REVIEW，不靠記憶猜測。
- 「芒果的營養成分」也為 REVIEW；待後續相關性／身分驗證，不能因網頁很多就認定已找到影集。
- 一般 TV series 仍可能是未標出類型的動畫、綜藝或實境節目；KEEP 不等於驗證成功。
- 未列出的語言、不同標籤格式會漏判，交給 REVIEW；多主題頁也可能被類型詞誤判。
- 既有分類大多由網域推導；PTT、Dcard、Reddit 或百科網域都不保證內容是目標影集。
- 尚未取得逐筆對應的 TMDB 類型證據；需要擴充共用資料時，由 A 協調。不能把查詢作品的類型套給所有同名網頁。

## 跟著操作

在專案根目錄執行（macOS）：

```bash
./mvnw -Dtest=ScopeFilterTest test
./mvnw clean verify
```

若在本次 Codex 沙箱執行，使用已下載的暫存快取：

```bash
MAVEN_USER_HOME=/private/tmp/dramaradar-maven ./mvnw -B --no-transfer-progress \
  -Dmaven.repo.local=/private/tmp/dramaradar-m2 -Dtest=ScopeFilterTest test
```

測試先寫 10 筆保留與 10 筆排除，再加入無劇名討論、類型衝突、誤判、全形字元等案例。
全部為 `.example` 假網址、`[假資料]` 標題，不連外網。測試檔的案例不是影集來源證據。

2026-11-30 本機實測（Java 25.0.2，編譯目標 Java 17）：修改前 `clean verify`
224 筆通過；新增 ScopeFilter 測試 31 筆，最終 `clean verify` 共 255 筆通過，
失敗／錯誤／略過皆為 0。這是功能測試結果，不是實際網頁分類準確率。

2026-12-01 摘要功能：修改前 255 筆通過；先加入測試，確認舊邏輯有 17 筆失敗後實作，
再補齊反例。最終 ScopeFilter 共 65 筆、完整 `clean verify` 共 289 筆通過，
失敗／錯誤／略過皆為 0。人工檢查表 8 筆已由目前程式產生，待使用者檢查。

## 給 A 的接法

```java
var filter = new ScopeFilter();
var decision = filter.evaluate(result);
// EXCLUDE 才排除；REVIEW 留給後續驗證；KEEP 仍需要相關性驗證。
```

應在最終 Top-K 之前處理原查詢及補救查詢的候選，並保留判斷紀錄。
本分支沒有修改 A 的 `DefaultSearchService`、`SearchResponse`，也沒有修改 D 的前端。
因此目前網站行為不變；網頁驗收與截圖要在 A 接入後完成，不能拿單元測試代替。

## 人工檢查

完成建置後，在專案根目錄執行：

```bash
java --class-path target/classes docs/fallback/ScopeFilterReview.java
```

此程式用 8 筆自寫假資料執行目前的過濾器，產生 `target/scope-filter-review.md`。
請人工填寫每筆判斷是否合理及原因；目前均標為「待填」，沒有假稱已人工驗收。
`target/` 是建置輸出，`clean` 會移除；需要時用上述指令重新產生。
