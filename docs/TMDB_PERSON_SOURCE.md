# TMDB 演員作品資料來源


更新：2026-12-01，分支 `A/tmdb-person-source`。

- 介面 `PersonCreditsSource`：`searchPerson(名字)`、`tvCredits(personId)`。辨識規則（同名、只留真人劇情、客串與主演）由 B 在 `person/` 實作，規則見 `docs/tasks/B-aliases-query.md`。
- `TmdbPersonCreditsSource`：`GET /search/person`（`include_adult=false`），`also_known_as` 只在 `GET /person/{id}` 才有，所以前 3 位候選各多查 1 次；一次 `searchPerson` 最多 4 個請求，`tvCredits` 1 個（`GET /person/{id}/tv_credits`，只取 `cast`，含 `episode_count`）。不重試，錯誤沿用 `TmdbAccessException`。
- 假資料：`FixturePersonCreditsSource`（person ID 800001–800004，全部標「[假資料]」）。
- 小實測（只在有金鑰的 PowerShell 視窗執行，只印名字與劇名，不印金鑰）：

```powershell
java "-Dloader.main=com.group12.tvsearch.sources.TmdbPersonCreditsCommand" -cp target/tvseries-search-0.1.0-SNAPSHOT.jar org.springframework.boot.loader.launch.PropertiesLauncher "Bryan Cranston"
```
