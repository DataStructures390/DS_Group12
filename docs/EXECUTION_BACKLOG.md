# Execution backlog

Baseline: main at 2b98cec, inspected 2026-11-03. Original working tree clean; origin = https://github.com/DataStructures390/DS_Group12.git. Java 21.0.12.1, Maven initially absent; isolated Maven 3.9.11 installed under the parent work/tools directory, then generated project Wrapper 3.3.4 pinned to Maven 3.9.11. Baseline: 6 tests pass. No AGENTS.md found in the checkout. Read root/spec/roadmap and every module TODO, src/main, src/test and Java CI.

All owners remain **unassigned**; Codex implemented changes without assigning team members. Done means local evidence below, not merged/CI verified. Unlisted broad TODO checkboxes stay open until their whole scope is satisfied.

| ID | Priority | Owner | Dependencies | Affected files / deliverables | Acceptance and tests | Status |
|---|---|---|---|---|---|---|
| P0-01 | P0 | unassigned | — | pom.xml, src, java-ci.yml; stage report | Confirm remote/status; run actual Java/Maven tests | Done: baseline 6 pass |
| P0-02 | P0 | unassigned | P0-01 | this file; all TODO inventories | Tasks carry owner, dependency, affected files, acceptance, test, status | Done |
| P0-03 | P0 | unassigned | teacher | PROJECT_SPEC, ROADMAP | Actual rubric clarifies Tree/BFS/HTML parsing/LLM requirements | Blocked: teacher rubric unavailable |
| P0-04 | P0 | unassigned | — | SOURCE_POLICY.md | Official-source matrix; selected plan rights, costs, quotas and coverage | Partial: matrix done; plan rights/key/20 live cases pending |
| P0-05 | P0 | unassigned | P0-01 | LOCAL_SEARCH_CONTRACT.md; model/service/controller | Minimal local I/O, scoring and status contract; integration tests | Done for Stage 1; real metadata contract pending P2 |
| P1-01 | P1 | unassigned | P0-01 | LocalDocument, LocalDocumentRepository | >=8 self-authored docs with IDs, category, local source/URL | Done: 12 documents; all 12 URLs tested |
| P1-02 | P1 | unassigned | P1-01 | Tokenizer, InvertedIndex, TokenizerTest | English/CJK, Unicode, duplicates, removal/replacement, null/empty, documented OR | Done; no claim of full five-language segmentation |
| P1-03 | P1 | unassigned | P0-05, P1-01 | LocalSearchProvider, DefaultSearchService | Query passes through actual index without a network API | Done; enabled/disabled integration tests |
| P1-04 | P1 | unassigned | P1-03 | LocalSearchProvider; contract | K/M computed from indexed fields; disclose missing S/F | Done for demo; scoring assertions and rank change |
| P1-05 | P1 | unassigned | P1-04 | RankingAlgorithm, ResultMerger, ranking tests | Deterministic tie, conservative canonical URLs, clamp, Top-K, nonfinite features | Done; query-identity/encoding collision tests |
| P1-06 | P1 | unassigned | P1-03, P1-05 | controllers, static UI, Wrapper; stage report | App JSON/UI returns labeled local results; tests pass; linked docs load | Done locally; browser checks recorded |
| P1-07 | P1 | unassigned | P0-05, P1-06 | SearchService/SearchController, app.js | All + four categories, filter before Top-K, invalid value HTTP400 | Done; integration and browser verification |
| P2-01 | P2 | unassigned | P0-05 | SqliteMetadataRepository, MetadataDocument, db/V1__metadata.sql | Persistent Series/Alias/Document, repeatable migration/seeding tests | Done: 51-test suite; explicit offline seed/reseed; search integration remains separate |
| P2-02 | P2 | unassigned | P0-04, P2-01 | HttpTmdbClient, TmdbConfiguration, TMDB_ADAPTER.md | Env-only token, TV scope filtering, timeout/invalid-key tests | Partial: token and API-key adapters tested in 131-test suite on 2026-11-05; live smoke and attribution/display pending |
| P2-03 | P2 | unassigned | P2-02 | SeriesAlias, AliasEvidence, MetadataSearchIndex | Verified five-language aliases resolve same canonical ID; ambiguity tests | Partial: persisted verified-alias index/collision logic tested with synthetic five-language fixtures; bounded real-source sample now in CURATED_COLLECTION.md: 3 real titles, 15 evidenced language views; broad coverage pending |
| P2-04 | P2 | unassigned | P0-04 | WebSearchClient adapter | Permitted live URLs, metadata, rate limits, mock error tests | Partial: Brave-format offline fixture adapter, mapping/scoring and failure tests done (BRAVE_SEARCH_FIXTURE.md); live transport blocked on plan/rights/key |
| P2-05 | P2 | unassigned | P1-06, P2-04 | service/merger/model provenance | Merge permitted live/local candidates preserving provenance and rights; mock tests | Planned |
| P2-06 | P2 | unassigned | P2-03, P2-05 | future domain filter | Reject non-TV/animation/unrelated pages; keep credible discussions | Planned; local demo corpus is scope-limited, no general live filter |
| P2-07 | P2 | unassigned | P0-03, P0-04, P1-06 | future permitted tree/BFS | Only if rubric requires; depth bound and permitted pages; tests | Conditional, blocked on rubric/rights |
| P3-01 | P3 | unassigned | P2-03, P2-05 | future fallback state machine | Bounded aliases/source retries and honest final no-result; state tests | Planned |
| P3-02 | P3 | unassigned | P3-01 | AiFallbackService adapter | Optional candidate terms only, request/token budget, validation and timeout tests | Planned |
| P3-03 | P3 | unassigned | P2-03 | evaluation cases | Reviewed cross-country five-language canonical-ID cases | Planned; local regression is not this evaluation |
| P3-04 | P3 | unassigned | P2-05 | evaluation/report | Human-labeled live ground truth, Precision@5/hit/no-result metrics | Planned; no fabricated metric |
| P3-05 | P3 | unassigned | P1-07 | static UI | Loading/error/empty, responsive and keyboard; actual browser checks | Partial: dark responsive interface and empty-category recovery verified 2026-11-05; full accessibility audit pending |
| P3-06 | P3 | unassigned | P0-03, P3-04 | future LLM comparison | Same query set, disclosed method and measured comparison | Conditional |
| P3-07 | P3 | unassigned | P3-04 | final report/demo | Reproducible runbook, actual screenshots, limitations, costs | Stage 1 report/runbook done; final project report planned |

