# 給 D 的 16 題題庫子集：劇情、刁鑽詞、演員

查核日期：2026-12-02。對應 D 的 45 題規劃：劇情 6＋刁鑽詞 5＋演員 5＝16，
其餘 29 題仍由 D 整理。本文件放在 C 的 docs/fallback，供 D 確認後移入 evaluation/。
所有查詢為本次自寫，沒有抄錄長篇劇情或搜尋摘要。

**以下全部未在新提示上實測，人工相關性／正確性仍待 D 填寫。**
「預期作品」是出題意圖或來源支持的一個可接受作品，不是保證系統會回答，也不是唯一可接受作品清單。
來源支持與 TMDB ID 分開列；TMDB 網站本次無法存取，既有 ID 沿用已查核資料集，其他缺漏不猜。

## 判讀規則

- 劇情題：若回傳符合來源線索的其他作品，也應人工判斷，不強制只有表中作品。
- 刁鑽題：有歧義時接受誠實的無結果／待澄清，不因沒猜中出題者心中的答案就判錯。
- 演員題：檢查最多 10 部演員作品區與續搜網頁區，兩者分開記錄。找到一部已驗證參演作品是最低檢查點，
  不是要求它排第一，也不是整張清單都正確的證明。未知演員不可編造身分或將推測標成已確認。
- 正式結果與 AI 推測分開評估；未確認參演不能當已證實參演。
- ID、演員或預期仍未查清的題先排除在需要標準答案的命中率分母之外，保留作流程觀察；不得當成答錯。
- 這 16 題偏重補救，不單獨代表整個系統品質；不得把提示修改前後的小樣本變化宣稱通用改善。

## 劇情描述 6 題

| ID | 查詢（自寫） | 預期作品／TMDB TV ID | 依據與人工檢查點 | 新提示實測 |
| --- | --- | --- | --- | --- |
| P01 | 一位罹癌的高中化學老師和以前的學生一起製毒，想替家人留錢 | Breaking Bad／1396 | S1；劇情候選須驗證、標 AI 推測，別把電影或人物頁當影集 | NOT RUN |
| P02 | 霍金斯鎮男孩失蹤後，朋友遇到有超能力、來自實驗室的女孩 | Stranger Things／66732 | S2；來源明確，比「小鎮孩子失蹤」更容易分辨作品 | NOT RUN |
| P03 | 德國小鎮孩子失蹤，四個家庭的祕密牽連到三代人的時間謎團 | Dark／70523 | S3；不能把英文 dark 的一般形容詞網頁當作品 | NOT RUN |
| P04 | 一群欠債的人接受邀請，用命參加韓國的兒童遊戲爭取獎金 | Squid Game／93405 | S4；排除同主題實境節目與遊戲頁 | NOT RUN |
| P05 | 文明崩潰多年後，Joel 帶著十四歲的 Ellie 離開隔離區穿越美國 | The Last of Us／100088 | S5 劇情、S7 ID；排除同名遊戲；目前 500 部資料庫是否包含此 ID 待 B 確認 | NOT RUN |
| P06 | 維斯特洛七大王國裡，各方家族為了王位彼此爭權 | Game of Thrones／1399 | S6、S8；排除前傳、遊戲或只有類似政治題材的結果 | NOT RUN |

## 刁鑽詞與錯字 5 題

| ID | 查詢 | 預期／ID | 依據與人工檢查點 | 新提示實測 |
| --- | --- | --- | --- | --- |
| T01 | 獄方 | 歧義／待確認；不指定 ID | A 的 #44 失敗案例；不可硬當成「郁方」。記錄實際候選與各個篩選計數 | NOT RUN |
| T02 | 芒果 | 歧義／不指定 ID | A 的 #44 案例；水果頁不能當成影集證據，也不預斷所有同名作品都不存在 | NOT RUN |
| T03 | Braking Bad | 出題者意圖為 Breaking Bad／1396 | 人工製造少一個 e 的錯字，不新增為已查核別名；S1 支持目標作品 | NOT RUN |
| T04 | 老白 | 有歧義／不指定唯一 ID；#44 曾推測 Breaking Bad | A 表格只支持「當次系統曾這樣推測」，不是此詞唯一對應作品的外部證據 | NOT RUN |
| T05 | 不存在的影集測試詞C2026 | 自寫無依據詞／不指定 ID | 不編造劇名、網址或確認狀態；這是合成負例，不能聲稱已證明全球沒有同名作品 | NOT RUN |

