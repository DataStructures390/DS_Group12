# Tavily 整頁文字開啟：題庫與開／關對照實測

日期：2026-12-03（Asia/Taipei）。本分支只新增這份報告，沒有程式、設定、題庫或資料庫變更。題庫記錄格式延用 #59 的 `2026-12-03-tavily-fallback-main-live.md`。

## 版本、資料與固定設定

- 固定 main：`6fa72787c61cb515b14efc39495ef9f7fe11fd85`，包含 #56～#62（PageSource、整頁 K、同名驗證及 K 尺度修正）。未使用上輪本機未提交的驗證器原稿；舊稿保留於具名 stash，沒有混入本分支。
- 本分支：`A/tavily-raw-live-report`；只提交 `notes/stage-reports/2026-12-03-tavily-raw-content-live.md`。
- 主要模式設 `TAVILY_INCLUDE_RAW_CONTENT=true`；對照模式 false。兩者為 Tavily live、basic、include_domains=ptt.cc,dcard.tw／prefer，沒有呼叫 Brave、Extract 或 Map；page provider 為預設 none。
- popular 集合、本地虛構 demo 關閉、TMDB 開啟；Gemini `gemini-3.5-flash-lite`、thinking minimal，提示不變。這些沿用 #59 的實測設定；沒有改程式預設值。
- 最低分 45、足夠結果 3、最多 6 次邏輯搜尋、別名最多 1、相關詞最多 2、整體期限 60 秒；Tavily HTTP 預設 5 秒、AI 10 秒。快取 TTL 300 秒、容量 256。全部 API 查詢 limit=5、分類未指定、不另呼叫 /api/series。
- 既有 repo 外資料庫 `~/tvsearch-data/pr2-tmdb-popular.sqlite`，500 部；不重新匯入。執行前後 SHA-256 均為 `35570f88a800e42396617f19c00b341945f016b67f30a3f1ef5d5f2d7d5321b3`。
- 所有金鑰只傳入執行程序的環境變數；不寫入啟動參數、報告或檔案。只記專案診斷、名稱／ID、網址、分數與計數，不保存供應商原始回應、文章／摘要全文或資料庫。

## 執行順序、時間與額度

1. ON 程序冷啟動，先執行指定的 10 題比較，再執行 challenge 10 題＋evaluation 16 題；共 36 次 /api/search。比較本身沒有完整快照命中，Bryan Cranston 的其中一個劇名搜尋會重用先前 Your Honor 的網頁快取。
2. ON 完成後停止程序，OFF 另冷啟動，只跑相同順序的 10 題比較；不讓兩個程序同時發出付費請求。OFF 的 Tavily 上限只給剩餘 29、AI 只給剩餘 13；沒有重置本輪總上限。
3. 26 題中 Bryan Cranston、進擊的巨人與重複題可重用先前快照；表內逐筆標示。這不是 26 次獨立冷查詢，也不能把它與 #59 的總請求差異歸因於整頁功能節費。

ON：2026-12-03T18:08:55.601448+08:00 ～ 2026-12-03T18:12:05.243880+08:00；OFF：2026-12-03T18:13:37.321344+08:00 ～ 2026-12-03T18:14:32.235454+08:00。

每個付費查詢前後都讀取本機 `/api/collection`，從 message 的「本次啟動已用 N／上限」取實際 CallBudget 用量，並與每題 diagnostics.webRequests 對帳。

| 階段 | /api/search 次數 | Tavily 請求／本輪保守 credits | AI 請求 | TMDB 請求 | /api/collection 的 used／limit |
|---|---:|---:|---:|---:|---|
| ON：10 題比較 | 10 | 19 | 3 | 6 | ON 程序由 0／100 到 19／100 |
| ON：26 題 | 26 | 52 | 14 | 30 | ON 程序最後 71／100 |
| OFF：10 題比較 | 10 | 18 | 3 | 6 | 新程序由 0／29 到 18／29 |
| **合計** | **46** | **89／100** | **20／30** | **42** | **71＋18＝89** |

CallBudget 計的是送出嘗試，逾時也計入。本輪只有固定 basic Search，按每次 1 credit 保守計入授權上限；沒有把失敗退款、沒有追加額度。`/api/collection` 不是 Tavily 後台帳單，也不提供 Search 的 usage.credits；因此不聲稱已核對後台實際扣款。Extract／Map 為 0。額度未耗盡，但指定實測已完成，停止於此。

OFF 有兩筆服務失敗：怪奇物語 心得是 **AI HTTP 503**（已用 3 次 Tavily、1 次 AI）；Westworld 是 **Tavily 逾時或連線失敗**（1 次 Tavily、0 AI、約 5 秒）。均沒有重試。Westworld 仍保留 1 筆本地結果，並明確回 PROVIDER_ERROR，沒有冒稱完整成功。

## 26 題：ON 題庫結果

最後階段取 C 的 DONE 之前最後一個有效階段；A 可能在 DONE 後追加待確認診斷，這些不當成 C 又走了一次 VERIFY。快照列顯示的是原快照的最後階段，本次 AI=0；不表示原快照沒用過 AI。
請求數為網頁／AI／TMDB；快取欄為「完整快照／網頁或快照命中數」。前五筆只列實際取得，不補到五筆；正式與 AI 推測分開。C 計數按各步加總，同頁可能重複檢查，不是全程去重頁數。

