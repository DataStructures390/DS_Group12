# D 組 45 題測試查詢題庫（草稿，待組員審查）

- 版本：依組員 2026-12-04 回覆修訂；目前為待放入 Git 分支的工作稿
- 狀態：**題目結構已整理；尚未實測；不是正式評分結果**
- 範圍：45 筆，依 `docs/tasks/D-evaluation-ui-report.md` 的八類分配
- 來源優先順序：專案已查核的 `src/main/resources/data/aliases/popular-aliases.json`、`docs/aliases/series-research.md`、C 提供的 `docs/fallback/evaluation-subset.md`

## 判讀與填寫規則

1. `TMDB TV ID` 是預期作品的識別碼，不代表系統已經命中，也不代表此作品是唯一可接受答案。
2. `VERIFIED` 的跨語言別名沿用專案 JSON 的查核狀態與來源網址；本次整理沒有重新呼叫 TMDB。
3. 劇情描述題保留 C 的原始題目與來源註記。回傳其他符合線索的作品時，須人工判斷，不可只按單一 ID 判錯。
4. 範圍外題預期是不列為目標真人影集；不填 TV ID。若系統回傳同名或相關作品，須人工檢查其媒體類型，不能把「有結果」直接當錯或對。
5. 刁鑽題中有歧義的查詢，接受誠實的無結果／要求澄清；不可強迫系統猜中出題者心中的答案。
6. 演員題依 `docs/aliases/actor-search.md` 規則檢查演員作品區與一般網頁續搜區，兩者分開記錄。A05「郁方」保留為防止系統亂編的負向測試，不列入命中率分母；A04 許光漢以 2019 年《想見你》電視劇為參考作品。
7. 短的常用字劇名（Z03「闇」、E03「Dark」）：系統辨識出預期作品（TV ID 相符）即算作品命中；正式網頁結果的相關性另外逐筆人工判斷，不因作品命中就視為網頁相關。（依 B 2026-12-11 建議）
8. 演員作品區出現 TMDB 未排除類型的衍生短片集（例如 A01、A02 的 Breaking Bad: Original Minisodes，TV ID 337563）時，不算錯誤，但在備註欄記錄。這是演員作品篩選規則的限制，寫入報告限制段落。（依 B 2026-12-11 建議）
9. 本文件所有題目初始狀態均為 `NOT RUN`。人工相關性、候選正確性、參演確認欄位由 D 實際測試後填寫，不得由 AI 自動補分。

## 1. 正式劇名（英文）— 6 題

| ID | 查詢 | 預期作品 | TMDB TV ID | 判斷依據 | 狀態 |
|---|---|---|---:|---|---|
| E01 | Breaking Bad | Breaking Bad | 1396 | `popular-aliases.json` 英文正式別名，來源欄有 Wikipedia 條目 | NOT RUN |
| E02 | Stranger Things | Stranger Things | 66732 | 同上，英文正式別名 | NOT RUN |
| E03 | Dark | Dark | 70523 | 同上，英文正式別名；常用字，依規則 7 作品命中與網頁相關性分開判斷 | NOT RUN |
| E04 | Squid Game | Squid Game | 93405 | 同上，英文正式別名 | NOT RUN |
| E05 | Game of Thrones | Game of Thrones | 1399 | 同上，英文正式別名 | NOT RUN |
| E06 | Peaky Blinders | Peaky Blinders | 60574 | 同上，英文正式別名 | NOT RUN |

## 2. 中文譯名 — 6 題