## Next commands

### 2026-12-09 nightly test (shared in-memory cache)

- P3-01 / P2-04: `ai/FallbackSearchCache` backs four caches (fallback snapshots, the web search cache, site ranking and Tavily page contents/children) but had no direct test; only `CachedWebSearchClientTest` exercised `get` indirectly, and `peek`/`put` (the batch Extract path) were untested. Added `FallbackSearchCacheTest` (13 cases, plain strings, no network): invalid TTL/capacity rejected; hit until the exact expiry instant; values refused by the `cacheable` predicate and loader exceptions are returned/rethrown but never stored; zero TTL disables `get` and `put`; `peek` never loads and treats the expiry instant as gone; `put` entries are served by `get` without loading, restart their TTL, and evict least-recently-used only for a new key; concurrent callers of one key share one load, and when it fails the waiter gets 「搜尋暫時無法使用。」; a new key is refused with 「搜尋快取忙碌，請稍後再試。」 while `capacity` loads are in flight. All cases passed against the existing code, so no behavior changed. 796 local tests pass (`clean verify`).

### 2026-11-29 nightly test (URL de-duplication contract)

- P1-05: LOCAL_SEARCH_CONTRACT.md lists the exact URL de-duplication rules, but only a few were tested (lower-case host, port 443, fragment, query identity). Added `ResultMergerTest` (8 cases, synthetic `.example` URLs, no network) covering each clause: the first candidate and the original order are kept; scheme/host are lower-cased but path case is kept; only the scheme's own default port is removed (`http:80`, `https:443`, while `https:8443` and `http:443` stay); fragments are dropped, dot segments and an empty root path are normalized; trailing slashes, percent encoding (`%2F` vs `/`) and query order are preserved; HTTP vs HTTPS and tracking parameters are not treated as equal; surrounding whitespace is trimmed; relative demo URLs and non-HTTP URLs keep exact identity. All cases passed against the existing code, so no behavior changed. 224 local tests pass (`clean verify`).

### 2026-11-29 nightly fix (source-neutral page wording)