| 案例 | 查詢 | 本次 AI | 最後階段 | 正式前 5 筆來源／網址 | AI 推測獨立區 | 網頁／AI／TMDB | 快照／命中數 | 狀態／秒 | C 拒絕診斷加總 |
|---|---|---|---|---|---|---|---|---|---|---|
| Challenge-1 | 獄方 | 是 | 5 AI_SUGGEST | 無 | 無 | 3／1／1 | 否／0 | NO_RESULTS／7.641 | 無效網址 0；分類不符 0；範圍排除 2；重複 0；低於分數門檻 65；身分／相關性未通過 23；通過 0 |
| Challenge-2 | 芒果 | 是 | 5 AI_SUGGEST | 無 | 無 | 3／1／1 | 否／0 | NO_RESULTS／9.125 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 57；身分／相關性未通過 31；通過 0 |
| Challenge-3 | 一個化學老師開始販毒 | 是 | 6 VERIFY | 無 | 可能是：Breaking Bad（AI 推測）：Breaking Bad（參演：未提供確認標籤）<br>1. TAVILY — <https://www.rottentomatoes.com/tv/breaking_bad><br>2. TAVILY — <https://m.imdb.com/title/tt0903747><br>3. TAVILY — <https://www.netflix.com/title/70143836> | 3／1／1 | 否／1 | AI_CANDIDATES／6.657 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 83；身分／相關性未通過 6；通過 13 |
| Challenge-4 | Braking Bad | 是 | 6 VERIFY | 無 | 可能是：Breaking Bad（AI 推測）：Breaking Bad（參演：未提供確認標籤）<br>1. TAVILY — <https://www.rottentomatoes.com/tv/breaking_bad><br>2. TAVILY — <https://m.imdb.com/title/tt0903747><br>3. TAVILY — <https://www.netflix.com/title/70143836> | 3／1／1 | 否／1 | AI_CANDIDATES／6.578 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 59；身分／相關性未通過 31；通過 13 |
| Challenge-5 | 郁方 | 是 | 5 AI_SUGGEST | 無 | 無 | 3／1／4 | 否／0 | NO_RESULTS／8.937 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 56；身分／相關性未通過 33；通過 0 |
| Challenge-6 | Bryan Cranston | 否（快照） | 3 ACTOR（快照） | 1. TAVILY — <https://m.imdb.com/title/tt7440726><br>2. TAVILY — <https://www.rottentomatoes.com/tv/your_honor_2020><br>3. TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1613401895.A.D38.html><br>4. TAVILY — <https://tv.apple.com/se/show/your-honor/umc.cmc.1dmuuj2ejlx54k7nr5uvhos4a><br>5. TAVILY — <https://www.flashback.org/t3287947> | 無 | 0／0／0 | 是／1 | RESULTS／0.015 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 111；身分／相關性未通過 17；通過 10 |
| Challenge-7 | 老白 | 是 | 6 VERIFY | 無 | 可能是：Breaking Bad（AI 推測）：Breaking Bad（參演：未提供確認標籤）<br>1. TAVILY — <https://www.rottentomatoes.com/tv/breaking_bad><br>2. TAVILY — <https://m.imdb.com/title/tt0903747><br>3. TAVILY — <https://www.netflix.com/title/70143836> | 3／1／3 | 否／1 | AI_CANDIDATES／6.906 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 55；身分／相關性未通過 37；通過 13 |
| Challenge-8 | 一個小鎮裡小孩失蹤 | 是 | 6 VERIFY | 無 | 可能是：Stranger Things（AI 推測）：Stranger Things（參演：未提供確認標籤）<br>1. TAVILY — <https://m.imdb.com/title/tt4574334><br>2. TAVILY — <https://collider.com/stranger-things-other-worlds-spin-off-release-window-2028><br>3. TAVILY — <https://www.netflix.com/title/80057281> | 3／1／1 | 否／1 | AI_CANDIDATES／6.094 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 90；身分／相關性未通過 5；通過 9 |
| Challenge-9 | 進擊的巨人 | 否（快照） | 5 AI_SUGGEST（快照） | 無 | 無 | 0／0／0 | 是／1 | NO_RESULTS／0.032 | 無效網址 0；分類不符 0；範圍排除 1；重複 0；低於分數門檻 51；身分／相關性未通過 34；通過 0 |
| Challenge-10 | 不存在的影集測試詞C2026 | 是 | 5 AI_SUGGEST | 無 | 無 | 3／1／1 | 否／0 | NO_RESULTS／5.797 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 150；身分／相關性未通過 0；通過 0 |
| Evaluation-P01 | 一位罹癌的高中化學老師和以前的學生一起製毒，想替家人留錢 | 是 | 6 VERIFY | 無 | 可能是：Breaking Bad（AI 推測）：Breaking Bad（參演：未提供確認標籤）<br>1. TAVILY — <https://www.rottentomatoes.com/tv/breaking_bad><br>2. TAVILY — <https://m.imdb.com/title/tt0903747><br>3. TAVILY — <https://www.netflix.com/title/70143836> | 3／1／1 | 否／1 | AI_CANDIDATES／6.469 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 88；身分／相關性未通過 4；通過 13 |
| Evaluation-P02 | 霍金斯鎮男孩失蹤後，朋友遇到有超能力、來自實驗室的女孩 | 是 | 6 VERIFY | 無 | 可能是：Stranger Things（AI 推測）：Stranger Things（參演：未提供確認標籤）<br>1. TAVILY — <https://m.imdb.com/title/tt4574334><br>2. TAVILY — <https://collider.com/stranger-things-other-worlds-spin-off-release-window-2028><br>3. TAVILY — <https://www.netflix.com/title/80057281> | 3／1／1 | 否／1 | AI_CANDIDATES／10.875 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 92；身分／相關性未通過 3；通過 9 |
| Evaluation-P03 | 德國小鎮孩子失蹤，四個家庭的祕密牽連到三代人的時間謎團 | 是 | 6 VERIFY | 無 | 可能是：Dark（AI 推測）：Dark（參演：未提供確認標籤）<br>1. TAVILY — <https://en.wikipedia.org/wiki/Dark_(TV_series)><br>2. TAVILY — <https://www.facebook.com/netflixus/videos/the-beginning-is-the-end-and-the-end-is-the-beginning-dark/1133933315716288><br>3. TAVILY — <https://www.imdb.com/title/tt5753856> | 3／1／1 | 否／1 | AI_CANDIDATES／11.891 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 81；身分／相關性未通過 0；通過 21 |
| Evaluation-P04 | 一群欠債的人接受邀請，用命參加韓國的兒童遊戲爭取獎金 | 是 | 6 VERIFY | 無 | 可能是：Squid Game（AI 推測）：Squid Game（參演：未提供確認標籤）<br>1. TAVILY — <https://www.netflix.com/tudum/squid-game><br>2. TAVILY — <https://www.rottentomatoes.com/tv/squid_game><br>3. TAVILY — <https://en.wikipedia.org/wiki/Squid_Game> | 3／1／1 | 否／1 | AI_CANDIDATES／9.187 | 無效網址 0；分類不符 0；範圍排除 1；重複 0；低於分數門檻 89；身分／相關性未通過 0；通過 19 |
| Evaluation-P05 | 文明崩潰多年後，Joel 帶著十四歲的 Ellie 離開隔離區穿越美國 | 是 | 6 VERIFY | 無 | 可能是：The Last of Us（AI 推測）：The Last of Us（參演：未提供確認標籤）<br>1. TAVILY — <https://www.rottentomatoes.com/tv/the_last_of_us><br>2. TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1748227564.A.1DD.html><br>3. TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1748254733.A.531.html> | 4／1／1 | 否／0 | AI_CANDIDATES／13.516 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 88；身分／相關性未通過 6；通過 14 |
| Evaluation-P06 | 維斯特洛七大王國裡，各方家族為了王位彼此爭權 | 是 | 6 VERIFY | 無 | 可能是：Game of Thrones（AI 推測）：Game of Thrones（參演：未提供確認標籤）<br>1. TAVILY — <https://en.wikipedia.org/wiki/Game_of_Thrones><br>2. TAVILY — <https://m.imdb.com/title/tt0944947><br>3. TAVILY — <https://www.rottentomatoes.com/tv/game_of_thrones> | 4／1／1 | 否／0 | AI_CANDIDATES／12.047 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 90；身分／相關性未通過 0；通過 16 |
| Evaluation-T01 | 獄方 | 否（快照） | 5 AI_SUGGEST（快照） | 無 | 無 | 0／0／0 | 是／1 | NO_RESULTS／0.015 | 無效網址 0；分類不符 0；範圍排除 2；重複 0；低於分數門檻 65；身分／相關性未通過 23；通過 0 |
| Evaluation-T02 | 芒果 | 否（快照） | 5 AI_SUGGEST（快照） | 無 | 無 | 0／0／0 | 是／1 | NO_RESULTS／0.0 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 57；身分／相關性未通過 31；通過 0 |
| Evaluation-T03 | Braking Bad | 否（快照） | 6 VERIFY（快照） | 無 | 可能是：Breaking Bad（AI 推測）：Breaking Bad（參演：未提供確認標籤）<br>1. TAVILY — <https://www.rottentomatoes.com/tv/breaking_bad><br>2. TAVILY — <https://m.imdb.com/title/tt0903747><br>3. TAVILY — <https://www.netflix.com/title/70143836> | 0／0／0 | 是／1 | AI_CANDIDATES／0.032 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 59；身分／相關性未通過 31；通過 13 |
| Evaluation-T04 | 老白 | 否（快照） | 6 VERIFY（快照） | 無 | 可能是：Breaking Bad（AI 推測）：Breaking Bad（參演：未提供確認標籤）<br>1. TAVILY — <https://www.rottentomatoes.com/tv/breaking_bad><br>2. TAVILY — <https://m.imdb.com/title/tt0903747><br>3. TAVILY — <https://www.netflix.com/title/70143836> | 0／0／0 | 是／1 | AI_CANDIDATES／0.0 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 55；身分／相關性未通過 37；通過 13 |
| Evaluation-T05 | 不存在的影集測試詞C2026 | 否（快照） | 5 AI_SUGGEST（快照） | 無 | 無 | 0／0／0 | 是／1 | NO_RESULTS／0.031 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 150；身分／相關性未通過 0；通過 0 |
| Evaluation-A01 | Bryan Cranston | 否（快照） | 3 ACTOR（快照） | 1. TAVILY — <https://m.imdb.com/title/tt7440726><br>2. TAVILY — <https://www.rottentomatoes.com/tv/your_honor_2020><br>3. TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1613401895.A.D38.html><br>4. TAVILY — <https://tv.apple.com/se/show/your-honor/umc.cmc.1dmuuj2ejlx54k7nr5uvhos4a><br>5. TAVILY — <https://www.flashback.org/t3287947> | 無 | 0／0／0 | 是／1 | RESULTS／0.016 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 111；身分／相關性未通過 17；通過 10 |
| Evaluation-A02 | Aaron Paul | 否 | 3 ACTOR | 1. TAVILY — <https://en.wikipedia.org/wiki/Truth_Be_Told_(2019_TV_series)><br>2. TAVILY — <https://en.wikipedia.org/wiki/Westworld><br>3. TAVILY — <https://m.imdb.com/title/tt0475784><br>4. TAVILY — <https://m.imdb.com/title/tt7821582><br>5. TAVILY — <https://www.rottentomatoes.com/tv/truth_be_told_2019/s01> | 無 | 3／0／5 | 否／1 | RESULTS／6.937 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 53；身分／相關性未通過 19；通過 35 |
| Evaluation-A03 | Lee Jung-jae | 否 | 2 ALIASES | 無 | 無 | 1／0／3 | 否／0 | AMBIGUOUS／2.531 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 6；身分／相關性未通過 11；通過 0 |
| Evaluation-A04 | 許光漢 | 否 | 3 ACTOR | 1. TAVILY — <https://www.dcard.tw/f/netflix/p/256614146><br>2. TAVILY — <https://www.ptt.cc/bbs/TaiwanDrama/M.1724603472.A.B1D.html><br>3. TAVILY — <https://www.dcard.tw/f/netflix/p/256448443><br>4. TAVILY — <https://zh.wikipedia.org/zh-hans/%E6%AD%A3%E6%B8%AF%E5%88%86%E5%B1%80><br>5. TAVILY — <https://www.ptt.cc/bbs/TaiwanDrama/M.1724345188.A.FF3.html> | 無 | 4／0／3 | 否／0 | RESULTS／7.796 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 14；身分／相關性未通過 31；通過 31 |
| Evaluation-A05 | 郁方 | 否（快照） | 5 AI_SUGGEST（快照） | 無 | 無 | 0／0／0 | 是／1 | NO_RESULTS／0.015 | 無效網址 0；分類不符 0；範圍排除 0；重複 0；低於分數門檻 56；身分／相關性未通過 33；通過 0 |

