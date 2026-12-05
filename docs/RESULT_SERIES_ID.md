# 搜尋結果的 seriesId（Issue #77）

- API 位置是 `results[].result.seriesId` 與 `aiCandidates[].results[].result.seriesId`，型別為 nullable Long。舊 9／13 參數 SearchResult 建構子仍保留並預設 null；JSON 保留 null 欄位。
- 原始搜尋供應商資料、沒有通過作品驗證的頁面、自寫 LOCAL_DEMO 內容沒有可靠 TMDB 身分時維持 null；不以標題、URL、排名分數、查詢字或題庫補猜。
- ResultVerifier 的 PASS 判定一併攜帶當次已綁定 ID；boolean 驗證接口仍相容 C。A 在同一個搜尋 session 記錄每筆原始結果實際通過的身分，再複製到正式／AI 候選的已驗證網頁；不為此增加 TMDB 請求，也不修改共享的搜尋快取物件。
- 同名作品沿用已選定的 TV ID 與既有嚴格驗證；PENDING／REJECT 不給 ID。同一筆結果若通過多個互相衝突的身分，保守回 null。只有 AI 建議文字而尚未取得驗證網頁，不代表已有作品 ID。
- SQLite 文件使用既有 document.series_id 外鍵連回 series.external_id 中的 `tmdb:tv:<id>`；內部自訂 ID 不直接當 TMDB ID。Curated 另外使用原有 `curated-tmdb-identities.json` 人工核對對照；不是依文章 URL 或題名推算。
- B 的 PopularSearchProvider 有既有結果複製步驟；本分支不改 B。A 在熱門集合的 API 接線用已載入資料庫的「文件 URL＋標題＋內文」完整記錄與外鍵身分恢復 ID；這是資料關聯查找，不解析 URL 的 ID。多個資料記錄身分衝突時留 null。
- 複製保留 raw-content 計數、原始名次、來源、分類與既有分數；分類、Top-K、URL 去重與快照沿用既有規則。Fixture 模式的 ID 為明確標示的合成測試身分，不是真實 TMDB 記錄。

離線測試涵蓋：原始資料與未驗證候選 null、PASS 正確 ID、同名選擇與快照、衝突保守留空、SQLite 內部 ID／外部 ID 區分、curated 人工映射、popular 本地無網頁來源、AI 已驗證候選、舊建構子與 JSON 相容性。沒有修改 B／C／D，沒有真實服務呼叫。使用 Codex 完成 A 的接線、模型、測試與文件。

開工基準 clean verify：739 個測試；完成後 clean verify：751 個測試，0 failures／errors／skipped、BUILD SUCCESS。真實服務呼叫 0 次。
