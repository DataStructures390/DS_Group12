# 追劇雷達 DramaRadar — 團隊開發規則

這份規則給**四位組員**與**每個人使用的 AI 開發工具**（Claude Code、Codex、Copilot、Gemini、Cursor 等）共同遵守。
AI 在寫任何程式之前，必須完整讀過本文件、`docs/STATUS.md`（目前進度）、`docs/PROJECT_SPEC.md`（規格），以及自己負責的任務檔 `docs/tasks/<代號>-*.md`。

---

## 0. 給 AI 的開工流程（每次開始工作都要做）

1. 讀 `CONTRIBUTING.md`（本文件）、`docs/STATUS.md`、`docs/PROJECT_SPEC.md`、自己的任務檔 `docs/tasks/<代號>-*.md`。
2. 問使用者「你是哪一位組員（A／B／C／D）？」，確認後只做該任務檔列出的工作。
3. 執行 `git checkout main && git pull`，再從最新的 `main` 開新分支（命名見第 3 節）。
4. 先執行 `.\mvnw.cmd clean verify`（macOS／Linux：`./mvnw clean verify`），確認開工前測試全部通過；沒通過就停下來告訴使用者，不要開始改。
5. 先列出這次要做的事、會新增或修改哪些檔案，**等使用者確認後才動手**。
6. 規格沒寫到、規格互相矛盾、或需要改到別人負責的檔案時：**停下來告訴使用者**，請他到 GitHub 開 Issue 問整合者 A，不要自己猜。
7. 完成後依第 7 節自我檢查，推上分支並開 Pull Request（PR），不要合併。

---

## 1. 分工

| 代號 | 負責範圍 | 組員 | GitHub 帳號 |
| --- | --- | --- | --- |
| A | **整合與合併**、外部服務開通與基礎搭建（Tavily 主要搜尋、Brave 備用、Gemini、TMDB 演員資料；唯一持有金鑰）、網頁結果混入各模式、PTT／Dcard 覆蓋實測、課程規準確認 | Allison（劉芊禕） | jl09dev |
| B | 認出使用者在找什麼：從 TMDB 自動匯入熱門 500 部的各語言劇名、涵蓋率與準確度檢查、人工補缺漏、跨語言辨識、搜尋演員名字列出參演影集 | 待填 | 待填 |
| C | 搜尋補救流程：範圍過濾、多階段補救、AI 建議的品質與驗證、（課程要求時）網站樹與 BFS | 待填 | 待填 |
| D | 評估、介面與期末文件：測試題庫與 Precision@5、網頁介面改善、報告、類別圖、簡報與 demo 腳本 | 待填 | 待填 |

各自的詳細工作在 `docs/tasks/`：
`A-integration-web.md`、`B-aliases-query.md`、`C-fallback-ai.md`、`D-evaluation-ui-report.md`。

四份工作量大致相同：A 多了整合與審查，所以功能開發項目較少；C 的網站樹只在老師規準要求時才做。

---

## 2. 開發順序

| 階段 | 誰 | 內容 | 開始條件 |
| --- | --- | --- | --- |
| 第 0 階段：整合 | A | 把現有功能分支鏈（含 11/29 的 nightly 分支）合併進 `main`，加入本規則 | 立即開始 |
| 第 0.5 階段：付費服務與基礎搭建 | A | 開通 Brave 與 AI，在自己電腦跑通最小流程（見 A 任務檔） | 第 0 階段合併後；與第 1 階段同時進行 |
| 第 0 階段：準備 | B、C、D | 安裝 JDK 17 以上與 Git、跑通測試與 demo、讀規格；B 可先查別名、D 可先寫題庫、C 可先設計流程（都不寫程式） | 立即開始 |
| 第 1 階段：功能 | A、B、C、D 同時進行 | 各自完成任務檔第 1 階段 | 第 0 階段的整合 PR 合併進 `main` 後 |
| 第 2 階段：整合與展示 | A 主導，全員測試 | A 把 C 的補救流程接進搜尋服務；D 跑正式評估；全員寫報告、彩排 demo | B、C、D 第 1 階段都合併後 |

**第 0 階段的整合 PR 合併前，B、C、D 不要開始寫程式。** 正式 demo 與報告截止日待 A 向老師確認後更新到 `docs/STATUS.md`。

---

## 3. Git 規則