## C 逐步拒絕診斷與 A 待確認補充

保留專案 trace 的原因與計數，不含供應商內容。快照的 trace 來自原次執行。DONE 後的 VERIFY 是 A 的補充說明，以下特別標示。

| 案例 | 各步診斷 |
|---|---|
| Challenge-1 | ORIGINAL — 獄方：已用「獄方」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 7、身分／相關性未通過 13、通過 0。<br>ALIASES — 獄方：沒有可用的已查核別名，略過此階段。<br>ACTOR — 獄方：未取得已確認的演員參演影集。<br>RELATED_TERMS — 獄方 心得：標題明確標示為遊戲或攻略。<br>RELATED_TERMS — 獄方 心得：標題明確標示為遊戲或攻略。<br>RELATED_TERMS — 獄方 心得：已用「獄方 心得」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 2、重複 0、低於分數門檻 8、身分／相關性未通過 10、通過 0。<br>RELATED_TERMS — 獄方 影評：已用「獄方 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 獄方：已請 AI 建議一次；清理後候選 0 個，仍需重新搜尋驗證。<br>DONE — 獄方：完成補救後仍找不到已驗證的相關結果。 |
| Challenge-2 | ORIGINAL — 芒果：已用「芒果」搜尋；檢查 18 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 1、身分／相關性未通過 17、通過 0。<br>ALIASES — 芒果：沒有可用的已查核別名，略過此階段。<br>ACTOR — 芒果：未取得已確認的演員參演影集。<br>RELATED_TERMS — 芒果 心得：已用「芒果 心得」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 6、身分／相關性未通過 14、通過 0。<br>RELATED_TERMS — 芒果 影評：已用「芒果 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 芒果：已請 AI 建議一次；清理後候選 0 個，仍需重新搜尋驗證。<br>DONE — 芒果：完成補救後仍找不到已驗證的相關結果。 |
| Challenge-3 | ORIGINAL — 一個化學老師開始販毒：已用「一個化學老師開始販毒」搜尋；檢查 16 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 15、身分／相關性未通過 1、通過 0。<br>ALIASES — 一個化學老師開始販毒：沒有可用的已查核別名，略過此階段。<br>ACTOR — 一個化學老師開始販毒：未取得已確認的演員參演影集。<br>RELATED_TERMS — 一個化學老師開始販毒 心得：已用「一個化學老師開始販毒 心得」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 18、身分／相關性未通過 1、通過 0。<br>RELATED_TERMS — 一個化學老師開始販毒 影評：已用「一個化學老師開始販毒 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 一個化學老師開始販毒：已請 AI 建議一次；清理後候選 1 個，仍需重新搜尋驗證。<br>VERIFY — breaking bad：已用「breaking bad」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 0、身分／相關性未通過 4、通過 13。<br>DONE — 一個化學老師開始販毒：已重新搜尋驗證 AI 候選；「可能是」與正式結果分開顯示。 |
| Challenge-4 | ORIGINAL — braking bad：已用「braking bad」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 1、身分／相關性未通過 16、通過 0。<br>ALIASES — braking bad：沒有可用的已查核別名，略過此階段。<br>ACTOR — braking bad：未取得已確認的演員參演影集。<br>RELATED_TERMS — braking bad 心得：已用「braking bad 心得」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 8、身分／相關性未通過 11、通過 0。<br>RELATED_TERMS — braking bad 影評：已用「braking bad 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — braking bad：已請 AI 建議一次；清理後候選 1 個，仍需重新搜尋驗證。<br>VERIFY — breaking bad：已用「breaking bad」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 0、身分／相關性未通過 4、通過 13。<br>DONE — braking bad：已重新搜尋驗證 AI 候選；「可能是」與正式結果分開顯示。 |
| Challenge-5 | ORIGINAL — 郁方：已用「郁方」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 3、身分／相關性未通過 17、通過 0。<br>ALIASES — 郁方：沒有可用的已查核別名，略過此階段。<br>ACTOR — 郁方：未取得已確認的演員參演影集。<br>RELATED_TERMS — 郁方 心得：已用「郁方 心得」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 3、身分／相關性未通過 16、通過 0。<br>RELATED_TERMS — 郁方 影評：已用「郁方 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 郁方：已請 AI 建議一次；清理後候選 0 個，仍需重新搜尋驗證。<br>DONE — 郁方：完成補救後仍找不到已驗證的相關結果。 |
| Challenge-6 | ORIGINAL — bryan cranston：已用「bryan cranston」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 3、身分／相關性未通過 14、通過 0。<br>ALIASES — bryan cranston：沒有可用的已查核別名，略過此階段。<br>ACTOR — bryan cranston：依演員作品順序搜尋前 3 部；每部先選一頁，再依既有分數補齊，總搜尋最多 6 次。<br>ACTOR — malcolm in the middle: life's still unfair：已用「malcolm in the middle: life's still unfair」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>ACTOR — the studio：已用「the studio」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>ACTOR — your honor：已用「your honor」搜尋；檢查 21 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 8、身分／相關性未通過 3、通過 10。<br>DONE — bryan cranston：已取得通過範圍與相關性驗證的結果。 |
| Challenge-7 | ORIGINAL — 老白：已用「老白」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 3、身分／相關性未通過 16、通過 0。<br>ALIASES — 老白：沒有可用的已查核別名，略過此階段。<br>ACTOR — 老白：未取得已確認的演員參演影集。<br>RELATED_TERMS — 老白 心得：已用「老白 心得」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 2、身分／相關性未通過 17、通過 0。<br>RELATED_TERMS — 老白 影評：已用「老白 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 老白：已請 AI 建議一次；清理後候選 1 個，仍需重新搜尋驗證。<br>VERIFY — breaking bad：已用「breaking bad」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 0、身分／相關性未通過 4、通過 13。<br>DONE — 老白：已重新搜尋驗證 AI 候選；「可能是」與正式結果分開顯示。 |
| Challenge-8 | ORIGINAL — 一個小鎮裡小孩失蹤：已用「一個小鎮裡小孩失蹤」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 19、身分／相關性未通過 1、通過 0。<br>ALIASES — 一個小鎮裡小孩失蹤：沒有可用的已查核別名，略過此階段。<br>ACTOR — 一個小鎮裡小孩失蹤：未取得已確認的演員參演影集。<br>RELATED_TERMS — 一個小鎮裡小孩失蹤 心得：已用「一個小鎮裡小孩失蹤 心得」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 16、身分／相關性未通過 1、通過 0。<br>RELATED_TERMS — 一個小鎮裡小孩失蹤 影評：已用「一個小鎮裡小孩失蹤 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 一個小鎮裡小孩失蹤：已請 AI 建議一次；清理後候選 3 個，仍需重新搜尋驗證。<br>VERIFY — stranger things：已用「stranger things」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 5、身分／相關性未通過 3、通過 9。<br>DONE — 一個小鎮裡小孩失蹤：已重新搜尋驗證 AI 候選；「可能是」與正式結果分開顯示。 |
| Challenge-9 | ORIGINAL — 進擊的巨人：標題明確標示為動畫。<br>ORIGINAL — 進擊的巨人：已用「進擊的巨人」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 1、重複 0、低於分數門檻 1、身分／相關性未通過 18、通過 0。<br>ALIASES — 進擊的巨人：沒有可用的已查核別名，略過此階段。<br>ACTOR — 進擊的巨人：未取得已確認的演員參演影集。<br>RELATED_TERMS — 進擊的巨人 心得：已用「進擊的巨人 心得」搜尋；檢查 16 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 0、身分／相關性未通過 16、通過 0。<br>RELATED_TERMS — 進擊的巨人 影評：已用「進擊的巨人 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 進擊的巨人：已請 AI 建議一次；清理後候選 0 個，仍需重新搜尋驗證。<br>DONE — 進擊的巨人：完成補救後仍找不到已驗證的相關結果。 |
| Challenge-10 | ORIGINAL — 不存在的影集測試詞c2026：已用「不存在的影集測試詞c2026」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>ALIASES — 不存在的影集測試詞c2026：沒有可用的已查核別名，略過此階段。<br>ACTOR — 不存在的影集測試詞c2026：未取得已確認的演員參演影集。<br>RELATED_TERMS — 不存在的影集測試詞c2026 心得：已用「不存在的影集測試詞c2026 心得」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>RELATED_TERMS — 不存在的影集測試詞c2026 影評：已用「不存在的影集測試詞c2026 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 不存在的影集測試詞c2026：已請 AI 建議一次；清理後候選 0 個，仍需重新搜尋驗證。<br>DONE — 不存在的影集測試詞c2026：完成補救後仍找不到已驗證的相關結果。 |
| Evaluation-P01 | ORIGINAL — 一位罹癌的高中化學老師和以前的學生一起製毒,想替家人留錢：已用「一位罹癌的高中化學老師和以前的學生一起製毒,想替家人留錢」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 19、身分／相關性未通過 0、通過 0。<br>ALIASES — 一位罹癌的高中化學老師和以前的學生一起製毒,想替家人留錢：沒有可用的已查核別名，略過此階段。<br>ACTOR — 一位罹癌的高中化學老師和以前的學生一起製毒,想替家人留錢：未取得已確認的演員參演影集。<br>RELATED_TERMS — 一位罹癌的高中化學老師和以前的學生一起製毒,想替家人留錢 心得：已用「一位罹癌的高中化學老師和以前的學生一起製毒,想替家人留錢 心得」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 19、身分／相關性未通過 0、通過 0。<br>RELATED_TERMS — 一位罹癌的高中化學老師和以前的學生一起製毒,想替家人留錢 影評：已用「一位罹癌的高中化學老師和以前的學生一起製毒,想替家人留錢 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 一位罹癌的高中化學老師和以前的學生一起製毒,想替家人留錢：已請 AI 建議一次；清理後候選 2 個，仍需重新搜尋驗證。<br>VERIFY — breaking bad：已用「breaking bad」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 0、身分／相關性未通過 4、通過 13。<br>DONE — 一位罹癌的高中化學老師和以前的學生一起製毒,想替家人留錢：已重新搜尋驗證 AI 候選；「可能是」與正式結果分開顯示。 |
| Evaluation-P02 | ORIGINAL — 霍金斯鎮男孩失蹤後,朋友遇到有超能力、來自實驗室的女孩：已用「霍金斯鎮男孩失蹤後,朋友遇到有超能力、來自實驗室的女孩」搜尋；檢查 18 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 18、身分／相關性未通過 0、通過 0。<br>ALIASES — 霍金斯鎮男孩失蹤後,朋友遇到有超能力、來自實驗室的女孩：沒有可用的已查核別名，略過此階段。<br>ACTOR — 霍金斯鎮男孩失蹤後,朋友遇到有超能力、來自實驗室的女孩：未取得已確認的演員參演影集。<br>RELATED_TERMS — 霍金斯鎮男孩失蹤後,朋友遇到有超能力、來自實驗室的女孩 心得：已用「霍金斯鎮男孩失蹤後,朋友遇到有超能力、來自實驗室的女孩 心得」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 19、身分／相關性未通過 0、通過 0。<br>RELATED_TERMS — 霍金斯鎮男孩失蹤後,朋友遇到有超能力、來自實驗室的女孩 影評：已用「霍金斯鎮男孩失蹤後,朋友遇到有超能力、來自實驗室的女孩 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 霍金斯鎮男孩失蹤後,朋友遇到有超能力、來自實驗室的女孩：已請 AI 建議一次；清理後候選 1 個，仍需重新搜尋驗證。<br>VERIFY — stranger things：已用「stranger things」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 5、身分／相關性未通過 3、通過 9。<br>DONE — 霍金斯鎮男孩失蹤後,朋友遇到有超能力、來自實驗室的女孩：已重新搜尋驗證 AI 候選；「可能是」與正式結果分開顯示。 |
| Evaluation-P03 | ORIGINAL — 德國小鎮孩子失蹤,四個家庭的祕密牽連到三代人的時間謎團：已用「德國小鎮孩子失蹤,四個家庭的祕密牽連到三代人的時間謎團」搜尋；檢查 15 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 15、身分／相關性未通過 0、通過 0。<br>ALIASES — 德國小鎮孩子失蹤,四個家庭的祕密牽連到三代人的時間謎團：沒有可用的已查核別名，略過此階段。<br>ACTOR — 德國小鎮孩子失蹤,四個家庭的祕密牽連到三代人的時間謎團：未取得已確認的演員參演影集。<br>RELATED_TERMS — 德國小鎮孩子失蹤,四個家庭的祕密牽連到三代人的時間謎團 心得：已用「德國小鎮孩子失蹤,四個家庭的祕密牽連到三代人的時間謎團 心得」搜尋；檢查 16 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 16、身分／相關性未通過 0、通過 0。<br>RELATED_TERMS — 德國小鎮孩子失蹤,四個家庭的祕密牽連到三代人的時間謎團 影評：已用「德國小鎮孩子失蹤,四個家庭的祕密牽連到三代人的時間謎團 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 德國小鎮孩子失蹤,四個家庭的祕密牽連到三代人的時間謎團：已請 AI 建議一次；清理後候選 1 個，仍需重新搜尋驗證。<br>VERIFY — dark：已用「dark」搜尋；檢查 21 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 0、身分／相關性未通過 0、通過 21。<br>DONE — 德國小鎮孩子失蹤,四個家庭的祕密牽連到三代人的時間謎團：已重新搜尋驗證 AI 候選；「可能是」與正式結果分開顯示。 |
| Evaluation-P04 | ORIGINAL — 一群欠債的人接受邀請,用命參加韓國的兒童遊戲爭取獎金：標題明確標示為綜藝節目。<br>ORIGINAL — 一群欠債的人接受邀請,用命參加韓國的兒童遊戲爭取獎金：已用「一群欠債的人接受邀請,用命參加韓國的兒童遊戲爭取獎金」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 1、重複 0、低於分數門檻 18、身分／相關性未通過 0、通過 0。<br>ALIASES — 一群欠債的人接受邀請,用命參加韓國的兒童遊戲爭取獎金：沒有可用的已查核別名，略過此階段。<br>ACTOR — 一群欠債的人接受邀請,用命參加韓國的兒童遊戲爭取獎金：未取得已確認的演員參演影集。<br>RELATED_TERMS — 一群欠債的人接受邀請,用命參加韓國的兒童遊戲爭取獎金 心得：已用「一群欠債的人接受邀請,用命參加韓國的兒童遊戲爭取獎金 心得」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 20、身分／相關性未通過 0、通過 0。<br>RELATED_TERMS — 一群欠債的人接受邀請,用命參加韓國的兒童遊戲爭取獎金 影評：已用「一群欠債的人接受邀請,用命參加韓國的兒童遊戲爭取獎金 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 一群欠債的人接受邀請,用命參加韓國的兒童遊戲爭取獎金：已請 AI 建議一次；清理後候選 2 個，仍需重新搜尋驗證。<br>VERIFY — squid game：已用「squid game」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 1、身分／相關性未通過 0、通過 19。<br>DONE — 一群欠債的人接受邀請,用命參加韓國的兒童遊戲爭取獎金：已重新搜尋驗證 AI 候選；「可能是」與正式結果分開顯示。 |
| Evaluation-P05 | ORIGINAL — 文明崩潰多年後,joel 帶著十四歲的 ellie 離開隔離區穿越美國：已用「文明崩潰多年後,joel 帶著十四歲的 ellie 離開隔離區穿越美國」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 19、身分／相關性未通過 0、通過 0。<br>ALIASES — 文明崩潰多年後,joel 帶著十四歲的 ellie 離開隔離區穿越美國：沒有可用的已查核別名，略過此階段。<br>ACTOR — 文明崩潰多年後,joel 帶著十四歲的 ellie 離開隔離區穿越美國：未取得已確認的演員參演影集。<br>RELATED_TERMS — 文明崩潰多年後,joel 帶著十四歲的 ellie 離開隔離區穿越美國 心得：已用「文明崩潰多年後,joel 帶著十四歲的 ellie 離開隔離區穿越美國 心得」搜尋；檢查 18 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 18、身分／相關性未通過 0、通過 0。<br>RELATED_TERMS — 文明崩潰多年後,joel 帶著十四歲的 ellie 離開隔離區穿越美國 影評：已用「文明崩潰多年後,joel 帶著十四歲的 ellie 離開隔離區穿越美國 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 文明崩潰多年後,joel 帶著十四歲的 ellie 離開隔離區穿越美國：已請 AI 建議一次；清理後候選 1 個，仍需重新搜尋驗證。<br>VERIFY — the last of us：已用「the last of us」搜尋；檢查 21 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 1、身分／相關性未通過 6、通過 14。<br>DONE — 文明崩潰多年後,joel 帶著十四歲的 ellie 離開隔離區穿越美國：已重新搜尋驗證 AI 候選；「可能是」與正式結果分開顯示。 |
| Evaluation-P06 | ORIGINAL — 維斯特洛七大王國裡,各方家族為了王位彼此爭權：已用「維斯特洛七大王國裡,各方家族為了王位彼此爭權」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 19、身分／相關性未通過 0、通過 0。<br>ALIASES — 維斯特洛七大王國裡,各方家族為了王位彼此爭權：沒有可用的已查核別名，略過此階段。<br>ACTOR — 維斯特洛七大王國裡,各方家族為了王位彼此爭權：未取得已確認的演員參演影集。<br>RELATED_TERMS — 維斯特洛七大王國裡,各方家族為了王位彼此爭權 心得：已用「維斯特洛七大王國裡,各方家族為了王位彼此爭權 心得」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 20、身分／相關性未通過 0、通過 0。<br>RELATED_TERMS — 維斯特洛七大王國裡,各方家族為了王位彼此爭權 影評：已用「維斯特洛七大王國裡,各方家族為了王位彼此爭權 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 維斯特洛七大王國裡,各方家族為了王位彼此爭權：已請 AI 建議一次；清理後候選 2 個，仍需重新搜尋驗證。<br>VERIFY — game of thrones：已用「game of thrones」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 1、身分／相關性未通過 0、通過 16。<br>DONE — 維斯特洛七大王國裡,各方家族為了王位彼此爭權：已重新搜尋驗證 AI 候選；「可能是」與正式結果分開顯示。 |
| Evaluation-T01 | ORIGINAL — 獄方：已用「獄方」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 7、身分／相關性未通過 13、通過 0。<br>ALIASES — 獄方：沒有可用的已查核別名，略過此階段。<br>ACTOR — 獄方：未取得已確認的演員參演影集。<br>RELATED_TERMS — 獄方 心得：標題明確標示為遊戲或攻略。<br>RELATED_TERMS — 獄方 心得：標題明確標示為遊戲或攻略。<br>RELATED_TERMS — 獄方 心得：已用「獄方 心得」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 2、重複 0、低於分數門檻 8、身分／相關性未通過 10、通過 0。<br>RELATED_TERMS — 獄方 影評：已用「獄方 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 獄方：已請 AI 建議一次；清理後候選 0 個，仍需重新搜尋驗證。<br>DONE — 獄方：完成補救後仍找不到已驗證的相關結果。 |
| Evaluation-T02 | ORIGINAL — 芒果：已用「芒果」搜尋；檢查 18 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 1、身分／相關性未通過 17、通過 0。<br>ALIASES — 芒果：沒有可用的已查核別名，略過此階段。<br>ACTOR — 芒果：未取得已確認的演員參演影集。<br>RELATED_TERMS — 芒果 心得：已用「芒果 心得」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 6、身分／相關性未通過 14、通過 0。<br>RELATED_TERMS — 芒果 影評：已用「芒果 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 芒果：已請 AI 建議一次；清理後候選 0 個，仍需重新搜尋驗證。<br>DONE — 芒果：完成補救後仍找不到已驗證的相關結果。 |
| Evaluation-T03 | ORIGINAL — braking bad：已用「braking bad」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 1、身分／相關性未通過 16、通過 0。<br>ALIASES — braking bad：沒有可用的已查核別名，略過此階段。<br>ACTOR — braking bad：未取得已確認的演員參演影集。<br>RELATED_TERMS — braking bad 心得：已用「braking bad 心得」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 8、身分／相關性未通過 11、通過 0。<br>RELATED_TERMS — braking bad 影評：已用「braking bad 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — braking bad：已請 AI 建議一次；清理後候選 1 個，仍需重新搜尋驗證。<br>VERIFY — breaking bad：已用「breaking bad」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 0、身分／相關性未通過 4、通過 13。<br>DONE — braking bad：已重新搜尋驗證 AI 候選；「可能是」與正式結果分開顯示。 |
| Evaluation-T04 | ORIGINAL — 老白：已用「老白」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 3、身分／相關性未通過 16、通過 0。<br>ALIASES — 老白：沒有可用的已查核別名，略過此階段。<br>ACTOR — 老白：未取得已確認的演員參演影集。<br>RELATED_TERMS — 老白 心得：已用「老白 心得」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 2、身分／相關性未通過 17、通過 0。<br>RELATED_TERMS — 老白 影評：已用「老白 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 老白：已請 AI 建議一次；清理後候選 1 個，仍需重新搜尋驗證。<br>VERIFY — breaking bad：已用「breaking bad」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 0、身分／相關性未通過 4、通過 13。<br>DONE — 老白：已重新搜尋驗證 AI 候選；「可能是」與正式結果分開顯示。 |
| Evaluation-T05 | ORIGINAL — 不存在的影集測試詞c2026：已用「不存在的影集測試詞c2026」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>ALIASES — 不存在的影集測試詞c2026：沒有可用的已查核別名，略過此階段。<br>ACTOR — 不存在的影集測試詞c2026：未取得已確認的演員參演影集。<br>RELATED_TERMS — 不存在的影集測試詞c2026 心得：已用「不存在的影集測試詞c2026 心得」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>RELATED_TERMS — 不存在的影集測試詞c2026 影評：已用「不存在的影集測試詞c2026 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 不存在的影集測試詞c2026：已請 AI 建議一次；清理後候選 0 個，仍需重新搜尋驗證。<br>DONE — 不存在的影集測試詞c2026：完成補救後仍找不到已驗證的相關結果。 |
| Evaluation-A01 | ORIGINAL — bryan cranston：已用「bryan cranston」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 3、身分／相關性未通過 14、通過 0。<br>ALIASES — bryan cranston：沒有可用的已查核別名，略過此階段。<br>ACTOR — bryan cranston：依演員作品順序搜尋前 3 部；每部先選一頁，再依既有分數補齊，總搜尋最多 6 次。<br>ACTOR — malcolm in the middle: life's still unfair：已用「malcolm in the middle: life's still unfair」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>ACTOR — the studio：已用「the studio」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>ACTOR — your honor：已用「your honor」搜尋；檢查 21 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 8、身分／相關性未通過 3、通過 10。<br>DONE — bryan cranston：已取得通過範圍與相關性驗證的結果。 |
| Evaluation-A02 | ORIGINAL — aaron paul：已用「aaron paul」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 2、身分／相關性未通過 18、通過 0。<br>ALIASES — aaron paul：沒有可用的已查核別名，略過此階段。<br>ACTOR — aaron paul：依演員作品順序搜尋前 3 部；每部先選一頁，再依既有分數補齊，總搜尋最多 6 次。<br>ACTOR — truth be told：已用「truth be told」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 1、身分／相關性未通過 0、通過 19。<br>ACTOR — westworld：已用「westworld」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 0、身分／相關性未通過 1、通過 16。<br>ACTOR — the path：已用「the path」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>DONE — aaron paul：已取得通過範圍與相關性驗證的結果。 |
| Evaluation-A03 | ORIGINAL — lee jung-jae：已用「lee jung-jae」搜尋；檢查 17 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 6、身分／相關性未通過 11、通過 0。<br>ALIASES — lee jung-jae：沒有可用的已查核別名，略過此階段。<br>DONE — lee jung-jae：查詢對應多個作品或演員，請先選擇；未自行猜測。 |
| Evaluation-A04 | ORIGINAL — 許光漢：已用「許光漢」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 2、身分／相關性未通過 18、通過 0。<br>ALIASES — 許光漢：沒有可用的已查核別名，略過此階段。<br>ACTOR — 許光漢：依演員作品順序搜尋前 3 部；每部先選一頁，再依既有分數補齊，總搜尋最多 6 次。<br>ACTOR — 正港分局：已用「正港分局」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 2、身分／相關性未通過 0、通過 18。<br>ACTOR — 노 웨이 아웃: 더 룰렛：已用「노 웨이 아웃: 더 룰렛」搜尋；檢查 16 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 7、身分／相關性未通過 7、通過 2。<br>ACTOR — 路(ルウ)~台湾エクスプレス~：已用「路(ルウ)~台湾エクスプレス~」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 3、身分／相關性未通過 6、通過 11。<br>DONE — 許光漢：已取得通過範圍與相關性驗證的結果。 |
| Evaluation-A05 | ORIGINAL — 郁方：已用「郁方」搜尋；檢查 20 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 3、身分／相關性未通過 17、通過 0。<br>ALIASES — 郁方：沒有可用的已查核別名，略過此階段。<br>ACTOR — 郁方：未取得已確認的演員參演影集。<br>RELATED_TERMS — 郁方 心得：已用「郁方 心得」搜尋；檢查 19 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 3、身分／相關性未通過 16、通過 0。<br>RELATED_TERMS — 郁方 影評：已用「郁方 影評」搜尋；檢查 50 筆：無效網址 0、分類不符 0、範圍排除 0、重複 0、低於分數門檻 50、身分／相關性未通過 0、通過 0。<br>AI_SUGGEST — 郁方：已請 AI 建議一次；清理後候選 0 個，仍需重新搜尋驗證。<br>DONE — 郁方：完成補救後仍找不到已驗證的相關結果。 |

