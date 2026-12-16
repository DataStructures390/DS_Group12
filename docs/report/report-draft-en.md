# DramaRadar (追劇雷達) — Final Written Report (Detailed Draft, English)

> Data Structures final project, Group 12. English translation of [report-draft.md](report-draft.md) by D, based on the Chinese draft at `ca601bb` (2026-12-15). The Chinese draft was written against `main` `86f8bb6` (2026-12-09), with sections 5–7, 10 and 11 updated against `b7ba9c7` (2026-12-12).
>
> - This is the **detailed draft**. The instructor's notice (12/14) sets the upload deadline for code and report at **12/24**; length and format may still be trimmed.
> - Written: sections 0–12. Sections 5–7 are compiled from B's and C's write-ups (A approved quoting them directly). Section 9 is based on the 45-query live evaluation of 12/12 and D's manual annotation (`evaluation/results.md`); section 12 is compiled from the GitHub PR history, and each member should confirm their own row. Where the source material for each section lives is listed in [README.md](README.md).
> - Every number cites its source (a file in the repo or a PR). Numbers without a source are not included.
> - Member names follow the group roster provided by D (12/15).
> - Interface labels, file names and PR titles are in Chinese in the actual system; this translation gives their English meaning, with the original Chinese where it helps to find it on screen.

---

## 0. Mapping to the Instructor's Six Stages

The instructor's "Beat Google" slides list six stages. The table maps each stage to our implementation and the demo; status as of 2026-12-09 (#72, #84 and #85 merged).

