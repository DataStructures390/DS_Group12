package com.group12.tvsearch.sources;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** Page access only; constructing/injecting this interface never fetches a page. */
public interface PageSource {
    /** 整頁文字；取不到回傳 Optional.empty()，不丟例外。 */
    Optional<PageContent> content(String url);
    /** 成功取得的頁面，以來源回傳的標準網址為 key；預設逐頁讀取，既有實作相容。 */
    default java.util.Map<String,PageContent> contents(List<String> urls) {
        var pages=new java.util.LinkedHashMap<String,PageContent>();
        if(urls!=null) for(String url:new java.util.LinkedHashSet<>(urls)) content(url).ifPresent(p -> pages.put(p.url(),p));
        return java.util.Collections.unmodifiableMap(pages);
    }
    /** 單層發現、同網域的子網址，最多 limit 個；取不到回傳空清單。 */
    List<String> childLinks(String rootUrl, int limit);
    /** Process-wide diagnostics, not per-query counters. Never contains provider bodies or keys. */
    default Status status() { return new Status(0, 0, 0, BigDecimal.ZERO, 0, null); }
    record Status(int requests, int reservedCredits, int maxCredits, BigDecimal reportedCredits,
                  int usageReports, String problem) {}
}