## 10 題 ON／OFF 對照：延遲、狀態與排序變化

延遲為一次 /api/search 的實測 wall time，不含前後讀 /api/collection；包含搜尋、metadata、AI、驗證與排名，不能全歸因於取得整頁。兩組皆為本機冷程序、各題無完整快照命中；Compare-9 的 1 次網頁快取命中在兩組相同。
兩次是真實且不同時間的搜尋回應，沒有固定相同候選池；提供者結果、摘要、AI 與服務狀況會改變。共同／移位按回傳 URL 完全相同計算，不把 m.imdb 與 www.imdb 合併。原始名次是每個 originalQuery 的回應內位置，不是跨擴展查詢的單一原始全域榜。

| 編號／查詢 | ON 秒 | OFF 秒 | ON−OFF 秒 | ON 狀態／正式筆數 | OFF 狀態／正式筆數 | ON 網頁／AI／TMDB | OFF 網頁／AI／TMDB | 正式前 5 變化 |
|---|---:|---:|---:|---|---|---|---|---|
| Compare-1／Breaking Bad | 2.5 | 2.125 | +0.375 | RESULTS／5 | RESULTS／5 | 1／0／0 | 1／0／0 | 共同 3；其中移位 2；ON 新增 2 |
| Compare-2／絕命毒師 | 2.219 | 2.297 | -0.078 | RESULTS／5 | RESULTS／5 | 1／0／0 | 1／0／0 | 共同 3；其中移位 1；ON 新增 2 |
| Compare-3／오징어 게임 | 1.688 | 1.593 | +0.095 | RESULTS／5 | RESULTS／5 | 1／0／0 | 1／0／0 | 共同 2；其中移位 2；ON 新增 3 |
| Compare-4／Dark | 2.219 | 2.328 | -0.109 | RESULTS／5 | RESULTS／5 | 1／0／0 | 1／0／0 | 共同 2；其中移位 1；ON 新增 3 |
| Compare-5／怪奇物語 心得 | 9.531 | 12.625 | -3.094 | AI_CANDIDATES／0 | PROVIDER_ERROR／0 | 4／1／1 | 3／1／1 | 服務錯誤，排除有效排序對照 |
| Compare-6／Squid Game | 1.859 | 2.594 | -0.735 | RESULTS／5 | RESULTS／5 | 1／0／0 | 1／0／0 | 共同 2；其中移位 1；ON 新增 3 |
| Compare-7／Your Honor | 6.172 | 10.625 | -4.453 | NO_RESULTS／0 | NO_RESULTS／0 | 3／1／1 | 3／1／1 | 兩輪皆無正式結果 |
| Compare-8／Westworld | 3.188 | 5.016 | -1.828 | RESULTS／5 | PROVIDER_ERROR／1 | 1／0／0 | 1／0／0 | 服務錯誤，排除有效排序對照 |
| Compare-9／Bryan Cranston | 9.937 | 7.313 | +2.624 | RESULTS／5 | RESULTS／5 | 3／0／3 | 3／0／3 | 共同 2；其中移位 0；ON 新增 3 |
| Compare-10／進擊的巨人 | 9.687 | 7.938 | +1.749 | NO_RESULTS／0 | NO_RESULTS／0 | 3／1／1 | 3／1／1 | 兩輪皆無正式結果 |