| ID | 查詢 | 預期作品 | TMDB TV ID | 判斷依據 | 狀態 |
|---|---|---|---:|---|---|
| Z01 | 絕命毒師 | Breaking Bad | 1396 | `popular-aliases.json` 中 `zh-Hant`、`VERIFIED` 別名 | NOT RUN |
| Z02 | 怪奇物語 | Stranger Things | 66732 | 同上，`zh-Hant`、`VERIFIED` | NOT RUN |
| Z03 | 闇 | Dark | 70523 | 同上，`zh-Hant`、`VERIFIED`；單字常用字，依規則 7 作品命中與網頁相關性分開判斷 | NOT RUN |
| Z04 | 魷魚遊戲 | Squid Game | 93405 | 同上，`zh-Hant`、`VERIFIED` | NOT RUN |
| Z05 | 冰與火之歌：權力遊戲 | Game of Thrones | 1399 | 同上，`zh-Hant`、`VERIFIED` | NOT RUN |
| Z06 | 浴血黑幫 | Peaky Blinders | 60574 | 同上，`zh-Hant`、`VERIFIED` | NOT RUN |

## 3. 日文、韓文名稱 — 6 題

| ID | 查詢 | 預期作品 | TMDB TV ID | 判斷依據 | 狀態 |
|---|---|---|---:|---|---|
| J01 | ブレイキング・バッド | Breaking Bad | 1396 | `popular-aliases.json` 中 `ja`、`VERIFIED` 別名 | NOT RUN |
| J02 | 기묘한 이야기 | Stranger Things | 66732 | 同上，`ko`、`VERIFIED` 別名 | NOT RUN |
| J03 | ダーク | Dark | 70523 | 同上，`ja`、`VERIFIED` 別名 | NOT RUN |
| J04 | 오징어 게임 | Squid Game | 93405 | 同上，`ko`、`VERIFIED` 別名 | NOT RUN |
| J05 | ゲーム・オブ・スローンズ | Game of Thrones | 1399 | 同上，`ja`、`VERIFIED` 別名 | NOT RUN |
| J06 | 피키 블라인더스 | Peaky Blinders | 60574 | 同上，`ko`、`VERIFIED` 別名 | NOT RUN |

## 4. 劇名＋心得／影評 — 6 題

這一類測試劇名與一般評論意圖詞併用時，系統是否仍能辨識作品。評論意圖詞本身不代表需要找到評論文章；依搜尋系統實際回傳內容人工評估。

| ID | 查詢 | 預期作品 | TMDB TV ID | 判斷依據 | 狀態 |
|---|---|---|---:|---|---|
| R01 | Breaking Bad review | Breaking Bad | 1396 | 劇名依 E01 專案已查核別名；`review` 為測試附加詞 | NOT RUN |
| R02 | Stranger Things 心得 | Stranger Things | 66732 | 劇名依 E02；`心得` 為測試附加詞 | NOT RUN |
| R03 | Game of Thrones ending review | Game of Thrones | 1399 | 劇名依 E05；測試結局評論意圖詞 | NOT RUN |
| R04 | Dark 影集心得 | Dark | 70523 | 劇名依 E03；測試中文評論意圖詞 | NOT RUN |
| R05 | Peaky Blinders 評價 | Peaky Blinders | 60574 | 劇名依 E06；測試中文評價意圖詞 | NOT RUN |
| R06 | Squid Game review | Squid Game | 93405 | 劇名依 E04；`review` 為測試附加詞 | NOT RUN |

## 5. 劇情描述（需要補救）— 6 題

以下沿用 `docs/fallback/evaluation-subset.md` 的 P01–P06 原始查詢、預期作品、來源代號及人工檢查點。