- P3-05 / P2-04: the search page claimed a fixed source regardless of mode. While loading it always said "正在搜尋本地索引…", and the footer's 「關於搜尋資料」 panel always said "網頁結果目前使用本地索引", even with `--search.web.provider=brave-fixture`, where queries without a local match return Brave fake-data pages. The loading line now says "正在搜尋…" and the footer says the actual source is given by the collection message above it and each result's source label (both already mode-specific). Wording-only front-end change; no API change. 216 local tests pass (`clean verify`), unchanged by this edit. NOT browser-verified (the preview server was not started in the nightly run).

### 2026-11-27 nightly test (search parameters)

- P1-07: LOCAL_SEARCH_CONTRACT.md promises that `/api/search` clamps `limit` to 1–50 in the controller, defaults to 10, treats an omitted category as All and rejects unknown categories / non-integer limits with HTTP 400, but only the service-level clamp and two 400 cases were tested. Added `SearchControllerTest` (15 cases) against a recording service, no index or network: default call is `("", 10, All)`; 0, -5 and `Integer.MIN_VALUE` become 1, 51 and `Integer.MAX_VALUE` become 50; an empty `category=` means All; the exact enum name is passed through; `abc`, `1.5`, `2147483648`, lower-case `professional_review` and `UNKNOWN` return 400 without calling the service. Test-only change; no behavior changed. 216 local tests pass (`clean verify`).

### 2026-11-25 nightly test (collection examples)

- P1-06 / P3-05: `/api/collection` supplies the "試試：" example buttons, but its default local-demo mode and its demo-disabled mode had no tests (only the Brave fixture, curated and popular modes did). Added two tests: in the default mode the endpoint reports `demo` with exactly 港灣燈火 / Midnight Garden / 山間列車, and each advertised example really returns `LOCAL_DEMO_RESULTS` with 4 results; with `search.local-demo.enabled=false` and no web provider it reports `disabled`, the message 「本地示範已關閉。尚未接上即時網頁搜尋。」 and no examples, so the page never suggests a title that can only return NO_LIVE_SEARCH. Test-only change; no behavior changed. 201 local tests pass (`clean verify`).

### 2026-11-24 nightly fix (blank query reset)

- P3-05: submitting a search box that holds only spaces passes the browser's `required` check. The page then showed "請輸入影集名稱或關鍵字。" but left the previous series panel on screen (and any in-flight metadata request running), and clicking a category tab silently re-ran the previous query. Before the first search the status line is hidden, so there was no feedback at all. A blank submit now clears the previous query, aborts and hides the series panel, empties the box and asks the browser to point at it (`reportValidity`). Front-end only; there are no automated JS tests, and this change was NOT browser-verified (the preview server was not started in the nightly run). 199 local tests pass (`clean verify`), unchanged by this edit.

### 2026-11-23 nightly fix (ambiguous series message)

- P2-01 / P3-05: in popular (and curated) mode, a name that matches more than one stored series correctly returned `AMBIGUOUS_SERIES` with no results, but the provider replaced the index's explanation with the generic catalog description. Since the search page shows only the server message for this status, the user saw "TMDB 熱門候選中…500 部影集基本資料…" with no hint why nothing came back. The providers now keep the index message for every empty non-`NO_RESULTS` status; `NO_RESULTS` and successful searches still carry the catalog description. Regression test uses a synthetic two-series store sharing one title (fails on the previous code). The curated path got the same one-line change but has no test of its own because its checked three-series catalog has no shared names. 199 local tests pass (`clean verify`). Not browser-verified in the nightly run.

### 2026-11-23 nightly fix (origin country order)

- P2-02: in popular mode the metadata panel compared the cached TMDB `origin_country` with the live one as an exact string, so a co-production whose countries TMDB returns in a different order (cached `GB,US`, live `US,GB`) was shown as UNCONFIRMED. The check now compares the two country lists as sets: order no longer matters, but a dropped, added or different country is still not confirmed. Regression test uses a synthetic one-series store and a stub TMDB client (no network). The curated three-series path already used a membership check and is unchanged. 198 local tests pass (`clean verify`). Not checked against live TMDB (no credentials in the nightly run).

### 2026-11-21 nightly test (popular cache expiry)