全部 10 組的延遲中位數：ON 2.844 秒、OFF 3.805 秒。排除上述 2 組錯誤後，8 組為 **ON 2.359 秒、OFF 2.461 秒**。只是本次各一次量測，不據此宣稱整頁模式較快或較準。

## 逐筆：原始名次 → 重排名次、K 與 keywordEvidence

下表列上述比較查詢每筆正式前五與 AI 區前五。原始名次取 result.originalRank；重排名次是該區塊的顯示位置，AI 區不混入正式排名。本地頁沒有 Tavily 原始名次。這不是完整未過濾的供應商前五候選榜，而是引擎留下頁面的原始位置。

「標／摘／內」依次為 titleMatches／snippetMatches／bodyMatches；W=weightedTotal。OFF 沒有產生 keywordEvidence，標為「OFF 未產生」，**不是三個次數都為 0**；ON 也可能因缺少可用 raw_content 而回退。整頁文字本身未記錄。keywordEvidence 非空只證明程式收到非空 raw_content 並計數，不代表整篇文章取得完整或已人工核對；bodyMatches=0 也不等於回退。

main #62 使用 5／3／1 的次數權重，K=coverage＋(100−coverage)×0.5×(1−exp(−W/20))，四捨五入一位小數；仍是 0.45K＋0.30M＋0.15S＋0.10F。沒有內文時退回原 coverage。