| ID | 查詢 | 預期作品／TMDB TV ID | 判斷依據與人工檢查點 | 狀態 |
|---|---|---|---|---|
| P01 | 一位罹癌的高中化學老師和以前的學生一起製毒，想替家人留錢 | Breaking Bad／1396 | C 子集 S1；劇情候選須驗證並標 AI 推測，別把電影或人物頁當影集 | NOT RUN |
| P02 | 霍金斯鎮男孩失蹤後，朋友遇到有超能力、來自實驗室的女孩 | Stranger Things／66732 | C 子集 S2；來源明確，人工確認結果為影集而非人物／電影頁 | NOT RUN |
| P03 | 德國小鎮孩子失蹤，四個家庭的祕密牽連到三代人的時間謎團 | Dark／70523 | C 子集 S3；不能把英文 dark 的一般形容詞網頁當作品 | NOT RUN |
| P04 | 一群欠債的人接受邀請，用命參加韓國的兒童遊戲爭取獎金 | Squid Game／93405 | C 子集 S4；排除同主題實境節目與遊戲頁 | NOT RUN |
| P05 | 文明崩潰多年後，Joel 帶著十四歲的 Ellie 離開隔離區穿越美國 | The Last of Us／100088 | C 子集 S5 劇情、S7 ID；A 於 2026-12-04 確認在其資料庫清單內 | NOT RUN；A 12/4 確認在清單內 |
| P06 | 維斯特洛七大王國裡，各方家族為了王位彼此爭權 | Game of Thrones／1399 | C 子集 S6、S8；排除前傳、遊戲或只有類似政治題材的結果 | NOT RUN |

## 6. 範圍外（電影、動畫、綜藝）— 5 題

預期：不得把這些查詢當成符合本專案範圍的真人影集。依組員指示，逐題附上 TMDB 對應頁面與媒體類型；動畫與綜藝即使是 TV 頁，也仍屬範圍外。

| ID | 查詢 | 預期結果 | TMDB TV ID | 判斷依據／待辦 | 狀態 |
|---|---|---|---|---|---|
| O01 | 鬼滅之刃 | 動畫影集，範圍外 | TV 85937 | TMDB 頁面明列 Demon Slayer: Kimetsu no Yaiba (2019)，genre：Animation | VERIFIED — TMDB 頁面核對 |
| O02 | 進擊的巨人 | 動畫影集，範圍外 | TV 1429 | TMDB 頁面明列 Attack on Titan (2013)，genre：Animation | VERIFIED — TMDB 頁面核對 |
| O03 | Toy Story | 動畫電影，範圍外 | Movie 862 | ACMI 電影資料頁標示 Film，並列 TMDB-Movie 862；TMDB 官方頁面目前無法由檢索工具讀取 | NEED TMDB PAGE CHECK；第三方交叉佐證 |
| O04 | Avengers Endgame | 電影，範圍外 | Movie 299534 | ACMI 電影資料頁標示電影作品並列 TMDB-Movie 299534；TMDB 官方頁面目前無法由檢索工具讀取 | NEED TMDB PAGE CHECK；第三方交叉佐證 |
| O05 | Running Man | 綜藝／實境節目，範圍外 | TV 33238 | TMDB 頁面明列 Running Man (2010)，genre：Comedy、Reality，Type：Reality；簡介亦說明為韓國代表性綜藝節目 | VERIFIED — TMDB 頁面核對 |

## 7. 刁鑽詞與錯字 — 5 題

以下沿用 C 子集 T01–T05。歧義題不指定唯一答案；負例不宣稱已證明全球不存在同名作品。

| ID | 查詢 | 預期／TMDB TV ID | 判斷依據與人工檢查點 | 狀態 |
|---|---|---|---|---|
| T01 | 獄方 | 歧義／待確認；不指定 ID | C 子集：A 的 #44 失敗案例；不可硬當成「郁方」。記錄實際候選與各篩選計數 | NOT RUN |
| T02 | 芒果 | 歧義／不指定 ID | C 子集：A 的 #44 案例；水果頁不能當成影集證據，也不預斷所有同名作品都不存在 | NOT RUN |
| T03 | Braking Bad | 出題者意圖為 Breaking Bad／1396 | C 子集：人工製造少一個 e 的錯字；不新增為已查核別名；目標作品依 E01 | NOT RUN |
| T04 | 老白 | 有歧義／不指定唯一 ID | C 子集：A 表格只支持當次系統曾推測 Breaking Bad，不是此詞唯一對應作品的外部證據 | NOT RUN |
| T05 | 不存在的影集測試詞C2026 | 自寫合成負例／不指定 ID | C 子集：不編造劇名、網址或確認狀態；不能聲稱已證明全球沒有同名作品 | NOT RUN |

