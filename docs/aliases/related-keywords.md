# 相關關鍵字（demo 第 4 階段）

「Derive relative keywords by top-ranked web sites」：從排名前幾名的網頁，找出多個網頁共同提到的詞。程式在 `query/RelatedKeywordDeriver.java`，實作 A 在 #67 定義的 `RelatedKeywordSource`，由 `query/RelatedKeywordConfiguration.java` 註冊，結果放在 `/api/search` 回應的 `relatedKeywords`。

## 輸入

- 最終排名的前 8 筆結果（`MAX_PAGES`，任務檔要求 5–10）。
- 每筆用搜尋時已取得的整頁文字（`SearchResult.pageContent().text()`）；沒有整頁文字時改用摘要；兩者都沒有就略過。
- 同一個網址（大小寫、預設連接埠、`#` 片段不同）只算一頁，用 A 的 `ResultMerger.canonicalUrl`。
- 不呼叫 Tavily Extract／Map，也不重新抓網頁；每頁最多讀 20,000 字。

## 演算法

1. **正規化**：NFKC、轉小寫。
2. **斷詞**（不需外部服務）：
   - 英文與數字：連續字母為一個詞，至少 3 個字母；純數字不算。
   - 韓文、日文片假名：有空白或字種分界，連續一段當一個詞（至少 2 字）。
   - 中文（漢字）：沒有分詞邊界，切成 2 字與 3 字的 n-gram。
   - 日文平假名：多半是助詞與詞尾，略過。
3. **計數（HashMap）**：每個詞記錄出現在幾個網頁（文件頻率，即 `pageCount`）與總次數。
4. **合併 n-gram 片段**：
   - 相鄰的 3-gram 若頁數與總次數都相同，表示它們總是一起出現，是同一個較長的詞組。6 字以內合併成一個詞（例如「虛構角色」）；超過 6 字視為各頁共用的模板句子（例如免責聲明），整段捨棄。
   - 2-gram 若只出現在某個 3-gram 裡（頁數與總次數相同），改用該 3-gram。
   - 含虛詞字的 3-gram 或短詞組（例如「懷特的」）不會取代裡面的 2-gram，所以「懷特」不會因為總是寫成「懷特的」而消失。
5. **合併英文人名**（2026-12-11 新增）：兩個相鄰的英文字（中間只有空白或連字號），如果在每個出現的網頁裡都緊鄰出現，而且至少出現在 2 個網頁，就視為同一個名字。例如「Lee Jung-jae」合併成「lee jung jae」，取代 lee、jung、jae 三個詞。
   - 最多 4 個字；更長的連續字串可能是模板句子，維持分開的單字。
   - 停用詞、劇名的字、純數字會切斷名字。
   - 兩字母的字只能夾在中間，例如「jung ho yeon」；開頭或結尾是兩字母的字就不合併，避免「theme of it」。
   - 某個字也會單獨出現時（例如有的網頁只寫「Jesse」），就不合併，保留單字。
6. **排除**：
   - 停用詞：`src/main/resources/data/stopwords/related-keywords.txt`（本組自編，來源寫在檔頭）。2026-12-11 依 #81 實測補上介面字（watch、english、cast、series、episodes 等）、網站與看板名稱（ptt、bbs、easeries、imdb、netflix 等）、中文常見詞（最後、發現、開始等）與 PTT 文章標頭（作者、標題、時間）。
   - 中文虛詞：含 `src/main/resources/data/stopwords/function-chars.txt` 中任一字（的、了、是、在、和、人……）的中文詞一律不列入（2026-12-11 新增）。
   - 查詢詞本身，以及查詢對應影集的所有語言劇名：影集由別名表找出，也包含結果帶有的 `seriesId`（A 在 #79 加入）。英文比對整個詞；中文 n-gram 只要是劇名的一部分就排除（例如搜「絕命毒師」不會出現「毒師」）。
   - 只出現在 1 個網頁的詞（`MIN_PAGE_COUNT = 2`），以及可讀網頁不到 2 個的情況，都回傳空清單。
7. **取前幾名（PriorityQueue）**：保留最多 8 個（`MAX_TERMS`）。排序依序比較：頁數多、總次數多、詞較長、較早出現；所以同樣輸入一定得到同樣輸出。

## 真實實測與修正（2026-12-07 實測，2026-12-11 修正）

A 在 #81 用真實 Tavily 實測（`notes/stage-reports/2026-12-07-stage2-4-live.md` 一）：

