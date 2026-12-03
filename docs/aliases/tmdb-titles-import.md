# TMDB 譯名匯入（熱門 500 部）

替已匯入的熱門資料庫補上各語言劇名。只有自己有 TMDB 金鑰、並自己確認 TMDB 使用條款的人在本機執行；資料庫不提交、不互傳。

## 執行

1. 先備份 `tmdb-popular.sqlite`。
2. 重新打包：`.\mvnw.cmd clean package`。
3. 在有金鑰的 PowerShell 視窗執行（金鑰放環境變數，不要寫在指令裡）：

```powershell
java "-Dloader.main=com.group12.tvsearch.sources.PopularCatalogImportCommand" -cp target/tvseries-search-0.1.0-SNAPSHOT.jar org.springframework.boot.loader.launch.PropertiesLauncher "<資料庫路徑>" --approved-use --translations
```

`--approved-use` 表示執行者已確認用途，不是程式代替 TMDB 授權。最後一行是結果：

| 結果 | 意思 |
| --- | --- |
| `COMPLETE` | 全部完成 |
| `COMPLETE_WITH_FAILURES` | 有影集讀取失敗；再執行一次只會重試失敗的 |
| `TOO_MANY_FAILURES` | 連續 5 部失敗，停止；確認網路後再執行 |
| `REQUEST_BUDGET` | 用完單次 2500 個請求；再執行會續跑 |
| `CATALOG_EMPTY` | 還沒匯入熱門 500 部 |
| `AUTHENTICATION`、`RATE_LIMITED`、`INTERRUPTED` | 立刻停止；已完成的保留，處理原因後再執行 |

匯入後重新啟動網站才會讀到新譯名。

## 規則

- 每部 2 個請求（翻譯、其他名稱），每個請求前等 350ms，不自動重試；500 部約 1,000 個請求。
- 一部影集的譯名與完成紀錄在同一個交易寫入；第二個請求失敗時，這部什麼都不存。
- 譯名存在 `tmdb_title`，記錄來源（TMDB 翻譯／TMDB 其他名稱）、語言、地區、類型、取得時間；和人工查核（`VERIFIED`）的別名分開。TMDB 其他名稱只有地區，語言留空。
- 空白名稱略過；同一部、同語言地區重複的略過；其他名稱和翻譯相同時只留翻譯。不同語言用同一個名稱時都保留，供計算涵蓋率。
- 同一部影集的名稱同時有人工查核與 TMDB 時，視為同一個候選；不同影集同名時全部列出，不代為挑選。
- 期限沿用熱門資料庫（匯入開始後六個月），補譯名不會延長。
- 只比對完整名稱；暱稱、錯字與部分名稱不在這裡處理。

## 依製作國家補抓（Issue #45）

先完成全球 500 部的匯入，再補抓韓、日、台、陸各自熱門前 200 名的真人劇（已在清單裡的也算在 200 名內，只匯入缺的）；補完一樣要跑上面的 `--translations` 補譯名。執行前先備份資料庫。

```powershell
java "-Dloader.main=com.group12.tvsearch.sources.PopularCatalogImportCommand" -cp target/tvseries-search-0.1.0-SNAPSHOT.jar org.springframework.boot.loader.launch.PropertiesLauncher "<資料庫路徑>" --approved-use --countries KR,JP,TW,CN
```

最後一行是 `COUNTRY_IMPORT: 結果; KR=… (new …); …; catalog=總部數; …`，KR 後面是該國算進前 200 名的部數，new 是這次新匯入的：

| 結果 | 意思 |
| --- | --- |
| `COMPLETE` | 每國都有 200 名 |
| `SOURCE_EXHAUSTED` | 有國家翻完 30 頁仍不足 200 名；後面的數字就是實際部數 |
| `REQUEST_BUDGET` | 用完單次 2500 個請求；再執行會續跑 |
| `RATE_LIMITED` 等錯誤 | 立刻停止，已完成的保留；處理原因後再執行 |

- 每個請求前等 350ms，不自動重試；動畫、實境等被範圍檢查剔除的也要 1 個請求，不計入 200 名。
- 已在全球 500 部或其他國家清單裡的真人劇算進 200 名，不發請求；在別處已被剔除的直接略過，也不算。
- 國家清單一旦開始，部數不能改；要改請用新的資料庫。
- 涵蓋率報告會分段列出「全球熱門」與各國補抓。