## 8. 演員名字（台、韓、美）— 5 題

依 `docs/aliases/actor-search.md`：名字需與 TMDB 人物姓名或別名完全相同（忽略大小寫、全半形與多餘空白）；只認 TMDB `Acting`。同名人物需由使用者選擇。演員作品區最多 10 部，需分開記錄作品區與網頁續搜區。

| ID | 查詢 | 已有依據的一個參演作品／TMDB TV ID | 判斷依據與人工檢查點 | 狀態 |
|---|---|---|---|---|
| A01 | Bryan Cranston | Breaking Bad／1396 | C 子集 S1 cast；A 的 #44 清單亦包含。前三／五筆是否集中同劇另記；337563 依規則 8 只記備註 | NOT RUN |
| A02 | Aaron Paul | Breaking Bad／1396 | C 子集 S1 cast；需確認人物身分，不可把電影作品當真人影集；337563 依規則 8 只記備註。網頁區的同名劇、字典頁依規則 6 與演員區分開記錄 | NOT RUN |
| A03 | Lee Jung-jae | Squid Game／93405 | C 子集 S4、S9 cast。TMDB 有兩位同名人物（73249、6570862，見 12/03 實測），系統依規則停下讓使用者選擇，這是正確行為：列出同名候選且包含 73249 即算正確；選定 73249 後，作品清單要包含 Squid Game 93405。其他有證據的真人影集亦可接受。（依 B 2026-12-11 建議；73249 對應 Squid Game 主演者由 B 依 TMDB 確認，評估時再看一次人物頁） | NOT RUN |
| A04 | 許光漢 | 想見你（2019 電視劇）／95717 | TheTVDB 條目確認 2019-11-17 首播、CTV (TW)、Original Country Taiwan，並將 TheMovieDB.com 連結指向 https://www.themoviedb.org/tv/95717；S10 中視來源支持許光漢參演。與 2022 電影版分開 | NOT RUN；TV ID 95717 已交叉確認，待實測 |
| A05 | 郁方 | 不指定 ID／不列入命中率分母 | 組員確認：查不到可靠資料就不補；保留作為「系統不會亂編」的負向測試。記錄系統是否捏造身分或參演作品 | NOT RUN；負向測試 |

## 來源索引

### 專案內來源

- `src/main/resources/data/aliases/popular-aliases.json`：E01–E06、Z01–Z06、J01–J06 的正式別名、語言、來源 URL、`checkedAt` 與 `VERIFIED` 狀態。
- `docs/aliases/series-research.md`：別名研究紀錄及作品識別資料。
- `docs/aliases/actor-search.md`：演員辨識、作品篩選、同名與限制規則。
- `docs/fallback/evaluation-subset.md`：P01–P06、T01–T05、A01–A05 的原始題目、來源代號及注意事項。
- `docs/tasks/D-evaluation-ui-report.md`：45 題類型、數量與驗收要求。

### C 子集外部來源（沿用原文件代號）