| 編號／模式 | 區塊 | 來源／網址 | Tavily 原始→本區重排 | originalQuery | K | 專案總分 | 標／摘／內 | W |
|---|---|---|---|---|---:|---:|---|---:|
| Compare-1／ON | 正式 | TAVILY — <https://www.rottentomatoes.com/tv/breaking_bad> | 8→1 | breaking bad | 100 | 95.912 | 2／10／10 | 50 |
| Compare-1／ON | 正式 | TAVILY — <https://m.imdb.com/title/tt0903747> | 5→2 | breaking bad | 100 | 86.250 | 2／6／75 | 103 |
| Compare-1／ON | 正式 | TAVILY — <https://www.netflix.com/title/70143836> | 9→3 | breaking bad | 100 | 85.500 | 2／4／4 | 26 |
| Compare-1／ON | 正式 | TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1384746064.A.061.html> | 15→4 | breaking bad | 100 | 85.500 | 2／0／0 | 10 |
| Compare-1／ON | 正式 | TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1570417737.A.505.html> | 6→5 | breaking bad | 100 | 85.500 | 2／4／8 | 30 |
| Compare-2／ON | 正式 | TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1776172210.A.A51.html> | 14→1 | 絕命毒師 | 100 | 93.594 | 1／0／0 | 5 |
| Compare-2／ON | 正式 | TAVILY — <https://www.dcard.tw/f/netflix/p/259548321> | 8→2 | 絕命毒師 | 100 | 91.322 | 1／0／0 | 5 |
| Compare-2／ON | 正式 | TAVILY — <https://zh.wikipedia.org/zh-hant/%E7%B5%95%E5%91%BD%E6%AF%92%E5%B8%AB> | 2→3 | 絕命毒師 | 100 | 87.000 | 1／2／23 | 34 |
| Compare-2／ON | 正式 | TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1681669647.A.0CB.html> | 7→4 | 絕命毒師 | 100 | 85.500 | 1／0／0 | 5 |
| Compare-2／ON | 正式 | TAVILY — <https://www.reddit.com/r/breakingbad/comments/1qq1ljs/what_makes_breaking_bad_so_great?tl=zh-hant> | 13→5 | 絕命毒師 | 100 | 84.000 | 無可用內文，回退 | — |
| Compare-3／ON | 正式 | TAVILY — <https://ko.wikipedia.org/wiki/%EC%98%A4%EC%A7%95%EC%96%B4_%EA%B2%8C%EC%9E%84> | 1→1 | 오징어 게임 | 100 | 87.000 | 2／16／166 | 224 |
| Compare-3／ON | 正式 | TAVILY — <https://www.squidgameunleashed.com/kr> | 3→2 | 오징어 게임 | 100 | 78.000 | 3／2／2 | 23 |
| Compare-3／ON | 正式 | TAVILY — <https://www.youtube.com/playlist?list=PLL1qZqiuec_Tcf84QxPLwj7m0N8ZFLnQQ> | 4→3 | 오징어 게임 | 100 | 78.000 | 2／2／2 | 18 |
| Compare-3／ON | 正式 | TMDB_CATALOG — <https://www.themoviedb.org/tv/93405> | —→4 | — | 100 | 75.000 | 本地，不適用 | — |
| Compare-3／ON | 正式 | TAVILY — <https://www.dcard.tw/f/handicrafts/p/237310436> | 5→5 | 오징어 게임 | 75 | 66.750 | 無可用內文，回退 | — |
| Compare-4／ON | 正式 | TAVILY — <https://en.wikipedia.org/wiki/Dark_(TV_series)> | 1→1 | dark | 100 | 96.230 | 1／3／55 | 69 |
| Compare-4／ON | 正式 | TAVILY — <https://www.facebook.com/netflixus/videos/the-beginning-is-the-end-and-the-end-is-the-beginning-dark/1133933315716288> | 5→2 | dark | 100 | 87.906 | 1／5／11 | 31 |
| Compare-4／ON | 正式 | TAVILY — <https://www.imdb.com/title/tt5753856> | 3→3 | dark | 100 | 86.250 | 無可用內文，回退 | — |
| Compare-4／ON | 正式 | TAVILY — <https://www.rottentomatoes.com/tv/dark> | 2→4 | dark | 100 | 86.250 | 1／6／5 | 28 |
| Compare-4／ON | 正式 | TAVILY — <https://www.netflix.com/in/title/80100172> | 7→5 | dark | 100 | 85.500 | 1／2／2 | 13 |
| Compare-5／ON | AI：Stranger Things | TAVILY — <https://m.imdb.com/title/tt4574334> | 3→1 | stranger things | 100 | 96.250 | 2／6／58 | 86 |
| Compare-5／ON | AI：Stranger Things | TAVILY — <https://collider.com/stranger-things-other-worlds-spin-off-release-window-2028> | 2→2 | stranger things | 100 | 88.000 | 2／4／20 | 42 |
| Compare-5／ON | AI：Stranger Things | TAVILY — <https://www.netflix.com/title/80057281> | 4→3 | stranger things | 100 | 85.500 | 2／2／8 | 24 |
| Compare-6／ON | 正式 | TAVILY — <https://www.netflix.com/tudum/squid-game> | 8→1 | squid game | 100 | 95.500 | 2／18／255 | 319 |
| Compare-6／ON | 正式 | TAVILY — <https://www.rottentomatoes.com/tv/squid_game> | 3→2 | squid game | 100 | 91.480 | 2／10／57 | 97 |
| Compare-6／ON | 正式 | TAVILY — <https://en.wikipedia.org/wiki/Squid_Game> | 1→3 | squid game | 100 | 87.000 | 2／11／153 | 196 |
| Compare-6／ON | 正式 | TAVILY — <https://www.imdb.com/title/tt10919420> | 17→4 | squid game | 100 | 86.250 | 2／0／0 | 10 |
| Compare-6／ON | 正式 | TAVILY — <https://www.netflix.com/title/81040344> | 7→5 | squid game | 100 | 85.500 | 2／5／16 | 41 |
| Compare-7／ON | 無可列出的正式／AI 頁 | — | — | — | — | — | — | — |
| Compare-8／ON | 正式 | TAVILY — <https://en.wikipedia.org/wiki/Westworld> | 1→1 | westworld | 100 | 87.000 | 1／18／36 | 95 |
| Compare-8／ON | 正式 | TAVILY — <https://m.imdb.com/title/tt0475784> | 4→2 | westworld | 100 | 86.250 | 1／3／33 | 47 |
| Compare-8／ON | 正式 | TAVILY — <https://www.rottentomatoes.com/tv/westworld> | 5→3 | westworld | 100 | 86.250 | 1／5／5 | 25 |
| Compare-8／ON | 正式 | TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1477319583.A.493.html> | 11→4 | westworld | 100 | 85.500 | 無可用內文，回退 | — |
| Compare-8／ON | 正式 | TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1524499663.A.F6D.html> | 12→5 | westworld | 100 | 85.500 | 無可用內文，回退 | — |
| Compare-9／ON | 正式 | TAVILY — <https://m.imdb.com/title/tt7440726> | 6→1 | your honor | 100 | 86.250 | 2／7／43 | 74 |
| Compare-9／ON | 正式 | TAVILY — <https://www.rottentomatoes.com/tv/your_honor_2020> | 4→2 | your honor | 100 | 86.250 | 2／12／12 | 58 |
| Compare-9／ON | 正式 | TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1613401895.A.D38.html> | 7→3 | your honor | 100 | 85.500 | 無可用內文，回退 | — |
| Compare-9／ON | 正式 | TAVILY — <https://tv.apple.com/se/show/your-honor/umc.cmc.1dmuuj2ejlx54k7nr5uvhos4a> | 8→4 | your honor | 100 | 78.000 | 無可用內文，回退 | — |
| Compare-9／ON | 正式 | TAVILY — <https://www.flashback.org/t3287947> | 10→5 | your honor | 100 | 78.000 | 無可用內文，回退 | — |
| Compare-10／ON | 無可列出的正式／AI 頁 | — | — | — | — | — | — | — |
| Compare-1／OFF | 正式 | TAVILY — <https://www.rottentomatoes.com/tv/breaking_bad> | 10→1 | breaking bad | 100 | 95.912 | OFF 未產生 | — |
| Compare-1／OFF | 正式 | TAVILY — <https://www.imdb.com/title/tt0903747> | 13→2 | breaking bad | 100 | 95.696 | OFF 未產生 | — |
| Compare-1／OFF | 正式 | TAVILY — <https://www.themoviedb.org/tv/1396-breaking-bad?language=en-US> | 6→3 | breaking bad | 100 | 95.469 | OFF 未產生 | — |
| Compare-1／OFF | 正式 | TAVILY — <https://www.netflix.com/title/70143836> | 11→4 | breaking bad | 100 | 85.500 | OFF 未產生 | — |
| Compare-1／OFF | 正式 | TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1384746064.A.061.html> | 19→5 | breaking bad | 100 | 85.500 | OFF 未產生 | — |
| Compare-2／OFF | 正式 | TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1776172210.A.A51.html> | 16→1 | 絕命毒師 | 100 | 93.594 | OFF 未產生 | — |
| Compare-2／OFF | 正式 | TAVILY — <https://www.dcard.tw/f/netflix/p/259548321> | 9→2 | 絕命毒師 | 100 | 91.322 | OFF 未產生 | — |
| Compare-2／OFF | 正式 | TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1742014321.A.741.html> | 15→3 | 絕命毒師 | 100 | 89.885 | OFF 未產生 | — |
| Compare-2／OFF | 正式 | TAVILY — <https://zh.wikipedia.org/zh-hant/%E7%B5%95%E5%91%BD%E6%AF%92%E5%B8%AB> | 2→4 | 絕命毒師 | 100 | 87.000 | OFF 未產生 | — |
| Compare-2／OFF | 正式 | TAVILY — <https://www.ptt.cc/bbs/EAseries/M.1655024666.A.E18.html> | 17→5 | 絕命毒師 | 100 | 85.500 | OFF 未產生 | — |
| Compare-3／OFF | 正式 | TAVILY — <https://namu.wiki/w/%EC%98%A4%EC%A7%95%EC%96%B4%20%EA%B2%8C%EC%9E%84(%EC%8B%9C%EC%A6%8C%201)> | 3→1 | 오징어 게임 | 100 | 88.000 | OFF 未產生 | — |
| Compare-3／OFF | 正式 | TAVILY — <https://ko.wikipedia.org/wiki/%EC%98%A4%EC%A7%95%EC%96%B4_%EA%B2%8C%EC%9E%84> | 1→2 | 오징어 게임 | 100 | 87.000 | OFF 未產生 | — |
| Compare-3／OFF | 正式 | TAVILY — <https://www.themoviedb.org/tv/93405/season/1/cast?language=ko-KR> | 5→3 | 오징어 게임 | 100 | 87.000 | OFF 未產生 | — |
| Compare-3／OFF | 正式 | TAVILY — <https://blog.naver.com/jrkimceo/222539638374> | 6→4 | 오징어 게임 | 100 | 78.000 | OFF 未產生 | — |
| Compare-3／OFF | 正式 | TAVILY — <https://www.squidgameunleashed.com/kr> | 7→5 | 오징어 게임 | 100 | 78.000 | OFF 未產生 | — |
| Compare-4／OFF | 正式 | TAVILY — <https://en.wikipedia.org/wiki/Dark_(TV_series)> | 1→1 | dark | 100 | 96.230 | OFF 未產生 | — |
| Compare-4／OFF | 正式 | TAVILY — <https://www.ptt.cc/bbs/Steam/M.1770052872.A.FFE.html> | 20→2 | dark | 100 | 92.937 | OFF 未產生 | — |
| Compare-4／OFF | 正式 | TAVILY — <https://www.instagram.com/p/DeGW3_QEVGb> | 12→3 | dark | 100 | 87.718 | OFF 未產生 | — |
| Compare-4／OFF | 正式 | TAVILY — <https://music.amazon.com.mx/tracks/B0H2WTSWD8> | 7→4 | dark | 100 | 86.779 | OFF 未產生 | — |
| Compare-4／OFF | 正式 | TAVILY — <https://www.imdb.com/title/tt5753856> | 10→5 | dark | 100 | 86.250 | OFF 未產生 | — |
| Compare-5／OFF | 無可列出的正式／AI 頁 | — | — | — | — | — | — | — |
| Compare-6／OFF | 正式 | TAVILY — <https://www.netflix.com/tudum/squid-game> | 11→1 | squid game | 100 | 95.500 | OFF 未產生 | — |
| Compare-6／OFF | 正式 | TAVILY — <https://www.dcard.tw/f/twice/p/260568328> | 17→2 | squid game | 100 | 92.599 | OFF 未產生 | — |
| Compare-6／OFF | 正式 | TAVILY — <https://www.rottentomatoes.com/tv/squid_game> | 4→3 | squid game | 100 | 91.480 | OFF 未產生 | — |
| Compare-6／OFF | 正式 | TAVILY — <https://www.ptt.cc/bbs/PVC-GK/M.1754300966.A.06E.html> | 12→4 | squid game | 100 | 91.218 | OFF 未產生 | — |
| Compare-6／OFF | 正式 | TAVILY — <https://www.dcard.tw/f/netflix/p/259252537> | 9→5 | squid game | 100 | 90.946 | OFF 未產生 | — |
| Compare-7／OFF | 無可列出的正式／AI 頁 | — | — | — | — | — | — | — |
| Compare-8／OFF | 正式 | TMDB_CATALOG — <https://www.themoviedb.org/tv/63247> | —→1 | — | 100 | 75.000 | 本地，不適用 | — |
| Compare-9／OFF | 正式 | TAVILY — <https://m.imdb.com/title/tt7440726> | 3→1 | your honor | 100 | 86.250 | OFF 未產生 | — |
| Compare-9／OFF | 正式 | TAVILY — <https://www.rottentomatoes.com/tv/your_honor_2020> | 2→2 | your honor | 100 | 86.250 | OFF 未產生 | — |
| Compare-9／OFF | 正式 | TAVILY — <https://www.ptt.cc/bbs/KoreaDrama/M.1716340566.A.666.html> | 4→3 | your honor | 100 | 85.500 | OFF 未產生 | — |
| Compare-9／OFF | 正式 | TAVILY — <https://www.ptt.cc/man/RockMetal/D3FE/D2A3/D4AB/DBD8/M.1271954523.A.9C1.html> | 6→4 | your honor | 100 | 85.500 | OFF 未產生 | — |
| Compare-9／OFF | 正式 | TAVILY — <https://www.ptt.cc/man/lyrics/DB64B/DDDF/DD16/D4A2/M.1119413414.A.111.html> | 12→5 | your honor | 100 | 85.500 | OFF 未產生 | — |
| Compare-10／OFF | 無可列出的正式／AI 頁 | — | — | — | — | — | — | — |

