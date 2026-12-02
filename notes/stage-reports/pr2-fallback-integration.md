# PR 2 真實實測紀錄

日期：2026-12-02（Asia/Taipei）。模式 popular、Brave live、Gemini（gemini-3.5-flash-lite）、TMDB；TTL 300 秒。
最後一輪實測 commit：`5d46c766f960cb3d5cf804a956d96345d60d2da3`（Java 程式碼為 `6da2ebe`；該 merge 僅同步 B 文件）。後續只修正空結果提示文案並更新本報告。
本表記錄實際執行，不代表人工相關性評估通過；沒有保存金鑰、服務原始回應或摘要全文。

## 本機資料庫

找到既有 `C:/Users/Allison/SceneAtlas_demo/DS_Group12/data/tmdb-popular.sqlite`。
以 SQLite backup 在 repo 外的 `C:/Users/Allison/tvsearch-data/pr2-tmdb-popular.sqlite` 建立獨立備份供實測，原檔保留。
既有紀錄：500 部 ACCEPTED、382 部 REJECTED、11 部 PENDING；建立日期 2026-11-16，六個月有效期至 2027-05-16。
本次沒有重新匯入：新增匯入成功 0／失敗 0；既有 500 部可讀。此舊資料庫未匯入譯名表，搜尋另使用 B 已查核別名；沒有宣稱完成 500 部譯名匯入。

## 服務診斷與執行順序

第一輪 16 題加 2 個快取檢查，共 18 次 Brave 請求皆為 HTTP 422；額外一次安全診斷確認 `SUBSCRIPTION_TOKEN_INVALID`。AI 0 次。
另一次瀏覽器畫面驗收使用 1 次 Brave，呈現錯誤但保留 TMDB 10 部演員作品。
A 更新 Brave 金鑰後，重新載入程序，第二輪請求上限設 52，使兩輪、診斷及畫面合計不超過原先 72 個網頁請求。
第二輪 Brave 正常；Gemini 回金鑰驗證失敗（401／403），12 次 AI 額度已用完。AI 錯誤明確回報，不假稱空結果，也不自動重試。
A 更新 Gemini 金鑰並允許追加最多 12 次 AI；先發 1 次安全診斷確認可用，餘下程序 AI 上限 11。
因重啟會清空記憶體快取，A 另允許追加最多 35 次網頁請求，總上限從 72 改為 107；最後一輪程序上限 54。產品預設 30 次與服務後台設定均未更動。

## 最後一輪：Issue 六題＋挑戰十題

階段編號：1 ORIGINAL → 2 ALIASES → 3 ACTOR → 4 RELATED_TERMS → 5 AI_SUGGEST → 6 VERIFY。
快照命中的階段是原快照最後階段，本次沒有重新走流程。請求數只計這次 `/api/search`，順序為網頁／AI／TMDB；不含瀏覽器另查 `/api/series` 的請求。
前 5 筆只列正式結果；AI 候選若有，另外列出，避免混作已確認結果。