- **永遠不要直接推到 `main`**，也不要合併自己的 PR。只有 A 能合併。
- 分支命名：`<代號>/<簡短英文描述>`，例如 `B/alias-import`、`C/fallback-state-machine`、`D/eval-runner`。
- 一個分支只做一件事；一個 PR 最好在 400 行變更以內（不含測試資料 JSON），太大就拆。
- Commit 訊息格式：`<代號>: <做了什麼>`，例如 `B: 新增別名 CSV 匯入指令`。
- 開 PR 前先同步最新 `main`：`git pull origin main`，有衝突就在自己的分支解決。
- 不要 force push 到別人的分支；不要刪除或改寫已經合併的 commit。
- 每個 PR 都會自動跑 GitHub Actions 的 Java CI；CI 失敗的 PR 不會被合併。

---

## 4. 檔案擁有權

只能修改**自己代號擁有的檔案**。下表的程式路徑都在 `src/main/java/com/group12/tvsearch/` 底下；測試放在 `src/test/java/com/group12/tvsearch/` 的同名資料夾，測試檔的擁有者與被測程式相同。

| 路徑 | 擁有者 |
| --- | --- |
| `CONTRIBUTING.md`、`CLAUDE.md`、`AGENTS.md`、`GEMINI.md`、`README.md`、`TODO.md`、`CODEX_WORK_PLAN.md`、`notes/`、`.github/` | A |
| `docs/`（下面列給 B、C、D 的資料夾除外） | A |
| `pom.xml`、`mvnw`、`mvnw.cmd`、`.mvn/`、`.gitignore`、`.env.example`、`src/main/resources/application.properties` | A |
| `TvSearchApplication.java`、`controller/`、`model/`、`ranking/`、`indexing/` | A |
| `service/SearchService.java`、`service/DefaultSearchService.java`、`service/SearchResponse.java` | A |
| 新資料夾 `ai/`（真實 AI 連線）、`sources/` 中的 `Tavily*`、`PersonCreditsSource`、`TmdbPersonCreditsSource`、`FixturePersonCreditsSource` | A |
| `sources/` 中的 `WebSearchClient`、`WebSearchConfiguration`、`NoOpWebSearchClient`、`Brave*`、`FixtureBraveTransport`、`Tmdb*`、`HttpTmdbClient`、`NoOpTmdbClient`、`Curated*`、`Local*`、`SqliteMetadataRepository`、`Metadata*Command` | A |
| `src/main/resources/db/`、`src/main/resources/data/curated-*.json`、`src/main/resources/data/brave-fixture.json` | A |
| `query/`（`QueryProcessor`、`KeywordExpander`） | B |
| `sources/Popular*.java`、`sources/VerifiedSeriesResolver.java` | B |
| 新資料夾 `alias/`、`person/`、`src/main/resources/data/aliases/`、`docs/aliases/` | B |
| `service/AiFallbackService.java`、新資料夾 `fallback/`、`sitetree/` | C |
| `docs/fallback/` | C |
| `src/main/resources/static/`（網頁介面） | D |
| `evaluation/`、`docs/report/`、`docs/diagrams/`、`docs/presentation/`、`docs/proposal/` | D |

規則：

- 需要改共用檔案（例如 `model/` 多一個欄位、`SearchResponse` 多一個欄位、`DefaultSearchService` 要呼叫你的新功能）：開 Issue 給 A，標籤 `shared-change`，說明原因，**不要自己改**。
- C 的補救流程與 A 的網頁搜尋都會接進 `DefaultSearchService`；這個檔案只由 A 修改。其他人先在自己的資料夾做好可單獨測試的類別與介面，再由 A 接上。
- 不在表上的新檔案：放在自己負責的資料夾內；不確定就問。
- 不要新增 Maven 相依套件；確實需要時開 Issue 給 A。

---

## 5. 資料與外部服務規則