## 演員區與前五網頁分開觀察

| 案例／模式 | 人物狀態／ID | 人物候選 | 影集區 TV ID／作品／角色類別 | 正式前 5 的 originalQuery 分布 |
|---|---|---|---|---|
| Compare-9／ON | ONE_ACTOR／17419 | 17419／Bryan Cranston | 279471／Malcolm in the Middle: Life's Still Unfair／MAIN<br>247767／The Studio／MAIN<br>86430／Your Honor／MAIN<br>64199／Sneaky Pete／MAIN<br>337563／Breaking Bad: Original Minisodes／MAIN<br>1396／Breaking Bad／MAIN<br>25126／Fallen／MAIN<br>1100／How I Met Your Mother／MAIN<br>2004／Malcolm in the Middle／MAIN<br>4238／The King of Queens／MAIN | your honor 5 筆 |
| Compare-9／OFF | ONE_ACTOR／17419 | 17419／Bryan Cranston | 279471／Malcolm in the Middle: Life's Still Unfair／MAIN<br>247767／The Studio／MAIN<br>86430／Your Honor／MAIN<br>64199／Sneaky Pete／MAIN<br>337563／Breaking Bad: Original Minisodes／MAIN<br>1396／Breaking Bad／MAIN<br>25126／Fallen／MAIN<br>1100／How I Met Your Mother／MAIN<br>2004／Malcolm in the Middle／MAIN<br>4238／The King of Queens／MAIN | your honor 5 筆 |
| Evaluation-A02／ON | ONE_ACTOR／84497 | 84497／Aaron Paul | 80054／Truth Be Told／MAIN<br>63247／Westworld／MAIN<br>65227／The Path／MAIN<br>337563／Breaking Bad: Original Minisodes／MAIN<br>1396／Breaking Bad／MAIN<br>4392／Big Love／MAIN<br>349／Point Pleasant／MAIN<br>60059／Better Call Saul／GUEST<br>42009／Black Mirror／GUEST<br>1606／Ghost Whisperer／GUEST | truth be told 3 筆；westworld 2 筆 |
| Evaluation-A03／ON | SEVERAL_ACTORS／未選定 | 73249／Lee Jung-jae<br>6570862／Lee Jung-jae | 無 | 無正式結果 |
| Evaluation-A04／ON | ONE_ACTOR／1868413 | 1868413／Greg Hsu | 245265／正港分局／MAIN<br>230351／노 웨이 아웃: 더 룰렛／MAIN<br>111391／路(ルウ)～台湾エクスプレス～／MAIN<br>95717／想見你／MAIN<br>94384／罪夢者／MAIN<br>78209／1006的房客／MAIN<br>76510／我的男孩／MAIN<br>73268／稍息立正我愛你／MAIN<br>81898／姜老師，妳談過戀愛嗎？／MAIN<br>81899／戀愛沙塵暴／MAIN | 正港分局 5 筆 |
| Evaluation-A05／ON | NOT_AN_ACTOR／未選定 | 無 | 無 | 無正式結果 |

