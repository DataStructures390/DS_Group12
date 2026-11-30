# 追劇雷達 DramaRadar — 開發說明

資料結構期末專題 Group 12：全球真人劇情影集／迷你劇搜尋引擎。目前進度在 `docs/STATUS.md`，規格在 `docs/PROJECT_SPEC.md`；規格沒寫到的事先問，不要自己決定。

**四人分工開發中。**開始任何工作前，必須完整閱讀 `CONTRIBUTING.md`（團隊開發規則）、`docs/STATUS.md`、`docs/PROJECT_SPEC.md` 與自己代號的任務檔 `docs/tasks/<代號>-*.md`，並依 `CONTRIBUTING.md` 第 0 節的開工流程進行。只修改自己代號擁有的檔案，永遠不要推到 main。

## 技術
- Java 17 以上、Spring Boot 3.5、Maven Wrapper（Windows 用 `.\mvnw.cmd`）、JUnit
- SQLite（影集、別名、文件）＋自建倒排索引（HashMap／HashSet）＋PriorityQueue Top-K 排名
- TMDB 辨識影集與演員作品；網頁搜尋以 Tavily 為主、Brave 備用；Gemini 只提供補救用的候選劇名
- 金鑰只在 A 的電腦；組員開發一律用假資料（`*-fixture`）
- 前端是 `src/main/resources/static/` 的原生 HTML／CSS／JS

## 常用指令
- 測試：`.\mvnw.cmd clean verify`
- 啟動（三部人工核對影集）：`java -jar target/tvseries-search-0.1.0-SNAPSHOT.jar --search.collection=curated --search.local-demo.enabled=false --metadata.tmdb.enabled=false`
- 啟動（Brave 假資料）：`java -jar target/tvseries-search-0.1.0-SNAPSHOT.jar --search.web.provider=brave-fixture`
- 開啟 http://localhost:8080

## 不要做
- 不要把金鑰、`.env`、`*.sqlite` 提交到 git；需要的環境變數名稱請 A 寫進 `.env.example`。
- 不要虛構影評、論壇文章、別名、平台資訊或測試結果。
- 不要爬 PTT、Dcard 或任何網站；不要繞過 403、登入或 CAPTCHA。
- 不要在未經全組同意前使用任何付費 API；不要執行 TMDB 匯入時使用別人的金鑰。
- 不要讓 AI 直接決定排名或產生搜尋結果網址。