- P2-01 / P2-02: added a regression test for a popular-500 cache that expires while the server is already running (previously only the startup refusal was tested). Using a synthetic one-series store and a movable test clock, it checks that one second before the six-month expiry search, collection examples and metadata still work, and that at the expiry instant `/api/search` returns `CATALOG_EXPIRED`, `/api/collection` drops the examples and shows the expiry message, and the metadata resolver returns nothing without falling back to a TMDB title search or the web provider. Test-only change; no behavior changed. 197 local tests pass (`clean verify`).

### 2026-11-21 nightly fix

- P3-05: the search page status line now shows only the server message for zero-result statuses that are not "nothing matched" (QUERY_TOO_LONG, EMPTY_QUERY, AMBIGUOUS_SERIES, CATALOG_EXPIRED). Previously it prefixed "0 筆結果。" and appended "try these examples / switch category" hints plus a "查看全部分類" button, which cannot fix an ambiguous name or an expired catalog. NO_RESULTS and NO_LIVE_SEARCH keep the hints. 196 local tests pass (`clean verify`); there are no automated JS tests and this change was NOT browser-verified (preview server not started in the nightly run).

### 2026-11-20 nightly fix

- P1-07: `/api/search` now returns `QUERY_TOO_LONG` (HTTP 200, no results) for queries over 300 characters, matching the search box `maxlength` and `/api/series`. Previously the search endpoint had no bound, so an over-long query was still tokenized, looked up and (with a web provider) forwarded. Checked before any index or provider lookup; boundary tests at 300/301 added. 196 local tests pass (`clean verify`). No UI change: the search box already blocks longer input.

### 2026-11-19 nightly fix

- P1-07 / P2-04: web-provider results now follow the documented contract (category filter and URL de-duplication before Top-K). Previously the service truncated provider candidates to `limit` first, so `limit=1&category=PROFESSIONAL_REVIEW` on the Brave fixture returned NO_RESULTS and `limit=2` could return one page. Regression tests added; 194 local tests pass. Browser UI (limit 10) was not affected for the current fixture.

### 2026-11-07 popular 500 preparation

- User selected popular-first, 500 basic in-scope series; five-language names deferred.
- P2-01 / P2-02 / P2-03: dedicated resumable TMDB cache/importer and offline popular collection implemented; exact 500 synthetic import, dedup/resume/429/expiry tests included. 178 local tests pass.
- Real import NOT RUN: account holder must clarify authorization for intended search/cache use under current TMDB terms. Read docs/POPULAR_CATALOG.md. Existing curated data remains untouched; no claim of 500 live records.

### 2026-11-06 multilingual increment

- P2-03 / P3-03: three curated series now have separately evidenced TMDB TV ID mappings and 15 language/variant names in VerifiedSeriesResolver. Alias HashMap collisions produce no network request; live scope/title/country validation remains mandatory. 163 local tests pass; new live multilingual path pending credential-bearing restart.
- P0-02 / collaboration: detailed four-person suggestions, templates, relative schedule and acceptance criteria published in docs/TEAM_WORKPLAN.md (PR #9). Roles A/B/C remain unclaimed.
- Remaining: broader evidenced catalog and general multilingual resolution, approved web-search service and teacher rubric. These are not marked complete by the bounded sample.

### 2026-11-06 verified increment

- P2-02: 139 tests pass. User reported packaged Java live verification SUCCESS / TV_ID 1396. Separate GET /api/series now returns verified title/origin/link or safe failure states; no persistence or retries. Browser live FOUND verification passed with Breaking Bad / US / TV link 1396 and five local results.
- P3-05: SceneAtlas minimal light interface and independent metadata panel implemented, per user's chosen layout. Offline browser verification preserves five local results while TMDB is disabled. Category changes reuse metadata instead of issuing extra requests. Official TMDB logo and notice added.
- Owner remains unassigned. Next: follow TMDB_LIVE_RUNBOOK.md in the same credential-bearing terminal, verify live panel, then implement verified multilingual identity resolution. Web Search provider selection and teacher rubric remain unresolved; ask user before making those choices.

Windows: `.\mvnw.cmd test`, then `.\mvnw.cmd spring-boot:run`.
Unix: `./mvnw test`, then `./mvnw spring-boot:run`.

P2-01 now has a separate stacked feature branch; see SQLITE_METADATA.md. Next implementation: P2-02 optional TMDB adapter with mock transport tests, then P2-03 verified real aliases. Do not mix unapproved live search into this local PR. In parallel the team can supply the actual teacher rubric and choose an authorized search plan. No teammate names or assignments are assumed.