- **不虛構任何資料**：影評、論壇文章、平台資訊、別名、測試結果、評估分數都必須是真的；查不到就留空或標「待確認」。
- **別名**：每一筆都要附來源網址與查核日期；不能用機器翻譯當證據；同名作品要標出所有候選，不能自己選一個。
- **測試一律用假資料**：自動測試不連網路。假資料網址用保留網域 `.example`，標題以「[假資料]」開頭（照 `brave-fixture.json` 的做法）。
- **不爬 PTT、Dcard 或任何網站**；遇到 403、登入或 CAPTCHA 不要繞過。網頁內容只能透過已授權的搜尋 API 取得。
- **TMDB 熱門 500 部資料庫**（`data/tmdb-popular.sqlite`）只存在各自電腦，不提交、不互相傳檔。需要時用自己的 TMDB 金鑰、自己同意 TMDB 條款後在本機匯入；資料期限到 2027-05-16。
- **外部服務**：Tavily、Brave、Gemini 與 TMDB 由 A 申請、只存在 A 的電腦，並在服務後台設定每月上限。B、C、D 不申請、不使用、不索取金鑰，一律用假實作開發。整組總預算 NT$300–1,000 是規劃上限，不是已核准的支出。
- **AI 補救的規則**：辨識不到影集時才呼叫 AI，每次搜尋最多 1 次；AI 只能提供候選影集名稱或關鍵字，系統必須重新搜尋確認，確認到的才以「可能是：○○（AI 推測）」顯示，並與正式結果分開。
- 各服務的金鑰只放在執行程序的環境變數；需要的變數名稱寫進 `.env.example`（只放名稱、不放值，由 A 維護）。

---

## 6. 程式規則

- Java 17 以上、Spring Boot 3.5、Maven Wrapper；不要升級版本。
- 搜尋流程維持現有架構：查詢正規化 → 影集辨識 → 本地倒排索引／網頁搜尋 → 合併與 URL 去重（HashSet）→ 排名（PriorityQueue Top-K）。不要用 AI 直接決定排名或產生網址。
- 排名公式固定為 `0.45 × K + 0.30 × M + 0.15 × S + 0.10 × F`；要改權重先開 Issue。
- 外部服務一律透過介面（例如 `WebSearchClient`、`AiFallbackService`）呼叫，並提供不連網路的假實作給測試用。
- 外部呼叫必須有逾時、次數上限，遇到 429 或錯誤時誠實回傳失敗；不要無限重試。
- 每個新功能都要有 JUnit 測試；修 bug 要先寫一個會失敗的測試再修。
- 錯誤與提示訊息用繁體中文，誠實描述（例如「尚未連接網頁搜尋」），不能把搜尋建議說成已找到的結果。
- 不要留下 `System.out.println` 除錯輸出；不要把金鑰印到 log。

---

## 7. 開 PR 前的檢查（AI 必須逐項確認並在 PR 內打勾）

- [ ] 只修改了自己代號擁有的檔案（第 4 節）
- [ ] 已同步最新 `main`，沒有衝突
- [ ] `.\mvnw.cmd clean verify` 全部通過（寫上實際的測試數量）
- [ ] 新功能有測試；測試不連網路
- [ ] 在本機啟動網頁實測過任務檔的驗收項目（附截圖）
- [ ] 沒有提交金鑰、`.env`、`*.sqlite` 或任何服務的原始回應
- [ ] 沒有虛構資料；所有別名或外部資料都附來源與日期
- [ ] PR 說明已依範本填寫（`.github/pull_request_template.md`），並寫出使用了哪些 AI 工具

---

## 8. 安全

- 金鑰只放在自己電腦的環境變數；不要寫進程式、文件、Issue、PR、截圖、群組或 AI 對話。
- 不要把真實使用者資料、他人的帳號資訊放進 repo。
- 用 AI 工具時，不要把金鑰或 `.sqlite` 檔貼進對話。

---

## 9. 溝通

- **問題與需求**：開 GitHub Issue，標題加代號，例如 `[B] PopularSearchProvider 需要讀別名表`。
  標籤：`question`（規格問題）、`shared-change`（要改共用檔案）、`bug`。
- **規格變更**只由 A 決定並更新 `docs/PROJECT_SPEC.md`；其他人不要改規格。
- 每週一次 15 分鐘進度會：完成了什麼、卡在哪、這週要做什麼。
- 依老師規定揭露 AI 工具使用；每個人的貢獻據實記錄，不虛構。

---

## 10. 整合者（A）流程

1. 每個 PR 先看「Files changed」，確認沒有改到別人的檔案。
2. 確認 GitHub Actions 的 Java CI 通過。
3. 把分支拉到本機，`.\mvnw.cmd clean verify` 後啟動網頁，跑一次該 PR 的驗收項目。
4. 合併時選 **Squash and merge**（第 0 階段的整合 PR 例外，見 `docs/tasks/A-integration-web.md`），合併後通知其他人 `git pull`。
5. 合併順序：先合併改到 `model/` 或介面的 PR，再合併使用它們的 PR。
6. 合併後更新 `docs/STATUS.md` 的進度表。
