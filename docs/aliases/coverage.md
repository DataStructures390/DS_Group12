# 譯名涵蓋率與準確度

## 摘要

待補：B 在本機執行下面的指令後，把 `coverage-summary.md` 的內容貼到這裡，並寫上執行日期。

## 重現方式

先完成譯名匯入（見 `tmdb-titles-import.md`）。不連網路、不需要金鑰，也不會修改譯名資料：

```powershell
java "-Dloader.main=com.group12.tvsearch.alias.AliasCoverageCommand" -cp target/tvseries-search-0.1.0-SNAPSHOT.jar org.springframework.boot.loader.launch.PropertiesLauncher "<資料庫路徑>" "<專案外的輸出資料夾>"
```

- `coverage-summary.md`：只有數量，可以提交與分享。
- `coverage-detail.txt`：每部的譯名與缺漏、同名清單、不一致項目。內容是 TMDB 快取，只留在本機，不提交、不互傳、不提供給 AI。輸出資料夾在 git 專案內時程式會拒絕。

同一個資料庫與別名檔會得到相同的摘要；每個人的熱門清單不同，數字也會不同。

## 涵蓋率怎麼算

以「部」為單位，分母是本機熱門影集數，每種語言有三個數字：

1. **只算 TMDB 翻譯**：不含「其他名稱」，因為它只有地區、沒有語言。
2. **加上原文劇名**：TMDB 常把和原名相同的翻譯留空，所以原文語言相同就算有。中文原名只算進製作國家／地區對應的語言（台灣 zh-TW、香港 zh-HK、中國 zh-CN）。en-US 顯示名稱可能只是沒有英文譯名時的替代，不算英文翻譯。
3. **再加人工查核**：補缺漏的效果看這一欄。人工資料只分繁簡，`zh-Hant` 算進 zh-TW、`zh-Hans` 算進 zh-CN。

譯名匯入未完成的影集另外列出，它們的「缺」不代表 TMDB 沒有。

## 一致率怎麼算

- 只比對在本機熱門資料庫內的人工查核影集；一部影集的一個語言算一筆。
- `zh-Hant` 比 zh-TW、`zh-Hans` 比 zh-CN，日、韓、英比同語言。兩邊各有多個名稱時，有一個相同就算一致（忽略大小寫、全半形與多餘空白）。
- TMDB 翻譯空白時，改用同語言的原文劇名比對，並列出筆數。
- `zh-Hant` 只和 zh-HK 相同時另外列出，不算一致，但列入比對筆數。
- TMDB 沒有該語言名稱的不列入比對筆數，另外計數。
- 一致率＝一致 ÷（一致＋只和 zh-HK 相同＋不一致）。只和「其他名稱」相同仍算不一致，明細會註明。