| Stage | Requirement | Our approach (code location) | PRs | On screen | Demo |
| --- | --- | --- | --- | --- | --- |
| 1 | Rank web pages by keywords | Whole-page keyword score: counts in title, snippet and body, weighted (`ranking/KeywordFrequency`, `RankingAlgorithm`) | #57, #62, #64 | Score details list title / snippet / body counts (#84) | [Demo script](../presentation/demo-script.md), stage 1 |
| 2 | Rank web sites by keywords | Each search result is a root; BFS builds a site tree and a post-order sum gives the site score (`sitetree/`) | #70, #73, #74 | "Site ranking" button and tree view (#84) | Stage 2 |
| 3 | Re-rank Google web sites by keywords | Keep the provider's original position `originalRank` and re-rank with our formula | #57 | "Re-ranked #N" shown next to "original #M" (#84) | Stage 3 |
| 4 | Derive relative keywords | Derive related keywords from the body text of the top-ranked pages (`query/RelatedKeywordDeriver`) | #80 | Clickable related-keyword buttons (#84) | Stage 4 |
| 5 | Webrize your search engine | Spring Boot back end + plain HTML / CSS / JS front end | several | Category tabs, source labels, three states (#84) | Stage 5 |
| 6 | Mobilize your search engine | Responsive layout, 44px tap targets (`static/style.css`) | #72 | 375 / 414px measurements + real-phone screenshots (#72) | Stage 6 |

---

## 1. Motivation and Scope

### 1.1 Motivation

When looking for reviews, opinions or streaming platforms for a TV series, people run into three problems:

1. **Inconsistent titles**: the same series has different titles in different regions — "Breaking Bad" is "絕命毒師" in Taiwan. Searching with one name misses the discussion in other languages.
2. **Mixed scope**: general search engines mix together movies, animation and variety shows that share a name.
3. **Opaque ranking**: users cannot see why a result is ranked at the top.

Our group therefore built a search engine that **covers only live-action drama series** and whose ranking can be explained.

### 1.2 Scope

Decisions already fixed in `docs/PROJECT_SPEC.md` §1 and §2:

- **Included**: live-action drama series and miniseries worldwide.
- **Excluded** (never in the formal results): movies, animated series, variety and reality shows. Pages excluded for this reason appear only in a separate "extended results" list labelled "outside our scope, not verified as a series"; they get no series ID and take no part in ranking or evaluation scores.
- **Language is separate from country**: input in Traditional Chinese, Simplified Chinese, English, Japanese and Korean is supported. The input language does not restrict the series' country of origin; for example, Chinese input can find American series.
- **Role of AI**: only when the normal search finds nothing, AI suggests "candidate titles". A candidate is shown only after it has been searched again and verified as a series. AI does not decide the ranking and does not produce result URLs.
- **Compliant data sources**: we do not crawl PTT, Dcard or any other site. Web pages come only through search APIs (Tavily primarily, Brave as backup); series identification uses TMDB.

### 1.3 The Ten Fixed Decisions

The specification (`docs/PROJECT_SPEC.md` §2) lists ten decisions settled before development started, summarized here:

| # | Decision | Direction |
| --- | --- | --- |
| Q1 | Search scope | Live-action drama series / miniseries worldwide |
| Q2 | Site strategy | Prefer designated sources such as PTT and Dcard; widen to other legitimate sources when they are not enough |
| Q3 | Use of AI | Only to expand keywords when normal search is insufficient; never to supply unverified results directly |
| Q4 | Interface | Google-style mixed results + category tabs |
| Q5 | Architecture | Web Search API + SQLite series database + our own inverted index |
| Q6 | Expansion | Directly relevant results first; extended information must be clearly labelled by type |
| Q7 | Resources | 4 people, 4–6 weeks, group API budget NT$300–1,000 |
| Q8 | Target sources | PTT, Dcard, Wikipedia, TMDB, Rotten Tomatoes, Douban, official streaming platforms |
| Q9 | Ranking | Keywords 45%, series relevance 30%, source suitability 15%, freshness 10% |
| Q10 | No results | Multi-stage search + AI fallback; if still nothing, say so honestly and never fabricate |

---

## 2. System Architecture and Search Flow

### 2.1 Technology

| Layer | Technology |
| --- | --- |
| Back end | Java 17, Spring Boot 3.5, Maven, JUnit (`./mvnw clean verify`) |
| Database | SQLite: series, verified aliases, documents |
| Own index | `HashMap` / `HashSet` inverted index (`indexing/InvertedIndex`) |
| External services | Tavily (web search, page content), Brave (backup), TMDB (series and actor data), Gemini (candidate titles only) |
| Front end | Plain HTML / CSS / JS in `src/main/resources/static/` |

### 2.2 The Flow of One Search

The full flowchart and sequence diagram are in [docs/diagrams/search-flow.md](../diagrams/search-flow.md), and the class diagram in [docs/diagrams/class-diagram.md](../diagrams/class-diagram.md) (both drawn from the actual code and rendered directly on GitHub). In words:

1. **Query normalization** (`query/QueryProcessor`): Unicode NFKC normalization, lowercasing, collapsing extra whitespace; overly long queries are rejected (`QUERY_TOO_LONG`).
2. **Series identification**: first look up locally verified aliases (for example "絕命毒師" → the same series ID as Breaking Bad), confirming with TMDB when needed.
3. **Getting candidates**:
   - Local: query the inverted index for documents we are allowed to index.
   - Web: call Tavily search (the setting `search.web.provider` switches to Brave), recording each result's original position in the provider's response.
4. **Scope filtering and series verification** (C): drop out-of-scope pages such as movies and animation; a title shared by several series needs a first-air year or TMDB ID to be confirmed.
5. **URL deduplication** (`ranking/ResultMerger`): normalize URLs and deduplicate with a `HashSet`, keeping the higher-scoring copy.
6. **Ranking** (`ranking/RankingAlgorithm`): score with the four-factor formula and take the top K with a `PriorityQueue`.
7. **Fallback flow** (C): when formal results are insufficient, try aliases, actor credits and related terms in turn, and only then ask AI for candidate titles; a candidate must be searched again and verified before it is shown as "maybe" (可能是). The number of external calls per search is capped.
8. **Response and display**: results are shown by category (discussion, series info, professional reviews, where to watch), together with related keywords, extended results and diagnostics.

"Site ranking" (stage 2) does not run on every search. It calls `/api/site-ranking` only after the user presses the button, so ordinary searches do not spend page-content credits (see section 6).

### 2.3 Suggested Classes vs. Actual Classes

Specification §6 lists suggested class names. Some classes were renamed or split during implementation; the mapping is in the "Suggested classes vs. actual classes" section of [class-diagram.md](../diagrams/class-diagram.md) and is not repeated here.

---

## 3. Data Structures and Complexity

This section lists the data structures actually used in the project, the classes they live in, and why we chose them. N is the number of candidate results and K the number of ranks kept.

### 3.1 Summary

| Data structure | Class | Purpose | Time complexity |
| --- | --- | --- | --- |
| `HashMap<String, Set<String>>` | `InvertedIndex.postings` | term → IDs of documents containing it | average O(1) per term |
| `HashMap<String, Set<String>>` | `InvertedIndex.documentTerms` | document → its terms, for updating or deleting a document | deleting a document: O(its distinct terms) |
| `HashSet<String>` | `ResultMerger` | deduplicate normalized URLs | average O(1) each, O(N) overall |
| `PriorityQueue` | `RankingAlgorithm.rank` | keep only the K highest scores | O(N log K), plus O(K log K) for the final sort |
| `ArrayDeque` + `HashSet` | `SiteTreeBuilder` | BFS queue and visited URLs for the site tree | each node enters and leaves the queue once |
| Recursion (post-order traversal) | `SiteScorer` | score child pages first, then add to the parent | O(number of tree nodes) |
| `HashMap<String, Set<Long>>` | `AliasCatalog` | normalized name → set of series IDs; the value is a set, so all series sharing a name are listed | average O(1) per name |
| `HashMap` + `PriorityQueue` | `RelatedKeywordDeriver` | count how many pages each term appears on, take the top 8 | O(terms × log 8) |
| `LinkedHashMap` (access order) | `FallbackSearchCache` | least-recently-used (LRU) cache, 300 s by default | average O(1) per access |
| SQLite indexes and unique constraints | series / alias / document tables | persist series identity, aliases and sources | handled by the database |

### 3.2 Inverted Index (HashMap + HashSet)

**How it works**: `InvertedIndex` holds two `HashMap`s:

- `postings`: each term maps to a `HashSet` of IDs of the documents that contain it.
- `documentTerms`: each document maps to all its terms. When a document is updated, its old terms are first removed from `postings` using this map, then the new terms are added; a term left with no documents is deleted entirely.

**Tokenization** (`indexing/Tokenizer`): Latin-script text such as English is split into whole words; Chinese, Japanese and Korean are split into adjacent character pairs (bigrams), and no mixed bigram is produced where two scripts meet. A query takes the union of the documents of all its terms (OR search).

**Why we use it**: a query only reads the document lists for its own terms instead of scanning every document. The costs are:

- Building the index takes extra time and memory.
- A very common term's list can approach the whole collection, which shrinks the advantage.
- Bigrams are a purely surface split, not real Chinese word segmentation.

**Experiment**: `evaluation/IndexBenchmark.java` uses generated synthetic terms (3 per document) to compare query time for the inverted index and for scanning every document. Results are recorded in `evaluation/benchmark-sample.json` (Java 21.0.12.1; each measurement repeated 100 times, median of 11 samples):

| Documents | Query | Hits | Build index (ms) | Inverted index (µs) | Linear scan (µs) |
| ---: | --- | ---: | ---: | ---: | ---: |
| 100 | unique50 | 1 | 2.814 | 6.769 | 2.419 |
| 100 | term7 | 1 | 2.814 | 6.309 | 1.578 |
| 100 | absent | 0 | 2.814 | 3.797 | 1.550 |
| 1,000 | unique500 | 1 | 10.097 | 2.485 | 19.427 |
| 1,000 | term7 | 10 | 10.097 | 2.638 | 5.417 |
| 1,000 | absent | 0 | 10.097 | 1.913 | 5.853 |
| 10,000 | unique5000 | 1 | 52.372 | 1.465 | 57.836 |
| 10,000 | term7 | 100 | 52.372 | 4.499 | 63.232 |
| 10,000 | absent | 0 | 52.372 | 0.887 | 64.889 |

**Observations**:

- At 100 documents the linear scan is actually faster: with so little data, the index's extra lookups and result-set construction cost more.
- From 1,000 documents up, scan time grows with the collection while the index stays almost flat. At 10,000 documents a term that appears once is found about 39 times faster (57.836 ÷ 1.465).
- For term7, which hits 100 documents, the index takes longer (4.499 µs) than for queries hitting one document, showing that query cost depends on the number of matching documents.
- Limits: this is a small single-machine, single-session experiment on synthetic data; it does not represent the distribution of real web text, and the record does not state the hardware used.

### 3.3 URL Deduplication (HashSet)

The same page may be found once for each query term (for example the Chinese and the English title). `ResultMerger` first normalizes the URL:

- Lowercase the scheme and host.
- Drop the default port (80 for http, 443 for https).
- Turn an empty path into `/`.

Normalized URLs go into a `HashSet`. The first occurrence is kept, and a `HashMap` records its position in the list; on a later occurrence with a higher score, the entry at that position is replaced. The order therefore follows first appearance, but the highest-scoring copy is kept. Overall O(N).

Note: `m.imdb.com` and `www.imdb.com` are different hosts and are not merged.

### 3.4 Top-K Ranking (PriorityQueue)

`RankingAlgorithm.rank` does not sort all N items. It keeps a **min-heap** of at most K items (lowest score on top):

1. Each candidate is scored and pushed onto the heap.
2. When the heap exceeds K items, the top (currently lowest score) is removed.
3. After all candidates, the heap holds the top K, which are sorted once for output.

Time O(N log K), extra space O(K). When K is much smaller than N this beats a full O(N log N) sort. Ties are broken by URL in lexicographic order so results are reproducible.

### 3.5 Site Tree, Related Keywords and Cache

These three were designed and implemented by C, B and A respectively and are described in detail in sections 6 and 7; here we only describe the role of the data structures:

- **Site tree (C)**: `SiteTreeBuilder` uses an `ArrayDeque` as the BFS queue. Starting from a search result's URL, it finds child pages on the same site level by level, using a `HashSet` of visited URLs to avoid duplicates and cycles. `SiteScorer` uses a recursive post-order traversal: it scores all child pages first, then adds "sum of child scores × 0.5" to the parent, so the root's score is the whole site's score.
- **Related keywords (B)**: `RelatedKeywordDeriver` uses a `HashMap` to count how many pages each term appears on, then a `PriorityQueue` to take the top 8.
- **Cache (A)**: `FallbackSearchCache` implements an LRU cache with an access-ordered `LinkedHashMap`. Searching the same query again within 300 seconds, or just switching category tabs, uses the cache and makes no external calls.

---

## 4. Ranking Formula (Stages 1 and 3)

### 4.1 The Four-Factor Formula

Each result's score is a weighted sum of four factors, each between 0 and 100 (`RankingAlgorithm.score`; weights from specification Q9):

```text
Score = 0.45 × K + 0.30 × M + 0.15 × S + 0.10 × F
```

| Factor | Meaning | How it is computed for web results (actual code) |
| --- | --- | --- |
| K | Keyword relevance | See 4.2 |
| M | Series relevance | Share of query terms that appear in the **title** (0–100) |
| S | Source suitability | Table lookup by domain, e.g. wikipedia.org and themoviedb.org 80; imdb.com and rottentomatoes.com 75; ptt.cc and dcard.tw 70; unknown domains 20 (`sources/BraveResultMapper`) |
| F | Freshness | By publish date: 100 within 30 days, 0 after 3 years, linear in between; 0 if the date is missing or in the future |

Each factor is clamped to 0–100 before use; non-numbers (NaN, infinity) count as 0.

**Limits we state honestly**:

- These weights are the specification's **initial values** and have not been tuned by experiment.
- Local data has no trustworthy source or date, so local results get S = F = 0. For example, an exact local title match often scores 75 (K = M = 100, S = F = 0).
- The provider's own score (such as Tavily's score) is not used; only the returned title, snippet, URL, date and body text are.

