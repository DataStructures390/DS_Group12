# SQLite ER 圖（依實際程式）

依 `main` `b7ba9c7`（2026-12-12）的資料表定義繪製，沒有畫程式裡不存在的表或欄位。

- 核心三張表：`src/main/resources/db/V1__metadata.sql`，由 `sources/SqliteMetadataRepository` 在資料庫 `PRAGMA user_version` 為 0 時建立，之後設為 1。
- TMDB 熱門影集匯入用的表：`sources/PopularCatalogStore`（匯入進度、候選、基本資料）與 `sources/PopularTranslationStore`（各語言譯名）在需要時建立（`CREATE TABLE IF NOT EXISTS`）。
- 只有使用熱門影集資料庫（`search.collection=popular`）時才會有第二組表；人工核對的三部影集（curated）只用核心三張表。

## 1. 核心：影集、別名、文件

```mermaid
erDiagram
    series ||--o{ series_alias : "有多個名稱"
    series ||--o{ document : "有多篇文件"

    series {
        INTEGER id PK "大於 0；熱門資料庫中等於 TMDB TV ID"
        TEXT original_title "不可空白"
        TEXT origin_country
        TEXT external_id UK "可為空"
        TEXT scope "只能是 LIVE_ACTION_SCRIPTED"
    }
    series_alias {
        INTEGER series_id PK,FK "刪除影集時一併刪除"
        TEXT locale PK "語言，例如 zh-Hant、ja、ko"
        TEXT normalized_title PK "正規化後的名稱，用來查詢"
        TEXT title "原本的寫法"
        INTEGER verified "0 或 1"
        TEXT evidence "verified 為 1 時不可空白"
    }
    document {
        TEXT id PK
        INTEGER series_id FK "刪除影集時一併刪除"
        TEXT url UK
        TEXT title
        TEXT body
        TEXT category "四種分類之一"
        TEXT provenance "來源，不可空白"
        TEXT license "授權，不可空白"
    }
```

| 設計 | 作用 |
| --- | --- |
| `series.scope` 的 CHECK 只允許 `LIVE_ACTION_SCRIPTED` | 從資料庫層就擋掉電影、動畫等範圍外作品（規格 Q1） |
| `series_alias` 主鍵 (series_id, locale, normalized_title) | 同一部影集、同一語言不會重複存同一個名稱；不同影集可以有相同名稱，所以同名作品不會被資料庫強制合併，由程式判斷為「需要選擇」 |
| 索引 `alias_lookup (normalized_title, verified)` | 用名稱查影集時不必掃整張表 |
| `evidence` 的 CHECK | 標為已驗證的別名一定要附來源，避免沒有依據的譯名 |
| `document.url` UNIQUE、索引 `document_series` | 同一網址只存一次；依影集找文件時用索引 |
| `document.category` 的 CHECK | 只允許網友討論、影集資訊、專業影評、觀看平台四種，與介面的分類頁籤一致 |
| `ON DELETE CASCADE` | 刪除影集時，它的別名與文件一起刪除，不留下孤兒資料 |

**注意**：倒排索引不存在 SQLite 裡。程式啟動時從這幾張表讀出資料，在記憶體中建 `HashMap` 倒排索引（`indexing/MetadataSearchIndex`，見[類別圖](class-diagram.md)）。

## 2. TMDB 熱門影集匯入

```mermaid
erDiagram
    series ||--o| tmdb_basic : "基本資料"
    series ||--o{ tmdb_title : "TMDB 譯名"
    series ||--o| tmdb_title_progress : "譯名抓取進度"
    tmdb_country_state ||--o{ tmdb_country_candidate : "該國候選"

    series {
        INTEGER id PK
    }
    tmdb_basic {
        INTEGER series_id PK,FK
        TEXT display_title
        TEXT original_language
        TEXT first_air_date
        TEXT fetched_at
    }
    tmdb_title {
        INTEGER series_id PK,FK
        TEXT source PK "TMDB_TRANSLATION 或 TMDB_ALTERNATIVE"
        TEXT language PK
        TEXT region PK
        TEXT normalized_title PK
        TEXT title
        TEXT type
        TEXT fetched_at
    }
    tmdb_title_progress {
        INTEGER series_id PK,FK
        TEXT status "DONE 或 FAILED"
        TEXT reason
        TEXT updated_at
    }
    tmdb_import_state {
        INTEGER id PK "固定為 1，只有一列"
        INTEGER version
        INTEGER target
        INTEGER next_page
        INTEGER total_pages
        INTEGER requests
        TEXT created_at
    }
    tmdb_candidate {
        INTEGER id PK "TMDB TV ID"
        INTEGER ordinal UK
        TEXT status "PENDING、ACCEPTED、REJECTED"
    }
    tmdb_country_state {
        TEXT country PK "兩碼國家代碼"
        INTEGER target
        INTEGER max_pages
        INTEGER next_page
        INTEGER total_pages
    }
    tmdb_country_candidate {
        TEXT country PK,FK
        INTEGER id PK "TMDB TV ID"
        INTEGER ordinal "與 country 組成 UNIQUE"
        TEXT status "PENDING、ACCEPTED、LISTED、REJECTED、SKIPPED"
    }
```

| 表 | 作用 |
| --- | --- |
| `tmdb_import_state`、`tmdb_candidate` | 全球熱門清單的匯入進度與每個候選的狀態；中斷後可以從 `next_page` 接著做，請求次數記在 `requests` |
| `tmdb_country_state`、`tmdb_country_candidate` | 各國熱門清單的補抓進度（同一部影集在不同國家清單可各有一列） |
| `tmdb_basic` | 通過篩選、存進 `series` 的影集的 TMDB 顯示名稱、原始語言、首播日 |
| `tmdb_title`、`tmdb_title_progress` | 各語言、各地區的 TMDB 譯名與別名，以及每部影集是否已抓取完成 |

`tmdb_candidate`、`tmdb_country_candidate` 的 `id` 是 TMDB TV ID，但沒有設外鍵到 `series`：候選還沒被接受時，`series` 裡沒有這一列。