| 案例 | 查詢 | AI 實際呼叫 | 最後階段 | 正式前 5 筆：來源／網址 | AI 候選前 5 筆（獨立區） | 網頁／AI／TMDB | 快取命中 | 狀態／秒 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Issue-1 | Breaking Bad | 否 | 1 ORIGINAL | 1. BRAVE — <https://en.wikipedia.org/wiki/Breaking_Bad><br>2. BRAVE — <https://en.wikipedia.org/wiki/Breaking_Bad_(franchise)><br>3. BRAVE — <https://en.wikipedia.org/wiki/Breaking_Bad_season_1><br>4. BRAVE — <https://www.themoviedb.org/tv/1396-breaking-bad?language=en-US><br>5. BRAVE — <https://www.rottentomatoes.com/tv/breaking_bad/s01> | 無 | 1／0／0 | 0 | RESULTS／1.31 |
| Issue-2 | 絕命毒師 | 否 | 1 ORIGINAL | 1. BRAVE — <https://zh.wikipedia.org/zh-hant/%E7%B5%95%E5%91%BD%E6%AF%92%E5%B8%AB><br>2. BRAVE — <https://www.amenito.com/wikipedia/wiki/%E7%B5%95%E5%91%BD%E6%AF%92%E5%B8%AB><br>3. BRAVE — <https://www.netflix.com/hk/title/70143836><br>4. BRAVE — <https://philomedium.com/blog/82796><br>5. BRAVE — <https://vocus.cc/article/65f61f4cfd8978000176b9e9> | 無 | 1／0／0 | 0 | RESULTS／0.31 |
| Issue-3 | Bryan Cranston | 否 | 3 ACTOR | 1. BRAVE — <https://en.wikipedia.org/wiki/Your_Honor_(American_TV_series)><br>2. BRAVE — <https://www.imdb.com/title/tt7440726/><br>3. BRAVE — <https://www.imdb.com/title/tt7440726/characters/nm0400625><br>4. BRAVE — <https://www.metacritic.com/tv/your-honor/credits/><br>5. BRAVE — <https://www.rottentomatoes.com/tv/your_honor_2020> | 無 | 4／0／3 | 0 | RESULTS／2.8 |
| Issue-4 | 獄方 | 是 | 6 VERIFY | 無正式結果 | 無 | 6／1／3 | 0 | NO_RESULTS／4.8 |
| Issue-5 | 芒果 | 是 | 6 VERIFY | 無正式結果 | 無 | 6／1／3 | 0 | NO_RESULTS／4.36 |
| Issue-6 | 一個化學老師開始販毒 | 是 | 6 VERIFY | 無正式結果 | 可能是：Breaking Bad（AI 推測）：<br>1. BRAVE — <https://en.wikipedia.org/wiki/Breaking_Bad><br>2. BRAVE — <https://en.wikipedia.org/wiki/Breaking_Bad_(franchise)><br>3. BRAVE — <https://en.wikipedia.org/wiki/Breaking_Bad_season_1> | 3／1／1 | 1 | AI_CANDIDATES／1.7 |
| Challenge-1 | 獄方 | 否 | 6 VERIFY（快照） | 無正式結果 | 無 | 0／0／0 | 1 | NO_RESULTS／0.03 |
| Challenge-2 | 芒果 | 否 | 6 VERIFY（快照） | 無正式結果 | 無 | 0／0／0 | 1 | NO_RESULTS／0.03 |
| Challenge-3 | 一個化學老師開始販毒 | 否 | 6 VERIFY（快照） | 無正式結果 | 可能是：Breaking Bad（AI 推測）：<br>1. BRAVE — <https://en.wikipedia.org/wiki/Breaking_Bad><br>2. BRAVE — <https://en.wikipedia.org/wiki/Breaking_Bad_(franchise)><br>3. BRAVE — <https://en.wikipedia.org/wiki/Breaking_Bad_season_1> | 0／0／0 | 1 | AI_CANDIDATES／0.03 |
| Challenge-4 | Braking Bad | 是 | 6 VERIFY | 無正式結果 | 可能是：Breaking Bad（AI 推測）：<br>1. BRAVE — <https://en.wikipedia.org/wiki/Breaking_Bad><br>2. BRAVE — <https://en.wikipedia.org/wiki/Breaking_Bad_(franchise)><br>3. BRAVE — <https://en.wikipedia.org/wiki/Breaking_Bad_season_1> | 3／1／1 | 1 | AI_CANDIDATES／2.05 |
| Challenge-5 | 郁方 | 是 | 5 AI_SUGGEST | 無正式結果 | 無 | 3／1／4 | 0 | NO_RESULTS／2.23 |
| Challenge-6 | Bryan Cranston | 否 | 3 ACTOR（快照） | 1. BRAVE — <https://en.wikipedia.org/wiki/Your_Honor_(American_TV_series)><br>2. BRAVE — <https://www.imdb.com/title/tt7440726/><br>3. BRAVE — <https://www.imdb.com/title/tt7440726/characters/nm0400625><br>4. BRAVE — <https://www.metacritic.com/tv/your-honor/credits/><br>5. BRAVE — <https://www.rottentomatoes.com/tv/your_honor_2020> | 無 | 0／0／0 | 1 | RESULTS／0.03 |
| Challenge-7 | 老白 | 是 | 6 VERIFY | 無正式結果 | 可能是：絕命毒師（AI 推測）：<br>1. BRAVE — <https://zh.wikipedia.org/zh-hant/%E7%B5%95%E5%91%BD%E6%AF%92%E5%B8%AB><br>2. BRAVE — <https://www.amenito.com/wikipedia/wiki/%E7%B5%95%E5%91%BD%E6%AF%92%E5%B8%AB><br>3. BRAVE — <https://www.netflix.com/hk/title/70143836> | 3／1／3 | 1 | AI_CANDIDATES／2.36 |
| Challenge-8 | 一個小鎮裡小孩失蹤 | 是 | 6 VERIFY | 無正式結果 | 可能是：怪奇物語（AI 推測）：<br>1. BRAVE — <https://zh.wikipedia.org/zh-hant/%E6%80%AA%E5%A5%87%E7%89%A9%E8%AA%9E><br>2. BRAVE — <https://zh.wikipedia.org/zh-hant/%E6%80%AA%E5%A5%87%E7%89%A9%E8%AA%9E_(%E7%AC%AC%E4%B8%80%E5%AD%A3)><br>3. BRAVE — <https://zh.wikipedia.org/zh-hant/%E6%80%AA%E5%A5%87%E7%89%A9%E8%AA%9E%E8%A7%92%E8%89%B2%E5%88%97%E8%A1%A8> | 4／1／1 | 0 | AI_CANDIDATES／2.73 |
| Challenge-9 | 進擊的巨人 | 是 | 5 AI_SUGGEST | 無正式結果 | 無 | 3／1／1 | 0 | NO_RESULTS／1.89 |
| Challenge-10 | 不存在的影集測試詞C2026 | 是 | 5 AI_SUGGEST | 無正式結果 | 無 | 3／1／1 | 0 | NO_RESULTS／2.08 |

## 真實快取檢查

| 檢查 | 網頁／AI／TMDB | 快照命中 | 狀態 |
| --- | --- | --- | --- |
| Cache-repeat | 0／0／0 | True | RESULTS |
| Cache-category | 0／0／0 | True | RESULTS |

最後一輪合計：網頁 40、AI 9、TMDB 21；加上前輪／診斷／畫面，網頁總計 93／107，AI 總計 22／24。

Bryan Cranston 在 API 兩次對照都列出 10 部作品，包含 TMDB TV ID 1396 的絕命毒師；第二次為快照命中，無額外請求。
最後一輪沒有 PROVIDER_ERROR。NO_RESULTS 表示沒有取得可驗證結果，不代表已證明該作品不存在。AI 候選仍是推測，不能當作人工判斷的唯一正確答案。
人工相關性、候選正確性與參演關係的評估仍交由 D，未用程式分數代替人工判斷。

## 前端最小呈現

已顯示演員 10 部清單、同名選擇入口、參演標籤、補救 trace 與本次實際請求數。D 之後可整個重新設計。
截圖是 Brave 金鑰更新前的真實失敗畫面，清楚顯示 HTTP 422 與 TMDB 演員清單，不作成功網頁搜尋的證據。
![演員與服務失敗狀態](pr2-actor-provider-error.jpg)