- S1：Netflix Breaking Bad 簡介與演員 — https://www.netflix.com/title/70143836
- S2：Netflix Stranger Things 第一季回顧 — https://www.netflix.com/tudum/articles/stranger-things-season-1-recap
- S3：Netflix Dark 簡介 — https://www.netflix.com/title/80100172
- S4：Netflix Squid Game 簡介與演員 — https://www.netflix.com/title/81040344
- S5：HBO／WBD The Last of Us 官方新聞稿 — https://press.wbd.com/us/media-release/hbo-0/last-us/hbo-original-drama-series-last-us-debuts-january-15
- S6：WBD 官方新聞稿中的 Game of Thrones 影集介紹 — https://press.wbd.com/na/media-release/warner-bros-games-launches-game-thrones-dragonfire?language_content_entity=en
- S7：Wikidata Q87131973，TMDB TV series ID 100088 — https://www.wikidata.org/wiki/Q87131973（僅作 ID 對照，不是劇情來源或本次 TMDB API 查詢）
- S8：專案既有已查核 ID／名稱，見 `popular-aliases.json` 與 `docs/aliases/series-research.md`。
- S9：Netflix Squid Game 演員介紹 — https://www.netflix.com/tudum/articles/squid-game-season-2-cast
- S10：中視《想見你》2019-12-01 新聞 — https://www.ctv.com.tw/Article/愛情推理劇-想見你-將展開穿越劇情-中視新聞-20191201
- A04 補充查核：TheTVDB《想見你》資料（2019-11-17 首播、CTV (TW)、Taiwan；On Other Sites 的 TheMovieDB.com 連結實際指向 /tv/95717）— https://www.thetvdb.com/series/someday-or-one-day；FMDb series/95717 — https://fmdb.mov/series/95717。TMDB 官方頁面 URL 已對應，但目前檢索工具無法讀取該頁內容。
- O01：TMDB Demon Slayer TV 85937 — https://www.themoviedb.org/tv/85937（頁面明列 2019、Animation）
- O02：TMDB Attack on Titan TV 1429 — https://www.themoviedb.org/tv/1429（頁面明列 2013、Animation）
- O03：TMDB Toy Story movie 862 — https://www.themoviedb.org/movie/862；ACMI 電影資料頁標示 Film 並對應 TMDB-Movie 862 — https://www.acmi.net.au/works/100353--toy-story/（TMDB 頁面內容未能直接讀取）
- O04：TMDB Avengers: Endgame movie 299534 — https://www.themoviedb.org/movie/299534；ACMI 電影資料頁標示電影作品並對應 TMDB-Movie 299534 — https://www.acmi.net.au/works/119661--avengers-endgame/（TMDB 頁面內容未能直接讀取）
- O05：TMDB Running Man TV 33238 — https://www.themoviedb.org/tv/33238（頁面明列 2010、Reality genre 與 Type: Reality）

注意：A04 的 95717 已由 TheTVDB 條目的 TheMovieDB.com 外部連結直接對應至 https://www.themoviedb.org/tv/95717；該條目也確認 2019-11-17 首播、台灣 CTV 與台灣原產地。TMDB 官方頁內容目前因檢索端存取限制無法讀取，但來源連結與 TheTVDB 條目資訊一致；S10 支持許光漢參演。不得拿 2022 電影版 ID 代替。範圍外題 O01、O02、O05 已直接核對 TMDB 的 Animation／Reality；O03、O04 的 TMDB 頁面未能直接讀取，另以 ACMI 電影資料頁交叉確認作品類型和 TMDB Movie ID。郁方無可靠資料，保留為不計分的防亂編測試。

## 實測記錄欄位（由 D／A 填寫）

命中率分母規則：A05「郁方」為負向防亂編測試，不納入命中率／Precision@5 分母；其餘有明確預期作品的題目依實際測試結果計算。範圍外題目另計誤收／錯誤納入情形，不當作一般正向命中題。

每次評估需記錄：

- repository commit SHA／版本
- 來源供應商（Tavily、Brave 分開跑）
- 模型／提示版本（若適用）
- 快取是否冷啟動
- 正式結果前五筆及各筆 Series ID
- AI「可能是」候選（與正式結果分開）
- 演員人物 ID、作品 ID、是否確認參演
- 各階段篩選計數、實際請求數、延遲
- 人工相關／不相關／待確認、候選正確性、可接受的其他作品與理由

不要在尚未實測前填命中率、Precision@5、Zero-result Rate 或任何改善百分比。`evaluation/generated/` 的原始輸出依任務文件規定不提交；摘要數字應可追溯到原始輸出與人工評分。
