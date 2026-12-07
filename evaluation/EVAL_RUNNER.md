# EvalRunner：45 題收集與人工標註計分

C 經 A／D 同意接手；題庫、人工標註與 `results.md` 仍由 D 整理。Java 17 以上，無新增相依套件。
程式不從預期作品 ID、標題相似度或引擎狀態自動判斷相關，也不執行網頁抓取／額外 TMDB 查核。

## 1. 啟動離線 fixture

依 [QUICKSTART](../docs/QUICKSTART.md) 的演員／AI fixture 模式，先在 repo 根目錄打包，另開視窗保留服務：

```sh
./mvnw -q package -DskipTests
java -jar target/tvseries-search-0.1.0-SNAPSHOT.jar --search.collection=demo --search.local-demo.enabled=false --search.web.provider=tavily-fixture --search.web.tavily.include-raw-content=true --search.page.provider=fixture --metadata.tmdb.enabled=false --metadata.person.provider=fixture --ai.provider=fixture
```

Windows 第一行用 `.\mvnw.cmd -q package -DskipTests`，第二行不變。這組設定明確停用真實來源，
即使環境已有金鑰也不會使用。45 題不一定有對應 fixture，空結果是流程測試資料，不能當真實品質。
Brave fixture 亦可依 QUICKSTART 另開程序測試；不要將兩家或不同設定合併成同一輪。

## 2. 收集

在 repo 根目錄另開終端機：

```sh
java evaluation/EvalRunner.java run --mode fixture --provider tavily-fixture --out evaluation/generated/fixture-run --revision YOUR_COMMIT_SHA --model fixture --cache-note fresh-process-sequential
```

- `--base` 預設 `http://localhost:8080`，只接受 origin；若服務使用其他埠請指定，例如 `http://localhost:18085`。
- `--queries` 預設 `evaluation/queries.md`，檢查八類預期 ID（E/Z/J/R/P 各6、O/T/A 各5），恰45題且不可重複。
- `--timeout` 預設單題90秒（可設1–300），涵蓋等待完整 API 回應。不跟隨 redirect、不重試、不自動續跑。
- `--mode`、`--provider` 是執行者宣告的環境標籤，**不會替你切換後端**，必須與啟動參數一致。
  真實服務由 A 在自己電腦明確使用 `--mode live`，Tavily／Brave 分開目錄執行。
- `--revision` 請填實際 commit SHA；未填會記「未提供」，不假造版本。`--model`／`--cache-note` 同理。
- 每輪使用新目錄，存在則拒絕覆寫，避免混合輪次。預設自動產生 UUID 目錄。

每題只呼叫一次 `/api/search?q=...&limit=5`，使用 UTF-8 URL 編碼。記錄正式前五筆的 URL、來源、標題、分數、
API 明示的 Series ID，另外保留完整 AI 候選區、演員人物／作品區、trace、diagnostics、狀態、HTTP碼與牆鐘延遲。
`metadata.json` 記 runId、開始時間、題庫 SHA-256、45 題原文與參考欄；`observations.jsonl` 每題完成即 flush，
含擷取欄位與 API JSON 回應（不直接存供應商原始回應）。前五筆不另外重排、去重或混入 AI／演員作品。