### 4.2 Whole-Page Keyword Score K (Stage 1)

With whole-page mode on (`search.web.tavily.include-raw-content=true`), the same search also returns each page's body text, and we count query-term occurrences separately in the **title, snippet and body** (`ranking/KeywordFrequency`, designed by A; documented in `docs/PAGE_CONTENT_KEYWORDS.md`):

```text
coverage  = share of query terms found in title + snippet (0–100)
W         = 5 × title count + 3 × snippet count + 1 × body count
frequency = 100 × (1 − e^(−W / 20))
K         = 0.75 × coverage + 0.25 × frequency     (rounded to 1 decimal place)
```

Design rationale:

- **Title weighted highest**: a query term in the title usually says more about the page's topic than one buried in long body text.
- **Saturating function**: `1 − e^(−W/20)` keeps rising as W grows, but ever more slowly, so long pages cannot gain unlimited points by repeating words. At W = 20 the frequency part reaches about 63%, at W = 60 about 95%.
- **Coverage dominates (75%)**: a page matching every query term gets K ≥ 75; a page matching only half of them gets at most 62.5 however often it repeats them, preserving "full matches first".
- **Fair treatment of pages without body text**: if the body cannot be fetched, its count is 0 and the same formula applies, so no page gains an advantage from a different formula.

Counting rules: the same NFKC and case normalization, duplicate query terms removed; English matches whole words; Chinese counts non-overlapping occurrences of the full query term.

**The API returns the counting evidence** (`keywordEvidence`: titleMatches, snippetMatches, bodyMatches, weightedTotal). The interface's "score details" panel shows these numbers (#84), so users can see where a result's K came from.

**How the formula was revised**: the first version (#62) was `coverage + (100 − coverage) × 0.5 × (1 − e^(−W/20))`. The live test on 12/03 (`notes/stage-reports/2026-12-03-tavily-raw-content-live.md`) found that when coverage is 100 this always yields 100, so body counts could never affect K. A therefore switched to the current fixed weighting (#64). `docs/PAGE_CONTENT_KEYWORDS.md` recomputes with the W values published in the 12/03 report: the top five Breaking Bad results all had K = 100 under the old formula and 97.9, 99.9, 93.2, 84.8 and 94.4 under the new one, which separates them. This is a recomputation of the formula, not a new live test.

### 4.3 Original Rank and Re-ranking (Stage 3)

Every web result keeps two fields:

- `originalRank`: the page's position in Tavily's returned list.
- `originalQuery`: the query term used to fetch the page (for example the Chinese or the English title).

After our formula recomputes the scores, the interface shows both positions side by side, such as "re-ranked #1" and "Tavily original #8" (#84). Local data has no provider position and shows "local data, no provider rank".

In the 12/03 live test (same report, using the first K formula from #62), the top five formal results for Breaking Bad moved as follows:

| Our rank | Tavily rank | URL | Total score |
| ---: | ---: | --- | ---: |
| 1 | 8 | rottentomatoes.com/tv/breaking_bad | 95.912 |
| 2 | 5 | m.imdb.com/title/tt0903747 | 86.250 |
| 3 | 9 | netflix.com/title/70143836 | 85.500 |
| 4 | 15 | ptt.cc/bbs/EAseries/M.1384746064.A.061.html | 85.500 |
| 5 | 6 | ptt.cc/bbs/EAseries/M.1570417737.A.505.html | 85.500 |

Points to note:

- The original rank is "the position in the response for that query term". One search may use several query terms, so it is not a single global ranking.
- The table lists only pages that passed scope filtering and series verification and were kept; Tavily's original #1–#4 may have been filtered out.
- The provider's results change over time, so live tests at different times are not directly comparable.

---

## 5. Multilingual Aliases and Actor Search (B)

> Compiled from B's `docs/aliases/report-section.md`, `coverage.md`, `tmdb-titles-import.md` and `actor-search.md` (A approved quoting B's write-up directly); D unified the wording.
>
> **Note on counts**: the formal evaluation and demo run on A's machine. After A imported the additional Korean, Japanese, Taiwanese and mainland Chinese series, it holds **1,175 series**, all with translated titles imported (provided by A). The coverage and agreement figures in 5.4 and 5.5 are from B's machine on 2026-12-03 (1,168 series at the time); we keep B's numbers, so their denominator is 1,168.

### 5.1 Why Aliases Are Needed

The same series has different names in different regions. The system maps every verified name to one series ID, so a name in any language is recognized as the same series, which is then searched with its names in other languages. The table design is in the [ER diagram](../diagrams/er-diagram.md): the primary key of `series_alias` is (series, language, normalized name), so one name can belong to different series and the database never forces same-name works to merge.

### 5.2 Data Sources and Import

- **Popular TMDB series**: the global top 500, plus popular live-action series from Korea, Japan, Taiwan and mainland China added per Issue #45. The formal demo machine (A) holds **1,175 series** in total; B's machine on 12/03 had 500 + 668 = 1,168. The two machines imported at different times, hence the difference. Only 90 Japanese live-action series were found; another 423 were removed by the scope check (animation, reality and so on).
- **TMDB translated titles**: titles in each language come from TMDB's translations and alternative titles. All 1,175 on A's machine were imported; on B's machine 1,154 of 1,168 had TMDB translations. The import program caps a run at 2,500 requests and can resume from where it stopped without importing twice.
- **Manual verification**: 37 series, 105 entries, each with a source URL and check date; where no reliable source was found the entry says "to be confirmed", and machine translation is never used (`series-research.md`). Two kinds:
  - **Gold standard**, 22 series: used to check how accurate TMDB's translations are (the agreement rate in 5.5).
  - **Gap filling**, 15 series: added only where TMDB lacks a Taiwanese title; counted toward coverage only, not agreement.
  - Both kinds are used in search. The original plan was 30 manually checked series; on 12/01 we switched to automatic TMDB import as the main source, with manual checks as the gold standard and gap filling, so that all popular series could be covered.
- The database lives only on the machine that runs it and is not committed to git; TMDB's terms require re-importing after six months.

### 5.3 After Identifying a Series: Cross-Language Query Expansion

The main use of multilingual identification is to search again with the series' names in other languages once it is identified, to find discussion in those languages (`alias/AliasKeywordExpander`, wired into the search service by A in #41).

- Once **exactly one** series is identified, at most one name per language is added, in the order English, Traditional Chinese, Simplified Chinese, Japanese, Korean — at most 5 names.
- How many extra names are actually searched each time is controlled by A's setting, currently 1 (Issue #26), to limit the number of web searches.
- **No expansion for shared names**: a name that maps to several series is not expanded, and a name that also belongs to another series is not used for expansion, so pages about the other series are not pulled in.

### 5.4 Coverage

| Language | TMDB translations only | + original-language title | + manual verification |
| --- | --- | --- | --- |
| Taiwanese Chinese (zh-TW) | 663 (56.8%) | 800 (68.5%) | 815 (69.8%) |
| Hong Kong Chinese (zh-HK) | 935 (80.1%) | 935 (80.1%) | 935 (80.1%) |
| Simplified Chinese (zh-CN) | 939 (80.4%) | 999 (85.5%) | 1,001 (85.7%) |
| Japanese | 538 (46.1%) | 583 (49.9%) | 584 (50.0%) |
| Korean | 645 (55.2%) | 749 (64.1%) | 750 (64.2%) |
| English | 706 (60.4%) | 1,075 (92.0%) | 1,076 (92.1%) |
| Any Chinese | 1,023 (87.6%) | 1,030 (88.2%) | 1,030 (88.2%) |

The denominator is the 1,168 series on B's machine (the formal demo machine has 1,175; coverage keeps B's numbers). When reading the table:

- "Any Chinese" only means at least one Chinese name exists; it does not mean a Taiwanese title will be found.
- The rates rose after the extra import mainly because the newly added Taiwanese, mainland and Korean series already tend to have Chinese names. The figures for the global top 500 themselves did not change, so this must not be read as the data getting better.
- Japanese series are the weakest part: of the 83 added, only 40 (48.2%) have a Taiwanese title.

### 5.5 Agreement Rate and Same-Name Risk

- **Agreement rate**: 16 of B's 22 gold-standard series are in B's list, and their TMDB names were compared language by language. Taiwanese Chinese 15/15, Simplified Chinese 13/13, Japanese 12/12 and Korean 13/13 agree; English agrees on 14 of 15 (93.3%). The gold standard is mostly well-known series, not a random sample, so it **must not be taken as the accuracy for all 1,168 series**.
- **Same names**: 90 names map to more than one series (38 before the extra import). The system lists them all and lets the user choose; it never picks one on the user's behalf.

### 5.6 Actor Search

When the user types an actor's name, the system lists the live-action series that actor appeared in (`person/ActorRecognizer`, `ActorSeriesFinder`; data from A's TMDB person source).