分布只按已保留的來源查詢詞觀察，不取代逐頁的人工作品／參演查核。Bryan Cranston 在 ON／OFF 都是前五全部 your honor，不能宣稱 #54 已在公開 API 呈現分散；Aaron Paul 在本輪 ON 題庫前五為 truth be told 3 筆、westworld 2 筆，未見 #53 的 Cambridge 字典與 2015 同名劇 URL，但不據此宣稱所有誤收都修完。Lee Jung-jae 仍停在同名人物待選，沒有自行選人追加請求。

## 三點觀察與判讀限制

1. **整頁資料不是每頁都有，完整劇名的 K 也已飽和。** 10 題比較的 ON 正式前五共 35 列，其中 34 列來源 TAVILY、26 列有 keywordEvidence、8 列無可用內文而回退，另 1 列為本地頁。26 列有計數證據的 K 全部為 100；其中 5 列 bodyMatches=0，但標題／摘要已使 coverage=100。次數不同沒有在這些頁面拉開 K，不能用完整劇名的排名差異證明頻次加分效果；這些是頁列觀察，非不同網站的全網覆蓋率。
2. **本輪沒有證據顯示整頁必然更慢或更快。** 排除錯誤的 8 組中位數約 2.360／2.461 秒（ON／OFF），但候選池與流程未固定、各只跑一次。OFF 的 AI 503 與 Tavily 逾時必須保留並排除純效能推論；Tavily 逾時的 Westworld 仍顯示 1 筆本地結果，沒有把錯誤當成成功或偷偷重試。
3. **原始名次可以追溯，排序與演員分散仍要分開看。** 有效且雙方皆 RESULTS 的 6 個查詢，前五共同 URL 只有 2～3 筆，來源即時結果本身已有變化，不能全部歸因於 K。Bryan 前五仍集中同劇；Aaron 本輪涵蓋 2 個來源作品。正式結果、AI 推測與待確認診斷均分開記錄，沒有以有結果代替 Precision@5 或參演正確性。

26 題狀態合計：NO_RESULTS 9、AI_CANDIDATES 12、RESULTS 4、AMBIGUOUS 1；9 列完整快照命中。包含重複題，不是 26 個獨立樣本，不與 #59 直接計算品質提升。人工相關性、其他可接受作品與參演證據仍由審查者判讀。

## 建置與提交範圍

在固定 main 上執行 `.\mvnw.cmd clean verify`：**639 tests，0 failures、0 errors、0 skipped，BUILD SUCCESS**。本輪沒有改程式，僅新增本報告；探測腳本、用量中繼摘要、log 與資料庫留在 repo 外／ignored 檔案，沒有提交供應商原始回應全文或金鑰。

依協作指示只推送分支，由 Claude 開 PR、審查與合併；本次不開 PR、不合併、不繼續額外實測。