**逐筆 Series ID 的現有限制**：目前 SearchResult 沒有這個欄位，程式會寫 null 並註明 API 未提供；
未來可讀 result.seriesId／tmdbTvId／tvId 的正整數值。不把題庫預期 ID 或 actor.series 的 ID 貼到網頁上。
已開 [shared-change #77](https://github.com/DataStructures390/DS_Group12/issues/77)，本次不改 A 的 model/API。

HTTP失敗、壞JSON、服務失敗都保留記錄，接著處理其餘題；不儲存非200的上游文字或例外內容。
程序中斷則停止並保留之前各列。未完成45題或輪次檔案不符時拒絕計分，請保留該目錄另開新輪次。
所有原始輸出只放 `evaluation/generated/`，現有 .gitignore 已排除；不要提交該資料夾。

## 3. 人工標註交接

D 可自行依下列 schema 整理 JSON，或先產生全部留白的結構範本：

```sh
java evaluation/EvalRunner.java template --run evaluation/generated/fixture-run
```

產生 `judgments-template.json`（不覆寫），所有判斷欄均為 null；這是待填欄位，不是評分結果。
複製為 `judgments.json` 再由 D 填寫，程式不會自動修改這份檔案。格式如下（僅結構示意，不是真實標註）：

```json
{
  "runId": "與 metadata.json 相同的 UUID",
  "cases": [{
    "id": "E01",
    "query": "Breaking Bad",
    "includeMetrics": null,
    "formal": [{"rank": 1, "url": "https://page.example/1", "relevant": null}],
    "ai": [{"candidate": "[假資料] 候選", "correct": null}],
    "actorHit": null,
    "notes": "人工判斷理由、可接受的其他作品、參演證據等"
  }]
}
```

`formal`／`ai` 須保留該輪實際項目與順序；不存在的項目用空陣列，不增加示意資料。
runId、題號、query、URL／rank、候選名必須吻合，避免拿別輪標註算分。未知／重複題號、標註筆數不符會拒絕計算。
判斷只接受 JSON true、false、null；字串 "false"、數字0不接受。null 代表待判斷，**不當作 false**。

- `includeMetrics`：D 事先決定哪些是可計分的正向檢索題。O01–O05 與 A05 依題庫規則強制排除正向分母，
  它們仍須跑、保留結果供負向人工檢查。T01／T02／T04／T05 等歧義或負向題，建議明確排除並記理由，
  不因當次結果好壞才改分母。其他題亦須由 D 明確填入 true／false，未選擇不產生完整分數。
- `formal[].relevant`：該筆正式網頁是否相關；須人工確認頁面、作品身分及範圍，不能以引擎通過或ID相同自動補。
- `ai[].correct`：AI 候選是否合理／正確，與正式網頁分數分開。沒有候選用空陣列，未判斷保持 null。
- `actorHit`：D 對演員作品區的獨立判斷；非演員題保持 null。它不會被當成正式網頁命中。
- 有效 API 回應的空正式結果沒有待標註網頁；若 D 將該題納入正向分母，P@5／Hit@5 自然為0。

## 4. 計算（不會產生或改寫 results.md）

```sh
java evaluation/EvalRunner.java score --run evaluation/generated/fixture-run --judgments evaluation/generated/fixture-run/judgments.json
```

輸出該輪 `metrics.json`（可重算覆寫的衍生檔）；原始輸出與人工標註不覆寫。D 再將可追溯的摘要整理至 `results.md`。
欄位是0–1比例，呈現百分比時由 D 乘100，空分母輸出 null，不能當0%。

| 指標 | 定義與分母 |
| --- | --- |
| Precision@5 | 每題正式前5筆的人工相關數／固定5；不足5筆仍除5；再對納入且標註完成的正向題做macro平均 |
| hitRate | 同一正向題集合中，正式前5筆至少一筆人工相關的題數／題數（Hit@5） |
| zeroResultRate | 正式結果為空的有效API回應數／有效回應數，含未計正向分數的題；不受人工相關性標註影響 |
| zeroWebIncludingAiRate | 正式網頁與所有AI候選網頁都空的有效回應數／有效回應數；演員作品區不算網頁結果 |
| aiCandidateAccuracy | 對實際擷取候選的人工正確數／已判斷候選數；有候選未判斷時完整值為null，另列provisional值 |
| manualActorHitRate | 人工填 actorHit=true 的題數／有填 actorHit 的題數；是演員區觀察值，不是網頁Hit@5 |

HTTP／傳輸／格式失敗，以及 API 回傳非有效完成狀態（如 PROVIDER_ERROR、TIMEOUT、LIMIT_REACHED、CATALOG_EXPIRED）
列在 failures，**不偽裝成有效的空結果**。部分正式結果仍保留供檢查；零結果率、平均延遲的分母僅用 validResponses，
須連同失敗數呈現，不應只引用排除失敗後的比率。AMBIGUOUS 是有效的待澄清回應，會依正式結果是否為空記錄。
AI／演員的獨立人工觀察統計保留已擷取項目，即使原查詢另有部分服務失敗；不要把它們視為完整成功率。

有失敗、未選分母或未完成相關性判斷時，complete=false，完整 precisionAt5／hitRate 為null；
只提供明確命名的 provisional 值及 scoredQueries／pendingSelection／pendingRelevance，避免以已評子集假稱全題庫分數。
空分母也為null。AI待判斷數另列 aiPending，不阻止已完成的正式網頁分數；每題狀態在 perQuery。
metrics.json 同時保留 runId；對照 metadata.json、observations.jsonl 與 D 的標註即可重算。

## 5. 不連網路的測試

```sh
./mvnw -Dtest=EvalRunnerTest test
# 或不透過 Maven（Windows 將 classpath 分隔符依環境調整；此處只有單一路徑）
javac --release 17 -d target/eval-tests evaluation/EvalRunner.java evaluation/EvalRunnerChecks.java
java -cp target/eval-tests EvalRunnerChecks
```

JUnit 動態測試會編譯同一份單檔CLI，執行注入假 Transport 的情境，沒有HTTP socket或外網請求。
測試裡的 true／false 是明確標 [假資料] 的合成標準答案，只驗證算式與控制流程，並非替45題真人評分。

## 本次離線交付紀錄（2026-12-06）

基底 main f246907：開工前 clean verify 710筆通過；最終739筆通過，新增29個動態離線情境，0失敗／錯誤／略過。
另啟動上方全fixture服務，在 localhost:18085 執行實際單檔CLI，45題／45個有效回應／0擷取失敗。
所有人工欄位仍為null，scoredQueries=0、complete=false、precisionAt5／hitRate=null；沒有宣稱fixture品質。
原始輸出與空白範本／衍生數字只保留在被忽略的 evaluation/generated/fixture-smoke-20261206，沒有提交。
本紀錄是工具流程驗收，正式服務由 A 跑、人工判斷與 results.md 由 D 整理。