- **What counts as an actor**: the query must exactly match a name or alias recorded by TMDB (ignoring case, full-/half-width forms and extra spaces), and TMDB must list the person under Acting. Partial matches do not count.
- **Actors with the same name**: all are listed and works are fetched only after the user chooses. In the 12/03 live test, for example, "Lee Jung-jae" matched two people, and the system stopped and asked the user instead of picking one.
- **A name that is also a title**: the title takes priority, and the actor is shown in a separate section.
- **Not found**: the system answers "not an actor" and hands over to the fallback flow; a TMDB connection failure is reported as an error, not as "no such person".
- **Which works are listed**: works whose TMDB genre is animation, documentary, news, reality or talk are excluded; works with no genre at all cannot be scope-checked and are not listed either. Leading roles come first and guest roles (2 episodes or fewer) after them, each group from newest to oldest first-air date, at most 10 series.

**Live TMDB test** (A, 12/03, `notes/stage-reports/2026-12-03-fallback-main-live.md`; these 5 queries are also A01–A05 in the evaluation set):

| Query | Identification | Series (excerpt) |
| --- | --- | --- |
| Bryan Cranston | one person, person 17419 | 10 series, including Breaking Bad (lead), Your Honor, Malcolm in the Middle |
| Aaron Paul | one person, person 84497 | 10 series, Breaking Bad (lead); Better Call Saul and Black Mirror correctly marked as guest roles |
| Lee Jung-jae | two people with the same name (73249, 6570862) | stopped and asked the user to choose rather than picking one |
| 許光漢 (Greg Hsu) | one person, Greg Hsu (1868413), matched through a TMDB alias | all 10 are leading roles, including Someday or One Day (想見你, 95717) and 正港分局 |
| 郁方 | not an actor | no identity or works invented; handed to the fallback flow |

**Limits**:

- Chinese names depend on TMDB's alias field: 許光漢 is found because TMDB has his Chinese alias; actors without a Chinese alias cannot be found by their Chinese name.
- The data source returns at most 3 candidates per query, so namesakes beyond 3 are missed.
- People who are mainly directors or writers and only occasionally act are not found.
- TMDB has no "variety" genre, so variety shows not tagged as reality or talk may slip through.
- Derived web short series (such as Breaking Bad: Original Minisodes) are not an excluded type and appear in the list. In evaluation they are not counted as errors but are noted (`evaluation/queries.md` rule 8).
- Actor credits are queried from TMDB every time, which needs network access and A's key.

### 5.7 Limits of Multilingual Identification

- **Exact-name matching only**: nicknames (such as 老白, "Mr. White"), typos (such as "Braking Bad") and partial titles are not recognized and rely on the fallback flow in section 6. We do no partial matching so that "Dark" is not matched to every title containing "dark".
- **Series outside the list are not recognized**: they can only be reached through web search and the fallback flow. Each machine imported a different list; for example The Last of Us is in A's list but not in B's.
- **Taiwanese and Hong Kong titles often differ**: about 181 series have only a Hong Kong title and no Taiwanese one, so a Taiwanese title typed by the user may not be found.
- **No Simplified/Traditional conversion**: only 34 series (2.9%) have only a Simplified Chinese name, a low share, so conversion is not added for now; and where titles differ across the Strait (风骚律师 / 絕命律師 for Better Call Saul), conversion would not help anyway.
- **Japanese series still lack the most Taiwanese titles**: the remaining ones are mostly Super Sentai series and 1960s–70s morning dramas, for which no basis for a Taiwanese title could be found.

## 6. Fallback Flow and Site Tree (C, Stage 2)

> Compiled from C's `docs/fallback/report-sections.md` (written by C against main `86d1e67`) and `docs/fallback/broaden-scope.md` (#90); A approved quoting them directly. D unified the wording and removed the data-structure explanations that duplicate section 3.5.

### 6.1 Fallback Flow

Users may type a cross-language alias, a typo, a person's name or a vague plot, and searching the raw string alone may find nothing. The system designs the fallback as a **bounded state machine** rather than unlimited keyword expansion. `FallbackEngine` tries in order:

