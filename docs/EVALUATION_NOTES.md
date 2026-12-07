# 延伸結果與評估（A 的整合規格）

`outOfScope` 是「不在收錄範圍、未經作品驗證」的獨立清單，不屬於正式 `results`，沒有 score 或 seriesId，不得計入 Top-K、Precision@5、命中率、分母或相關性評分；`relatedKeywords` 與網站排名也只接收原有正式結果。它不是用來補滿五筆、提高評估分數的資料。既有 [EvalRunner 說明](../evaluation/EVAL_RUNNER.md) 與題庫不修改，評估仍依既有正式結果與人工標註規則。

A 的分支僅更新 API 與規格，不修改 C 的 fallback/、sitetree/、評估程式，或 D 的前端。延伸區塊使用 C 公開 ScopeFilter 的原因及 A 已發生的驗證失敗，不新增外部搜尋。使用者可用 tavily-fixture 查 `[假資料] 動畫查詢`、`[假資料] 電影查詢` 做離線串接；不把假資料當正式品質評估。

本分支基於 main 8638022，開工基準 767 個測試；完成後 clean verify：776 個測試，0 failures／errors／skipped、BUILD SUCCESS。使用 Codex 完成 A 的 API、接線、規格與離線測試；真實服務呼叫 0 次。
