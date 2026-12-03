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

## 常見問題

| 狀況 | 解決方式 |
|---|---|
| `java` 或 `git` 找不到指令 | 安裝後要開「新的」PowerShell 視窗；還是不行就重新開機 |
| 啟動時出現 `Port 8080 was already in use` | 已經有網站開著。先關掉舊的視窗，或在第二行最後加上 ` --server.port=8081`，再打開 http://localhost:8081 |
| 打包出現 `Failed to delete ... .jar` | 舊的網站還開著，先按 `Ctrl + C` 關掉再打包 |
| `git clone` 說沒有權限 | 確認使用上方公開 HTTPS 網址、網路可連 GitHub，並檢查本機 Git 的代理／憑證設定；公開 clone 不需要協作者資格 |
| 其他錯誤 | 截圖錯誤訊息的「第一行」貼到群組；不要貼任何金鑰 |

想開始寫程式的組員，請改看 [`CONTRIBUTING.md`](../CONTRIBUTING.md) 第 0 節的開工流程。