1. The original query
2. Verified aliases provided by B
3. Works of a confirmed actor
4. Related terms: the title plus "review / impressions" (心得／影評)
5. Searching again with titles suggested by AI
6. Broadening the scope (#88, see 6.3)

Each stage records the queries actually made, the numbers accepted and rejected, and why it stopped, so users and testers can trace how a result was produced.

**Checks applied to each candidate, in order**: URL, category and search scope → score threshold → series identity verification (A's `ResultVerifier`) → URL deduplication → only then does it count toward "enough results". `ScopeFilter` uses the title and snippet to drop obvious movie, animation, variety, reality, game and merchandise pages; when the clues are insufficient or contradictory the page is kept as unconfirmed, so a discussion post is not deleted just because its title omits the series name. A trusted domain or a high score on its own is not evidence of series identity. A normal series query stops early once it has enough results, saving later requests.

**Actor queries**: first search the top 3 confirmed works in B's ordering, then decide whether that is enough. Results first take the best page from each work in order, then fill the remaining slots by original score, so the first work's pages cannot crowd out the others. This is deliberate diversity, so the top scores are not necessarily in descending order.

### 6.2 Boundaries for AI

- AI is used only when the flow reaches the AI stage, the query has still not been identified as a series, and there are no confirmed actor works. An unavailable identification service does not mean "no such series".
- Each search asks AI for suggestions at most once, with at most 3 candidates. Candidates still go through searching, scope filtering and series verification; AI produces no URLs and does not decide the ranking.
- Verified candidates are shown separately as "maybe: ○○ (AI guess)" (可能是：○○（AI 推測）) and never mixed with formal results.
- A series existing does not mean the actor appeared in it, and guessing an existing series from an unknown term does not prove the user was looking for it. So empty results, ambiguity, service failures and guessed candidates must be interpreted separately; "something came back" must not be treated as passing on quality.

### 6.3 Broadening the Scope (#88, #90)

When no live-action series is found (no formal results and no verified AI candidate), the system searches once more with the original query plus "animation movie screen work" (動畫 電影 影視作品). `ScopeFilter` labels the results as animation, movie, variety, reality or other, and they go into the extended-results section, grouped by type in the interface (D's #91, not yet merged at the time of writing).

- Only one extra web search and no AI call; no hard-coded "nickname = series" table.
- No broadening when there is a single formal result below the threshold; ambiguity, service errors, timeouts and interruptions do not trigger it.
- Extended results have no score, series ID or cast information, are capped at 5 in the order received, and never enter formal results, ranking, related keywords, site ranking or evaluation.
- **Status**: C's code is merged (#90); wiring it into the web API is A's task (#89) and was not done at the time of writing. Whether it finds what the user wanted (for example "烏拉" from #88) awaits A's live test.

### 6.4 Call Limits

| Item | Setting |
| --- | --- |
| Searches shared by original query, aliases, actors, related terms and AI candidates | at most 6 per search |
| Broadening the scope | at most 1 more (7 in total) |
| Verified aliases / related terms | at most 1 / 2 by default, still within the shared cap |
| Actor works / AI candidates | at most 3 each; at most 1 AI suggestion call |
| Enough results / minimum score | after dedup, at least min(number the user asked for, 3) results scoring 45; if the user wants only 1, there is no need to collect 3 |
| Per-result verification | at most 300 per search; only the provider's first 50 results are checked per search |
| Overall time limit | 60 seconds by default |

Failed requests also use up the budget, and errors or timeouts are not retried automatically; when stopping, already verified results are kept and the reason is attached. With cache hits the actual number of HTTP requests may be lower; TMDB and AI requests are counted separately, and the site tree uses a separate budget (6.6).

**Computation cost**: let R be the total number of candidates examined across all search steps and N the number of candidates after merging. Deduplication and lookups are linear under the usual hashing assumptions; sorting the results gives a conservative bound of O(N log N), with space O(R + N). With 6 normal searches of 50 results each, R ≤ 300; broadening examines up to 50 more candidates, which are not series-verified and not counted as formal results. This bounds candidate processing and excludes network latency.

### 6.5 Site Ranking: the Site Tree (Stage 2)

**Pages vs. sites**: page ranking evaluates one search result on its own; site ranking takes that result's URL as a root and scores it together with nearby pages from the same site that can be fetched.

**Tree-building rules** (`SiteTreeBuilder`):

- Only the top 3 results of the final ranking become roots, with root URLs deduplicated; a duplicate or invalid root is not replaced by the 4th result.
- Page content and child links come through A's `PageSource` (Tavily Extract / Map); we do not crawl sites ourselves. Map returns "discovery" relations, which are not necessarily direct HTML parent–child links, so this is a bounded discovery tree, not the complete site.
- Child pages must have exactly the same host as the root (no other subdomains), and only HTTP(S) URLs without credentials are accepted.
- The root is depth 0 and the maximum depth is 2 (root, child, grandchild), with at most 20 pages per tree; pages whose content cannot be fetched still take a slot.

**Why BFS**: with only 20 pages allowed, BFS handles shallow levels before deep ones, so a depth-first walk cannot follow one path down, use up the budget early and miss other nearby pages. This is a reason to control exploration order, not a claim that nearer pages are always more relevant. A URL is recorded in a `HashSet` when it is enqueued, so cyclic or duplicate URLs are never queued again; a page found by several parents belongs to the parent that found it first, and each page is scored only once per tree.

**Page score**: uses stage 1's `KeywordFrequency` (section 4.2) directly rather than a separate implementation. Tree nodes have no snippet, so an empty snippet is passed to avoid weighting the body twice. A page whose content cannot be fetched scores 0 and is marked `contentAvailable=false` (shown in the interface as "content not retrieved", 內文未取得); a page with content but no keywords also scores 0 but has the flag set to true.

**Site score**: a post-order traversal finishes each subtree before adding it to its parent:

```text
S(v) = p(v) + 0.5 × Σ S(c), where c ranges over the children of v
```

The root, child and grandchild levels thus have weights 1, 0.5 and 0.25. For example, if the root, child and grandchild page scores are 10, 20 and 40, the child's subtree score is 20 + 0.5 × 40 = 40 and the root's site score is 10 + 0.5 × 40 = 30 (a worked example, not a measurement). Site scores can exceed 100 and are not percentages. Sites are finally sorted by site score from high to low, with ties keeping the original search order. The decay factor 0.5 is an explainable initial design that favours the root and nearby pages; it **has not been tuned by experiment** and does not guarantee to remove the advantage that large sites get from having many pages.

**Complexity**: let V be the number of nodes (at most 20) and E the number of links examined. The BFS queue and hash operations take O(V + E) time and O(V) space; the post-order sum handles each node once, O(V), with recursion at most 3 levels deep. The cost of scoring text and fetching pages is separate and cannot be treated as constant time.

### 6.6 On-Demand Triggering, Caching and Credits

- Normal searches do not build trees; building runs only when the user clicks "Site ranking" (`/api/site-ranking`). Results are cached for 300 seconds, and concurrent requests for the same query share one load.
- The page-content budget (`search.page.tavily.max-credits`) defaults to 60 credits per application start. Credits are reserved before sending; once the budget is used up no new requests are sent, and pages already fetched are kept.
- Credit rules after #82 (`docs/PAGE_SOURCE.md`):
  - Before sending, credits are reserved by the number of **valid, uncached** URLs (Extract: 1 credit per 5 URLs; Map: 1 credit per 10 pages of its page limit).
  - Only after a valid `usage.credits` is received is the reservation corrected to the official figure and any excess released; without a valid report (missing, malformed, HTTP failure, timeout) the estimate stands. This applies to both Extract and Map.
  - #82 added a batch Extract interface, but `SiteTreeBuilder` still calls `content()` page by page and **has not yet switched to batch tree building**.
  - The version C wrote against did not yet include this fix, so this report does not reuse C's reservation estimate table from that time (confirmed by C).
- Live test on 12/07 (`notes/stage-reports/2026-12-07-stage2-4-live.md`, before #82): one site ranking for Breaking Bad reserved 47 credits, the official report said 12, and it took 39.62 seconds; the second query hit the 60-credit cap halfway, and the third got no data at all. Repeating the same query hit the cache, returning in 2 ms without spending credits. The credits and latency after the #82 fix await A's re-test.

### 6.7 C's Verification Evidence

C's automated tests use `.example` fixture data and cover every fallback stage, rejection of AI candidates, errors and timeouts, request caps, actor diversity, three-level BFS, URL deduplication, the same-host rule, the 20-page / depth cut-offs, pages without content, post-order and decay calculations, the on-demand endpoint and caching. These tests show that the control flow and calculations match the design; they **do not show that relevance on real web pages is good enough**.

## 7. Related Keywords (B, Stage 4)

> Compiled from B's `docs/aliases/related-keywords.md` (#80, #93) and A's 12/07 live test; D unified the wording. After the 12/07 test, B revised the rules in #93 (12/11) based on the problems found; 7.1 describes the revised method.

### 7.1 Method

From the **top 8** results of the final ranking, find terms that several pages mention (`query/RelatedKeywordDeriver`):

1. **Input**: for each result, the full page text already fetched during the search, or the snippet if there is none; each URL counts as one page, and at most 20,000 characters are read per page. No extra Tavily call and no re-fetching.
2. **Normalization**: NFKC, lowercase.
3. **Tokenization** (no external service): English takes runs of letters of length 3 or more; Korean and Japanese katakana take contiguous runs (at least 2 characters); Chinese is split into 2- and 3-character n-grams; Japanese hiragana, mostly particles, is skipped.
4. **Counting (HashMap)**: for each term, record how many pages it appears on (`pageCount`) and its total count.
5. **Merging fragments**: adjacent 3-grams with the same page count and total count always occur together, so up to 6 characters they are merged into one term; longer runs are treated as layout or disclaimer text shared by pages and discarded. A 2-gram that only ever appears inside one 3-gram is replaced by that 3-gram; but a 3-gram containing a function character (for example 懷特的, "White's") does not replace the 2-gram inside it, so 懷特 ("White") is kept.
6. **Merging English names** (#93): two adjacent English words (separated only by a space or hyphen) that appear next to each other on every page where they occur, on at least 2 pages, are merged into one name, such as "lee jung jae". At most 4 words; two-letter words may only appear in the middle (jung ho yeon); words that also appear on their own are not merged.
7. **Exclusions**:
   - Stopwords (our own list): #93 added interface words seen in the live test (watch, english, cast, series, episodes, …), site and board names (ptt, bbs, easeries, imdb, netflix, …), common Chinese words (最後 "finally", 發現 "discover", 開始 "begin", …) and PTT post headers (author, title, time).
   - Chinese function words (#93): Chinese terms containing a function character (的, 了, 是, 在, 和, 人, …) are never listed. They are still counted and excluded only when the final terms are picked.
   - The query itself, the series' titles in every language (a Chinese n-gram is excluded if it is any part of a title, so searching 絕命毒師 never yields 毒師), and terms that appear on only 1 page.
8. **Top 8 (PriorityQueue)**: compare page count, total count, term length and first appearance in that order, so the same input always gives the same output.

The interface shows each term and its page count as a button; clicking it searches for that term (section 8).

### 7.2 Live Test (12/07, before the fix) and the #93 Fix

A ran a live Tavily test on 12/07 (`notes/stage-reports/2026-12-07-stage2-4-live.md`; main was at #80 then, so these are **results from before the #93 fix**):

| Query | Related keywords (term: pages) |
| --- | --- |
| Breaking Bad | crime 3, watch 3, jesse 3, cranston 3, english 3, drama 3, bryan 3, skyler 3 |
| 絕命毒師 | 他的 4, 最後 4, 人的 4, 發現 4, 小孩 4, 特的 3, 開始 3, 真的 3 |
| Squid Game | dong 5, korean 5, lee 5, hun 5, watch 5, jung 5, jae 5, drama 5 |
| Dark | german 4, mystery 4, cast 4, thriller 4, series 3, episodes 3, watch 3, baran 3 |

A's manual observations:

- **English is reasonable**: it finds characters (jesse, skyler), actors (bryan, cranston) and genres (crime, drama, german, mystery), but mixes in site interface words such as watch, english and cast.
- **Chinese is almost all noise**: the 8 terms for 絕命毒師 are n-gram fragments or common words ("his", "finally", "person's", "discover", "child", …); 特的 is a fragment cut out of 懷特的 ("White's").
- **Names are split into single words**: dong, lee, jung and jae come from Lee Jung-jae and Hwang Dong-hyuk being split apart.

B fixed these problems in #93:

| Problem | Fix |
| --- | --- |
| Chinese fragments (他的, 人的, 特的, 真的) | terms with a function character are excluded; 最後, 發現, 開始 added to stopwords |
| Interface words (watch, english, cast, series, episodes) | added to stopwords |
| Site and board names (ptt, bbs, easeries) | added to stopwords |
| Names split apart (lee, jung, jae) | adjacent English words that occur together on every page are merged into one name |

The fix was tested only with fake page text (fixtures modelled on the problems seen in the live test) and **has not been re-tested with live Tavily**; how the results look after the fix awaits A's re-test, and the table above must not be read as post-fix results.

### 7.3 Limits

- N-grams still produce meaningless fragments: fragments containing function characters are excluded, but cross-word fragments without one (such as 始發現) can still appear; removing them for good needs a Chinese segmentation dictionary, which we have not added.
- The function-character rule also excludes a few meaningful words, such as 家人 ("family") and 犯人 ("prisoner"), which contain 人, and 沒有 ("not have"), which contains 有.
- Name merging only checks "adjacent on every page": if part of a name also appears alone it is not merged, and two ordinary words that happen to be adjacent on every page (such as crime drama) become one term.
- PTT account names (such as those seen in the live test) cannot be listed as stopwords and may still appear.
- "Discard anything over 6 characters" is a rule of thumb and may drop genuinely shared long phrases.
- Only the top 8 pages are used, so reliability is low when there are few pages; "mentioned by several pages" does not mean a term is actually related to the series.
- The stopword list is our own small list containing only words seen in live tests; other pages may need more.

---

## 8. Web Interface and Mobile Version (Stages 5 and 6, D)

### 8.1 Interface Features

The front end is plain HTML, CSS and JavaScript in `src/main/resources/static/`, fetching data from APIs such as `/api/search` and `/api/site-ranking`.

| Feature | Description | PR |
| --- | --- | --- |
| Category tabs | All, discussion, series info, professional reviews, where to watch | existing, adjusted in #84 |
| Source labels | Every result shows its source, such as "Tavily web search · domain", "Brave web search · domain" or "manually checked Wikipedia link". Fixture domains (`.example`) are labelled "cannot open", and no clickable fake links are produced | #84 |
| Score details | When expanded, shows the four factor scores and the keyword counts in title / snippet / body | #84 |
| Ranks side by side | "Re-ranked #N" shown next to "Tavily original #M" | #84 |
| Related keywords | Buttons showing each term and how many pages it appears on; clicking searches for that term. The whole section is hidden when there are none | #84 |
| Site ranking | Loaded only after clicking "Site ranking"; shows site scores and every child page as an indented tree; pages whose content could not be fetched are marked "content not retrieved" | #84 |
| Extended results | Outside the formal results, a separate section "Extended results (outside our scope, not verified as a series)" | #84 |
| Extended-result groups | Grouped by type into animation, movie, variety, reality and other (type unconfirmed), each with a label and count; uses `mediaType` if present, otherwise `reason`, and "other" if neither is recognized | #91 (not yet merged at the time of writing) |
| Actors and "maybe" | Actor selection, AI candidates ("maybe") and formal results are shown separately | existing, adjusted in #84 |
| Three states | Loading (spinner, which does not spin if the user prefers reduced motion), error (server errors distinguished from connection failures, with a "retry" button), no results (explanation on a grey background) | #84 |

### 8.2 Keyboard and Accessibility

- Everything can be done with the keyboard alone: Tab to move, Enter to search, Enter / Space to switch categories, Enter to activate related keywords and site ranking.
- Status messages have `role="status"` and `aria-live="polite"`, so result counts and errors are read out by screen readers.
- After clicking a related keyword or choosing an actor, the page searches again and focus moves to the status message, so keyboard users do not have to start from the top of the page.
- While loading, the "Site ranking" button uses `aria-disabled` rather than `disabled`. With `disabled`, keyboard focus jumped back to the top of the page; with `aria-disabled` focus stays on the button, and the code prevents duplicate submissions.

### 8.3 Mobile Version (Stage 6)

**Method**:

- In the browser, set the viewport to 375px and 414px wide (common phone widths) and go through these queries: Breaking Bad, 絕命毒師, an actor name shared by several people (choosing one), actor names in Chinese and English, an AI "maybe" query, an out-of-scope query, and a very long query string.
- On every screen, a script compares `document.documentElement.scrollWidth` with `clientWidth`; only when they are equal is there no horizontal scrolling. We do **not** use `overflow-x: hidden` to hide overflow.
- Check that every clickable element is at least 44px high and wide, the common minimum size for tapping with a finger.

**Findings and fixes** (#72):

- A very long query string made the page wider (scrollWidth measured at 634px on a 375px screen), because long strings in the status message and result text did not wrap. After adding `overflow-wrap: anywhere`, the two values are equal.
- Category buttons, the home link, footer links and result titles had tap areas under 44px. For result titles we added padding and cancelled it out with negative margin, so the tap area grows while the surrounding text stays in place.

**Real-phone test** (12/07): an iPhone on the same network as the development computer, in offline fixture mode, went through: search Breaking Bad → switch category → expand score details → search a shared actor name and choose one → search a query that triggers "maybe". No screen moved when swiped sideways. Screenshots are attached in the comments of PR #72.

**Limits**: only one iPhone was tested. Android widths were tested only with the browser's emulation, not on a real device.

---

## 9. Evaluation

Every number in this section comes from [`evaluation/results.md`](../../evaluation/results.md) (runId `6d630a04…`).

### 9.1 Method

- **Query set** (`evaluation/queries.md`): 45 queries in eight categories — official English title (E), Chinese title (Z), Japanese or Korean title (J), title + "review / impressions" (R), plot description (P), out of scope (O), tricky queries (T) and actors (A), 5–6 queries each. Each query records the TMDB ID of the expected series and the basis for that judgment.
- **Run**: on 2026-12-12, A ran all 45 queries in order with C's `EvalRunner`, using `main` `97f4a07`, Tavily web search and `gemini-3.5-flash-lite`, and saved every full response.
- **Manual annotation**: D judged, query by query, whether each of the top 5 formal results is relevant, whether each AI candidate title is correct, and whether each actor's series list contains the reference series. No judgment was filled in by a program or by AI (query-set rule 9). A web page is "relevant" if it is mainly about that series (introductions, discussion, reviews, platforms and news all count); passing mentions, dictionaries and other things with the same name do not.
- **Scoring**: `EvalRunner` computes the metrics from the annotations. Precision@5 always divides by 5, even with fewer than 5 results; an empty formal result counts as 0. The 5 out-of-scope queries and A05 are excluded from the positive denominator by the query-set rules, and T01, T02, T04 and T05 were excluded before annotation as recommended in `EVAL_RUNNER.md`, leaving 35 queries. AI candidates and actor series lists are scored separately and never mixed into the formal web-page scores.

### 9.2 Results

All 45 queries returned a valid response; 0 failed.

| Metric | Result | Numerator / denominator |
| --- | ---: | --- |
| Precision@5 | **44.0%** | mean over 35 queries |
| Hit@5 | **48.6%** | 17 / 35 queries |
| Precision@5, queries with formal results only | 73.3% | mean over 21 queries |
| Zero-formal-result rate | 53.3% | 24 / 45 queries |
| Neither formal results nor AI candidates | 22.2% | 10 / 45 queries |
| AI candidate accuracy | 100% | 14 / 14 candidates |
| Actor series-list hit rate | 100% | 4 / 4 queries |
| Mean latency | 4.13 s | 45 queries; 2.37 s with formal results, 5.93 s via AI fallback |

| Category | P@5 | Hit@5 | AI candidates correct |
| --- | ---: | ---: | ---: |
| English title (E) | 76.7% | 5 / 6 | — |
| Chinese title (Z) | 83.3% | 5 / 6 | — |
| Japanese / Korean title (J) | 56.7% | 4 / 6 | — |
| Title + review (R) | 0% | 0 / 6 | 6 / 6 |
| Plot description (P) | 0% | 0 / 6 | 6 / 6 |
| Actor (A01–A04) | 60.0% | 3 / 4 | — |

The out-of-scope queries O01–O05 and the negative queries T05 and A05 returned no formal results at all; the movie, animation and variety pages for the O category appeared only in the unscored extended-results list.

### 9.3 Interpretation

- **When the title is recognized and is not a common word, result quality is high.** For 11 E / Z / J queries all 5 results were relevant. The overall 44.0% is pulled down by two categories with empty formal results: none of the 12 R and P queries had formal results and AI supplied candidates instead, all 12 of which were correct titles.
- **Adding words such as 心得 ("impressions") or "review" to a title leaves the formal search with no verified results.** This is the clearest problem in this run. The AI candidate titles were all correct, but the interface message said "this query is not related to live-action series", which is wrong.
- **Titles that are common words remain a weakness.** Dark (E03, Z03, J03) was identified as the right series every time, but all 15 formal results were dictionary pages or pages about other uses of the word; the AI candidate Dark for R04 and P03 was correct, but the pages under it were the same dictionary pages. The same problem appears in A01 (ordinary uses of the phrase "Your Honor") and J05 (a mobile game with the same name).
- **With same-name series the system stops and asks.** J02 found two series titled 기묘한 이야기 — the 2016 American one and the 1990 Japanese one — and asked the user for a year instead of choosing; because it is in the denominator it scores 0.

### 9.4 What We Did Not Do

- Only one run, with Tavily only; we did not compare Tavily with Brave.
- Only D annotated; no second annotator cross-checked.
- Each category has only 5–6 queries, so differences between categories are observations, not statistical conclusions.

---

## 10. External Services, Cost and Compliance

### 10.1 Services and Their Roles

| Service | Use | What it does not do |
| --- | --- | --- |
| Tavily Search | Main web search (default `search.web.provider=tavily-live`); whole-page mode also returns body text for computing K | Tavily's answer and score are not used; body text is used in memory only for scoring, never stored or indexed |
| Tavily Extract / Map | Page content and child links for the site tree (only when "Site ranking" is clicked) | No crawling |
| Brave Search | Backup web search (switched by setting) | — |
| TMDB | Series identification, actor credits, popular-series and title import | Not used as a search API for PTT / Dcard |
| Gemini | Candidate titles when the normal search finds nothing | Produces no URLs and does not decide the ranking; candidates must be searched again and verified |

### 10.2 Compliance Principles (`docs/SOURCE_POLICY.md`)

- **No crawling of PTT or Dcard**: direct access to PTT returns 403 and we have no authorization for full-text extraction or indexing, so we do not bypass it or crawl. Dcard's terms of use do not permit bulk extraction. Content from both sites appears only through search API results.
- Tavily search uses `include_domains=ptt.cc,dcard.tw` in prefer mode: this means "prefer", not "only", and does not mean coverage is sufficient.
- Keys live only in environment variables on A's computer and are never written into code, logs or responses; other members always develop with fixtures (`*-fixture`), whose URLs use the reserved `.example` domain and are labelled "cannot open" in the interface.
- Following TMDB's non-commercial terms, the footer shows the TMDB logo and the statement "This product uses the TMDB API but is not endorsed or certified by TMDB."; the licence field of the popular-series database notes "expires within six months".

### 10.3 Budget and Limits

The group's API budget is NT$300–1,000 (specification Q7). Tavily is used on its free plan, 1,000 credits per month; official pricing is 1 credit per basic Search, 1 credit per 5 successful URLs for basic Extract, and 1 credit per 10 successful pages for Map (`docs/DEMO_STAGES.md`, checked 2026-12-03).

| Limit | Default (`application.properties`) |
| --- | --- |
| Tavily searches (per application start) | 30 (`search.web.tavily.max-calls`) |
| Brave searches (per application start) | 30 |
| AI calls (per application start) | 10 (`ai.max-calls`) |
| Page content Extract / Map (per application start) | 60 credits (`search.page.tavily.max-credits`) |
| Logical searches per search | 6, plus 1 for broadening (section 6.4) |
| Cache | 300 seconds; searching again or switching categories sends no request |

### 10.4 Recorded Usage

| Date | Test | Usage | Source |
| --- | --- | --- | --- |
| 12/03 | 10 queries with whole-page mode on vs. off, + 26 queries from the query set | The 10-query comparison in the ON run used 19 Tavily searches, 3 AI calls and 6 TMDB calls | `notes/stage-reports/2026-12-03-tavily-raw-content-live.md` |
| 12/07 | 8 related-keyword queries + 4 site rankings | 16 Tavily searches; page content reserved 60, officially reported 16 credits; 2 AI calls | `notes/stage-reports/2026-12-07-stage2-4-live.md` |

Normal search latency on 12/07: Breaking Bad 3.23 s, 絕命毒師 2.23 s, Squid Game 2.10 s, Dark 1.87 s; 怪奇物語 心得 ("Stranger Things impressions"), which needed the AI fallback, 13.03 s. These are single measurements, not averages. The 45-query evaluation in section 9 is the reference for latency and quality.

## 11. Limits and Future Work

### 11.1 Ranking

- The four factor weights (45 / 30 / 15 / 10), the constants of the K formula (0.75, saturation 20) and the site tree's decay of 0.5 are **initial designs that have not been tuned by experiment**.
- Local data has no trustworthy source or date, so S and F are 0.
- The original rank is a position within each query term's response, not a single global ranking; the provider's results change over time, so live tests at different times are not directly comparable.

### 11.2 Search and Verification

- In the 12/07 live test some irrelevant pages still passed verification; for example, the 2nd result for "Bryan Cranston" was a PTT lyrics board and the 2nd result for "Dark" a 2007 metal band board (same report as section 7.2).
- Same-name verification works but is conservative: for "Your Honor (2020 US)", 10 pages were left unconfirmed because the name is shared and the pages give no year, leaving only 3 formal results.
- The effect of broadening the scope still awaits a live test (section 6.3).

### 11.3 Multilingual Titles and Actors

- Coverage of Japanese and Korean titles is lower (about 50% and 64%), and of Taiwanese titles about 70% (section 5.4, B's machine); the agreement rate compares only 16 well-known series.
- No Simplified/Traditional conversion: only 34 series (2.9%) have only a Simplified Chinese name, and B recommends not adding it for now.
- Only exact names are matched, so nicknames, typos and series outside the list are not recognized; about 181 series have only a Hong Kong title (section 5.7).
- Limits of actor search are in section 5.6 (Chinese names depend on TMDB aliases, namesakes beyond 3 are missed, variety shows may slip through, derived short series are listed).
- The formal demo machine holds 1,175 series; per-language coverage keeps the figures from the 1,168 series on B's machine and was not recomputed on the 1,175.

### 11.4 Related Keywords and Site Ranking

- Related keywords: #93 excludes Chinese function-word fragments, interface words and site names and merges names, but has not been live-tested since the fix; cross-word fragments without function words may still appear, and removing them for good needs dictionary-based segmentation (sections 7.2 and 7.3).
- Site ranking is expensive: in the 12/07 test, 60 credits covered only about 1.3 queries; #82 now corrects to the official usage, and its effect awaits a re-test (section 6.6).
- The site tree is a bounded discovery tree (depth 2, 20 pages per tree), not the complete site.

### 11.5 Evaluation and Testing

- All automated tests use fixtures; they show that the control flow and calculations are correct, not the quality of real searches.
- Only A ran the live services, and the 45 queries were run only once; only D annotated (section 9.4).
- Titles with 心得 or "review" added get no formal results, and the formal results for a common-word title (Dark) are all irrelevant (section 9.3).
- Only one real phone, an iPhone, was tested (section 8.3).

### 11.6 Future Work

- Dictionary-based Chinese segmentation, to improve Chinese tokenization in related keywords and the inverted index.
- Tune the ranking weights using the evaluation results.
- Fill in Japanese and Korean titles, and evaluate Simplified/Traditional conversion.
- With proper authorization, run a larger experiment on PTT and Dcard coverage (`docs/SOURCE_POLICY.md` already designs a 20-query experiment, not yet run).

---

## 12. Division of Work and Disclosure of AI Tools

> Compiled from the division of work in section 1 of `CONTRIBUTING.md` and the PR history on GitHub (counted up to 2026-12-15). Each member should confirm their own row. Student IDs are not put in the public repo; they go on the cover of the submitted version.

### 12.1 Division of Work

| Code | Member | GitHub | Responsibilities | PRs (from #12) |
| --- | --- | --- | --- | --- |
| A | 劉芊禕 (Allison) | jl09dev | Integration and merging, external services (Tavily, Brave, Gemini, TMDB), sole key holder, stage 1 whole-page keyword score, live-service testing | 30, all merged |
| B | 廖佩炘 | liaopeixin0826 | Multilingual alias import and coverage, finding series by actor, stage 4 related keywords | 24, all merged |
| C | 黃允樂 | YunLeHuang-111 | Fallback flow and AI candidate verification, stage 2 site tree, EvalRunner, retro-TV interface | 13, 11 merged |
| D | 黃呈妍 | kyria1106 | 45-query set and manual annotation, interface improvements, stage 6 mobile version, report, diagrams, slides and demo script | 12, 9 merged, 3 under review |

The early PRs (#1–#11) were prototypes made before the four-way division of work; #1 was merged and the rest closed, so they are not in the table.

### 12.2 AI Tools

From the "AI tools used" field of each PR description:

| Code | Tools | Use (summarized from the PR descriptions) |
| --- | --- | --- |
| A | Codex, Claude Code | Implementation, offline tests, checking official documentation, preparing PRs; live-service tests and key setup done by A personally |
| B | Claude Code | Code, tests, documentation and PR descriptions; looking up title sources on Wikidata / Wikipedia; numbers obtained by B running locally, sources checked by B |
| C | Codex | Code, offline tests, documentation, report sections, interface design implementation |
| D | ChatGPT (#71, #72), Claude Code (from #84) | Organizing the query set, mobile CSS, front-end code and browser measurements, drafts of the report and diagrams; report content checked item by item against the code and source documents |

Some PRs leave the AI-tools field empty or lack it (21 of A's, 6 of B's); the table includes only what was filled in.

### 12.3 Boundaries on AI Use

- **AI does not decide ranking or search results**: AI (Gemini) only suggests candidate titles in the fallback flow, and candidates must then be verified through TMDB and web search (section 6.2); formal results are ranked entirely by the four-factor formula.
- **AI does not fill in the human judgments for evaluation**: relevance, AI-candidate correctness and actor hits for all 45 queries were annotated by D by hand (section 9.1); C noted in #78 that AI did not annotate relevance for the actual 45 queries.
- **Keys are never given to AI tools**: keys exist only on A's computer, and `CONTRIBUTING.md` forbids pasting keys or `.sqlite` files into AI conversations.
- Every number in the report cites its source (a file in the repo or a PR), and text drafted with AI is checked by the member responsible.

---

## Sections Still Pending

| Section | Content | Waiting on |
| --- | --- | --- |
| 12 | Division of work and AI-tool disclosure | each member confirming their row |
| 7.2 | Live re-test of related keywords after the #93 fix | A re-running the live test |
