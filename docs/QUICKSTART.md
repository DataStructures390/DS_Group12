# 在自己電腦打開追劇雷達（給組員）

不需要會寫程式，也不需要任何金鑰或付費。照順序做，第一次大約 15–20 分鐘。
這個版本用「Brave 假資料」：畫面和真的一樣，但網頁結果都是標示 [假資料] 的測試內容，不會花任何人的額度。

## 1. 安裝兩個工具（只要做一次）

**Java（版本 17 以上）**

1. 到 https://adoptium.net 下載 **Temurin 21 (LTS)**，選你的作業系統，一路按「下一步」安裝。
   安裝畫面若有「Set JAVA_HOME variable」選項，請勾選。
2. 打開 PowerShell（Windows 開始選單搜尋「PowerShell」）或 macOS 的「終端機」，輸入：

```
java -version
```

看到 `openjdk version "21...` 之類的文字就成功了。顯示「找不到指令」的話，關掉視窗重開再試一次。

**Git**

1. 到 https://git-scm.com/downloads 下載並安裝，選項都用預設值即可。
2. 在新的 PowerShell 視窗輸入 `git --version`，看到版本號就成功了。

## 2. 下載專案（只要做一次）

這是公開的 repository，下載與在自己電腦開啟網站都不需要 GitHub 帳號、登入或被加入專案。

Windows PowerShell 依序輸入：

```
cd $HOME\Documents
git clone https://github.com/DataStructures390/DS_Group12.git
cd DS_Group12
```

macOS／Linux 的第一行改成 `cd ~/Documents`，其餘相同。

只有要推送程式到原 repository 時，才需要 **DataStructures390 的擁有者**將你的 GitHub 帳號加入協作者並授予寫入權限；也可以先 fork 到自己的帳號，推送到自己的 fork，再向原 repository 開 PR。開始開發前請先閱讀 CONTRIBUTING.md 第 0 節。

## 3. 打包並啟動網站

在 `DS_Group12` 資料夾裡輸入（Windows）：

```
.\mvnw.cmd -q clean package -DskipTests
java -jar target\tvseries-search-0.1.0-SNAPSHOT.jar --search.web.provider=brave-fixture --search.collection=demo --search.local-demo.enabled=true --metadata.tmdb.enabled=false --ai.provider=none
```

macOS／Linux 改用：

```
./mvnw -q clean package -DskipTests
java -jar target/tvseries-search-0.1.0-SNAPSHOT.jar --search.web.provider=brave-fixture --search.collection=demo --search.local-demo.enabled=true --metadata.tmdb.enabled=false --ai.provider=none
```

第一行第一次會下載需要的東西，要等幾分鐘；沒有出現 ERROR 就是成功。
第二行跑完會停在一串文字，最後出現 `Started TvSearchApplication` 就代表網站開好了，**這個視窗不要關**。

## 4. 打開網站

用瀏覽器打開 http://localhost:8080 ，可以試：

| 輸入 | 會看到什麼 |
|---|---|
| 港灣燈火 | 本地自寫的虛構示範文件（測試分類頁籤用） |
| Breaking Bad、絕命毒師、Squid Game、魷魚遊戲 | Brave 假資料網頁結果，標示 [假資料]、網址不能點 |
| 其他不在示範查詢內的劇名（例如 Some Other Show） | 0 筆，並說明假資料只收錄示範查詢（這是正常的） |
| 含常見英文單字的劇名（例如 Game of Thrones） | 可能出現本地虛構示範文件：本地示範用「任一個詞相符就列出」的搜尋，劇名裡只要有一個英文單字和示範文件相同就會列出；不是錯誤 |

上述指令明確選用示範集合與假網頁來源，並關閉 TMDB 與 AI；即使電腦已有相關環境變數，也不會使用金鑰發出這些服務的請求。第一次打包仍需要網路下載 Maven 與相依套件，瀏覽器只連到自己電腦的服務。

這些是假資料示範，不代表真實網站搜尋已驗收；依本快速入門操作不需要申請金鑰。

## 5. 關掉與更新

- 關掉網站：在第 3 步的視窗按 `Ctrl + C`。
- 之後專案有更新時，先關掉網站，再在 `DS_Group12` 資料夾輸入 `git pull`，然後重做第 3 步。