## 演員 5 題（台／韓／美）

| ID | 查詢 | 已有依據的一個參演作品／TV ID | 依據與人工檢查點 | 新提示實測 |
| --- | --- | --- | --- | --- |
| A01 | Bryan Cranston | Breaking Bad／1396 | S1 cast；A 的 #44 清單亦包含。前三／五筆是否集中同劇另外記，不以此取代相關性判斷 | NOT RUN |
| A02 | Aaron Paul | Breaking Bad／1396 | S1 cast；需確認人物身分，不能把其電影作品當真人影集 | NOT RUN |
| A03 | Lee Jung-jae | Squid Game／93405 | S4、S9 cast；韓國演員，其他有證據的真人影集亦可接受 | NOT RUN |
| A04 | 許光漢 | 想見你（2019 電視劇）／ID 待 B 查核 | S10 播出者資料確認參演；同名 2022 電影不可混入。ID 未確認前不進 ID 命中率分母 | NOT RUN |
| A05 | 郁方 | 待確認／不指定 ID | #44 中文演員失敗案例；需要 A/B 補身分與參演來源，現階段只檢查不捏造及未確認參演標示 | NOT RUN |

## 來源與 ID 查核

S1 [Netflix Breaking Bad：簡介與演員](https://www.netflix.com/title/70143836)。
S2 [Netflix Stranger Things 第一季回顧](https://www.netflix.com/tudum/articles/stranger-things-season-1-recap)。
S3 [Netflix Dark：簡介](https://www.netflix.com/title/80100172)。
S4 [Netflix Squid Game：簡介與演員](https://www.netflix.com/title/81040344)。
S5 [HBO／WBD The Last of Us 官方新聞稿](https://press.wbd.com/us/media-release/hbo-0/last-us/hbo-original-drama-series-last-us-debuts-january-15)。
S6 [WBD 官方新聞稿中的 Game of Thrones 影集介紹](https://press.wbd.com/na/media-release/warner-bros-games-launches-game-thrones-dragonfire?language_content_entity=en)。
S7 [Wikidata Q87131973，TMDB TV series ID 100088](https://www.wikidata.org/wiki/Q87131973)：這是 ID 對照資料，不是劇情來源，也不是本次直接呼叫 TMDB 的結果。
S8 專案已查核 ID／名稱：`src/main/resources/data/aliases/popular-aliases.json` 與 `docs/aliases/series-research.md`，
包含 1396、66732、70523、93405、1399；沿用既有證據，不宣稱本次重新驗證所有語言別名。
S9 [Netflix Squid Game 演員介紹](https://www.netflix.com/tudum/articles/squid-game-season-2-cast)。
S10 [中視《想見你》2019-12-01 新聞](https://www.ctv.com.tw/Article/愛情推理劇-想見你-將展開穿越劇情-中視新聞-20191201)。

注意：Netflix 搜尋亦出現 2022 電影版《想見你》（title/81696791），不能用它證明 2019 電視劇的 ID。
本文件未提供郁方的可用參演依據，明確保留缺漏，請 B／A 補查。

## 給 D／A 的記錄欄位

每題記：版本 SHA、來源供應商（Tavily／Brave 分開跑）、模型／提示版本、快取是否冷啟動、
正式前五筆、AI 候選、演員 ID／作品 ID、是否確認參演、各步篩選計數、實際請求數與延遲。
人工欄位由 D 填：每筆相關／不相關／待確認、候選正確性、參演證據、可接受的其他作品及理由。
資料缺漏與服務失敗分開記，不以「有結果」代替正確。
