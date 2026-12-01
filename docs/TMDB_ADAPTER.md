# Optional TMDB adapter — P2-02 groundwork

HttpTmdbClient implements the existing TmdbClient interface. It is an optional metadata identity resolver, not a web search source. Normal SearchService does not call it yet; merely enabling the bean does not add live results to the UI.

## Credentials and activation boundary

Default TMDB_ENABLED=false creates NoOpTmdbClient. With TMDB_ENABLED=true, configure either TMDB_READ_ACCESS_TOKEN for Bearer header authentication or TMDB_API_KEY for the v3 api_key query parameter. A configured read token takes precedence. Clear a previously misconfigured read-token variable before selecting API-key authentication. The application reads environment variables from its launching process. Example .env files require an explicit loader. Both modes use safe diagnostic categories and suppress raw transport exceptions that could contain request URLs.

No token was provided/read, no real request was made, no TMDB metadata was persisted, and no paid account was created in this session. Before displaying retrieved data, satisfy TMDB's attribution/logo requirements and applicable accepted terms. Live smoke verification remains blocked until access and those requirements are in place.

## Behavior and budget

- Blank query returns empty without network.
- One TV-only search request, then at most one details request. No pagination, automatic retries or movie endpoint.
- Query is Unicode normalized/URL encoded; language is en-US for response field interpretation, with no origin-country restriction.
- Exact normalized name/original_name match only. Multiple candidate IDs or additional search pages return empty rather than guess. This intentionally favors precision over recall and may miss valid translated/alternative titles. Full verified alias coverage is P2-03.
- Details must confirm the same ID, nonempty original title, Scripted or Miniseries type, nonempty genre metadata, and no Animation/Documentary/Reality/Talk/News genre. Missing metadata does not establish scope. English genre labels/type allowlists are conservative assumptions pending live verification; they are not a complete independent content classifier.
- Response origin_country becomes the series country; query language never sets country. Stable identity uses TMDB TV ID and tmdb:tv:{id} external reference.
- Default connect timeout 3s, request timeout 5s; redirects disabled. There is no retry after 429. Two calls per resolution is a per-resolution bound, not a global account quota manager.
- Authentication, rate-limit, timeout, network, malformed-response, HTTP and interruption failures have typed safe reasons. Interrupted threads are restored. No response body, token, request URL or wrapped transport cause is placed in error messages.
- Response size is validated after download; this adapter is not yet a streaming bounded-body transport. Caller should not expose unbounded resolution loops.

## Verification

Local HttpServer tests use a plainly synthetic token and original JSON responses. They test actual HTTP request encoding/header behavior, five-language input with independent US fixture origin, ambiguous/empty results, malformed data, non-TV scope, miniseries, 401/403/429/500/redirect, timeout, network errors, missing credentials and default NoOp configuration. These are not real metadata or verified translations.

Full suite: **85 tests, zero failures/errors/skips**, 6.315s on Java21/release17. TMDB-specific transport cases: 32; configuration cases: 2. Parent SQLite PR Java17 CI passed (41670280592).

## Official references checked 2026-11-04

- [TV search](https://developer.themoviedb.org/reference/search-tv)
- [TV details](https://developer.themoviedb.org/reference/tv-series-details)
- [Application authentication](https://developer.themoviedb.org/docs/authentication-application)
- [Rate limiting](https://developer.themoviedb.org/docs/rate-limiting)
- [Attribution/noncommercial FAQ](https://developer.themoviedb.org/docs/faq)

Next: live smoke validation after authorization/configuration, verified alias provenance and explicit ambiguous identity behavior. Do not mark real TMDB integration complete from mock results alone.

## 2026-11-05 credential compatibility

TMDB_API_KEY is now supported alongside TMDB_READ_ACCESS_TOKEN, following the official application-authentication reference below. Transport tests cover two authenticated API-key requests, read-token precedence and credential-safe failure diagnostics. Full local suite passes 131 tests. Real credential acceptance still requires a successful TMDB response from the configured launching process.

## 翻譯與其他名稱（2026-12-01，A/tmdb-translations）

- `TmdbClient.tvTranslations(tvId)`：`GET /tv/{id}/translations`，每筆為語言碼（`iso_639_1`）、地區碼（`iso_3166_1`）、劇名（`data.name`）；劇名空白的語言略過。`tag()` 回傳 `zh-TW` 這類標記。
- `TmdbClient.tvAlternativeTitles(tvId)`：`GET /tv/{id}/alternative_titles`，每筆為地區碼、名稱、類型（TMDB 原樣字串，常為空白）；名稱空白略過。
- 兩者預設回傳空清單；`HttpTmdbClient` 每次呼叫 1 個請求，沿用原本的金鑰、逾時與錯誤分類，不重試。官方速率限制約每秒 40 個請求，遇到 429 停止。
- 假資料：`TmdbFixtureClient`（TV ID 900001–900003，全部標「[假資料]」）；900002 沒有 zh-TW，900002 與 900003 的 zh-CN 譯名相同。
- 小實測（只在有金鑰的 PowerShell 視窗執行，只印劇名，不印金鑰）：

```powershell
java "-Dloader.main=com.group12.tvsearch.sources.TmdbTranslationsCommand" -cp target/tvseries-search-0.1.0-SNAPSHOT.jar org.springframework.boot.loader.launch.PropertiesLauncher 1396
```