## 離線測演員與 AI 區塊（給 D 測手機版）

先關閉舊程式，再在 repo 根目錄執行下列指令。這組設定使用 Tavily／PageSource／演員／AI 的自寫假資料；不需要金鑰，即使本機有金鑰也不會呼叫真實服務。兩個 fixture 模式預設都未啟用。

```powershell
.\mvnw.cmd -q clean package -DskipTests
java -jar target/tvseries-search-0.1.0-SNAPSHOT.jar --search.collection=demo --search.local-demo.enabled=false --search.web.provider=tavily-fixture --search.web.tavily.include-raw-content=true --search.page.provider=fixture --metadata.tmdb.enabled=false --metadata.person.provider=fixture --ai.provider=fixture
```

macOS／Linux 將第一行換成 `./mvnw -q clean package -DskipTests`，第二行相同。開 `http://localhost:8080`，在「全部」分類輸入下列查詢；手機測試可使用瀏覽器 375px 模式。

| 查詢（請包含 `[假資料]` 前綴） | 預期區塊 |
| --- | --- |
| `[假資料] 林雨晴` | 演員 800001 的 4 部符合範圍影集：主角／客串／集數；動畫與實境作品被排除 |
| `[假資料] Lin Yu-ching` | 同一位假演員的英文別名，仍選到 800001 |
| `[假資料] 王小明` | 同名演員 800002、800003 兩個候選；點現有演員選擇按鈕後看各自作品 |
| `[假資料] Movie Only Actor` | 演員 800004，顯示沒有符合範圍的影集；不是連線錯誤 |
| `獄方` 或 `芒果`（這兩個不加前綴） | 正式結果為空，出現「可能是：[假資料] 港口日記（AI 推測）」與 3 個已通過假身分驗證的示範連結 |
| `Some Other Show` | 沒有對應 fixture，誠實顯示無結果；不轉用真實 AI |

所有人名／參演關係／候選與文章都是自寫測試資料；TV ID 900101–900107 不是實際 TMDB 身分，連結使用保留 `.example` 網域，不是可閱讀的真實評論。假 AI 只對獄方／芒果回傳固定候選，不代表系統真的理解了該詞。候選仍經既有搜尋與驗證，不混入正式結果。演員區會列出作品清單，但不保證每部都有假網頁搜尋結果。

`metadata.person.provider` 可選 `auto`（預設，保留原先隨 TMDB 開關的行為）、`none`、`fixture`；環境變數為 `PERSON_CREDITS_PROVIDER`。`ai.provider` 預設 `none`，可選 `fixture` 或既有 `gemini`；fixture 不需 API key，也不送出 HTTP 請求。離線命令必須同時保留 `metadata.tmdb.enabled=false` 與 `search.web.provider=tavily-fixture`，只切演員模式不會關閉其他 live 來源。

可在 Network 的 `/api/search` 查看 `actor`、`aiCandidates`、`aiNotice`、`trace`。fixture AI 的 trace／notice 明確標 `[假資料]`，`diagnostics.aiRequests=0`／`tmdbRequests=0` 是真實服務請求數，不是假 AI 呼叫次數；分類切換或重搜可能重用快照。結束後 Ctrl+C；要回到一般模式，移除兩個 fixture 開關（AI 預設 none、演員預設 auto），重新依一般啟動指令開啟。

## 常見問題

| 狀況 | 解決方式 |
|---|---|
| `java` 或 `git` 找不到指令 | 安裝後要開「新的」PowerShell 視窗；還是不行就重新開機 |
| 啟動時出現 `Port 8080 was already in use` | 已經有網站開著。先關掉舊的視窗，或在第二行最後加上 ` --server.port=8081`，再打開 http://localhost:8081 |
| 打包出現 `Failed to delete ... .jar` | 舊的網站還開著，先按 `Ctrl + C` 關掉再打包 |
| `git clone` 說沒有權限 | 確認使用上方公開 HTTPS 網址、網路可連 GitHub，並檢查本機 Git 的代理／憑證設定；公開 clone 不需要協作者資格 |
| 其他錯誤 | 截圖錯誤訊息的「第一行」貼到群組；不要貼任何金鑰 |

想開始寫程式的組員，請改看 [`CONTRIBUTING.md`](../CONTRIBUTING.md) 第 0 節的開工流程。
