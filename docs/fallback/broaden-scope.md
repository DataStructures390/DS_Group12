# 最後補救階段：擴大範圍（#88）

2026-12-10，基底 main cb26aa3。依 [A 的新決策 #88](https://github.com/DataStructures390/DS_Group12/issues/88)，
真人影集搜尋失敗後，最多再搜尋一次其他影視類型；結果僅供獨立延伸區，不增加正式命中或評估分數。

## C 的實作與使用條件

- 新增 Stage.BROADEN_SCOPE，放在普通補救階段最後、DONE 前。
- 必須沒有正式結果、也沒有已驗證 AI 候選。只有普通 NO_RESULTS，或「普通搜尋額度用完」的 LIMIT_REACHED 才可進入。
  即使正式結果只有一筆、未達三筆門檻，也不擴大。歧義、辨識不可用、驗證額度耗盡、服務錯誤、逾時與中斷不觸發。
- 使用正規化原查詢加「 動畫 電影 影視作品」，是 #88 允許的類型詞方案；不硬編「烏拉＝吉伊卡哇」，
  不生成候選作品／網址，也不再呼叫 AI。實際效果待 A 真實服務實測，不能以假資料證明能理解暱稱。
- 額外 WebSearchClient callback 最多一次、前50筆候選；普通最多6次的額度不提高，網站整合後保守總量最多7次。
  Outcome.searchCalls 是邏輯總量（含額外一次）；broadenSearchCalls 單獨為0／1。實際 HTTP 與程序額度仍由 A 的 adapter 記錄／限制。
- 查詢加詞超過300字或該詞已搜尋過時跳過，不截斷原查詢。沿用原本單次及總期限，沒有另給60秒或重試。
- 額外來源失敗／逾時會回傳對應錯誤並記錄 trace；普通額度用完的原 LIMIT_REACHED 不因找到延伸頁面改成 RESULTS。

## 延伸結果的整理

BroadenScope 依 ScopeFilter.evaluate 的公開理由標示 ANIMATION（動畫）、MOVIE（電影）、VARIETY（綜藝）、
REALITY（實境）、OTHER（其他）。標題／摘要線索不足或互相矛盾時，只標其他，不假裝確認作品或媒體身分。
明確遊戲／商品、空標題、非HTTP(S)、帶帳密或無效網址不列入；本地 /demo/documents 路徑亦不算外部延伸網頁。

依來源取得順序、canonical URL 去重，最多5筆且不超過使用者limit；不按分數排序，也不以高分推定驗證通過。
相同 URL 後來出現明確類型時可更新原位置的 OTHER 標示，不另增加一筆。
Extension 只有 title、url、snippet、mediaType、source，notice 為「不在收錄範圍、未經作品驗證」。
不保留 SearchResult 中的 score、seriesId、內文或參演狀態；不呼叫作品驗證 port，不送入正式結果／AI候選。
trace.verifiedResults 固定0，整理筆數寫在訊息，不能當成驗證成功筆數。沒有延伸頁時保留原本的無結果建議。

## A 的接線（shared-change #89）

目前 A 的模型／整合由 A 負責，詳 [#89](https://github.com/DataStructures390/DS_Group12/issues/89)。
C 保留 FallbackPorts 原7參數與 Outcome 原9參數建構子相容；舊接線不會自動發出額外請求。
A 審過後啟用方式：

```java
var ports = new FallbackPorts(search, aliases, recognition, actors, verify, participation, ai)
        .withBroadenSearch(unrestrictedWebSearchAdapter);
var outcome = new FallbackEngine(policy, ports).search(request);
var extra = outcome.extensions();
```

新 adapter 應直接取合法搜尋來源的原始候選，不先套真人影集過濾、分數或作品驗證；
沿用 searchOutcome 的失敗傳遞、快取、程序 CallBudget 與實際請求計數，不另開無上限 client。
回傳的真人影集不足提示與延伸結果仍須誠實區分，A 不應把 Extension 重新包成有已驗證身分的正式網頁。

請 A 將 extensions 與既有 OutOfScopeCollector 的清單依 canonical URL 合併、最多5筆，並排除正式／AI已驗證URL。
建議新增擴大結果優先，避免先前的一般文字頁佔滿清單。A 的 outOfScope 需接上 mediaType（可用 enum 或 label()），
D 再分組呈現；不直接把 C 的 record 當新增公開 API 契約。相關詞、網站排名與 EvalRunner 不讀延伸區，#83 評估排除規則不變。
PROJECT_SPEC 中「只用已取得頁面、不增加請求」是舊 #83 行為；此次獨立額外一次依 #88 新決策，請 A 更新共用規格。

## 離線驗證與限制

BroadenScopeTest 使用 .example 與假 callback，涵蓋：階段順序、6＋1與較低額度、不增加AI、正式／AI有結果時跳過、
動畫／電影／綜藝／實境／其他分類、摘要判定、危險URL／遊戲商品排除、去重與上限、無分數／ID、不可變輸出、
空結果、長查詢／重複查詢、服務錯誤／逾時／中斷、驗證額度及並行隔離。既有接線行為保持相容。

本 PR 僅 C 的 fallback 程式、同目錄測試與 docs/fallback；沒有修改 A/B/D 程式、正式提示或金鑰設定。
網站公開API與介面目前仍需 A／D 完成 #89 接線，不能宣稱主網站已啟用此階段；真實品質與額度由 A 後續驗收。