| 查詢 | 實測結果 | 問題 | 修正 |
| --- | --- | --- | --- |
| Breaking Bad | crime、watch、jesse、cranston、english、drama、bryan、skyler | watch、english 是介面字 | 加入停用詞；bryan cranston 若在各頁都相鄰會合併成一個名字 |
| 絕命毒師 | 他的、最後、人的、發現、小孩、特的、開始、真的 | 全是中文碎片 | 含虛詞字的詞不列入；最後、發現、開始加入停用詞 |
| Squid Game | dong、korean、lee、hun、watch、jung、jae、drama | 人名被拆開 | 相鄰的人名片段合併 |
| Dark | german、mystery、cast、thriller、series、episodes、watch、baran | cast、series、episodes、watch 是介面字 | 加入停用詞 |
| Bryan Cranston | ptt、ariachiang、honor、人的、easeries、bbs、的問題、劇的 | 網站名、看板名、中文碎片 | ptt、bbs、easeries 加入停用詞；含「的」「人」的詞不列入 |

修正只用假資料測試，**還沒有用真實 Tavily 重新實測**（需要 A 的金鑰）。ariachiang 這類 PTT 帳號無法用停用詞列舉，仍可能出現。

## 假資料實測（2026-12-06，`main` 為 #79，修正前）

設定 `search.web.provider=tavily-fixture`、`search.web.tavily.include-raw-content=true`，用 #73 改過的假網頁文字：

| 查詢 | relatedKeywords（詞與頁數） |
| --- | --- |
| Breaking Bad | theme(5), character(4), performer(4), setting(4), 示範(4), 虛構(3), 欄位(3), 角色(3) |
| 絕命毒師 | 標籤(3), character(2), theme(2), 欄位與(2), 虛構(2), 角色(2) |
| Squid Game | character(2), 欄位與(2), 角色(2), 標籤(2) |

加入合併步驟前，「絕命毒師」的 8 個名額全被共用句子「這是自寫測試文字，不是真實劇情或評論」的片段（這是自、是自寫、自寫測……）佔滿；合併後這句被整段捨棄。

## 限制

- n-gram 仍會產生無意義片段。含虛詞字的碎片（他的、欄位與）已排除，但不含虛詞的跨詞片段（例如「始發現」）仍可能出現。要根除需要中文分詞字典，目前不引入。
- 虛詞字規則會連帶排除少數有意義的詞，例如「家人」「男人」「犯人」含「人」、「沒有」含「有」。
- 人名合併只看「每頁都相鄰」：如果某個名字的一部分也會單獨出現（例如有的網頁只寫姓氏），就不會合併；反過來，兩個一般單字若剛好每頁都相鄰（例如 crime drama），也會被當成一個詞。
- PTT 帳號、看板名稱無法完全列舉，停用詞只收實測看到的。
- 「模板句子超過 6 字就捨棄」是經驗規則：多頁共用的長句通常是網站版面或聲明，但也可能誤刪真的共同長詞組。
- 只看排名前 8 頁，頁數少時詞的可信度低；頁數只代表「幾個網頁提到」，不代表這個詞和影集真的有關。
- 沒有相關詞不代表找到替代影集，也不代表搜尋失敗。
- 停用詞清單是自編的小清單，換成真實網頁後可能需要補充。真實 Tavily 網頁尚未實測（需要 A 的金鑰）。

## 測試

- `query/RelatedKeywordDeriverTest`：空輸入、單頁、頁數計算與穩定排序、停用詞、劇名與 `seriesId` 排除、2/3-gram 與詞組合併、模板句子捨棄、韓文／片假名／平假名、重複網址與摘要代替、前 8 頁與前 8 詞上限。
- 2026-12-11 新增（假網頁文字仿照 #81 實測的問題）：中文虛詞碎片排除且「懷特」保留、介面字與網站名排除且 jesse、skyler 保留、Lee Jung-jae／Hwang Dong-hyuk 合併成一個名字、兩字母字只能在名字中間、超過 4 個字不合併。
- `query/RelatedKeywordFixtureIntegrationTest`：Spring 啟動後由本實作取代 NoOp，`/api/search` 的 `relatedKeywords` 在假資料下包含 character、theme、performer、setting，不含查詢詞與「假資料」標記，也不呼叫 AI 或 TMDB。
- A 的 `IntegrationHooksSpringTest`、`FixtureSiteRankingIntegrationTest` 會自備替身 bean；本實作的 bean 標 `@Fallback`，所以替身優先，兩個測試不用改。
