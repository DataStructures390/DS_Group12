package com.group12.tvsearch.sources;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** Page access only; constructing/injecting this interface never fetches a page. */
public interface PageSource {
    /** 整頁文字；取不到回傳 Optional.empty()，不丟例外。 */
    Optional<PageContent> content(String url);
    /** 單層發現、同網域的子網址，最多 limit 個；取不到回傳空清單。 */
    List<String> childLinks(String rootUrl, int limit);
    /** Process-wide diagnostics, not per-query counters. Never contains provider bodies or keys. */
    default Status status() { return new Status(0, 0, 0, BigDecimal.ZERO, 0, null); }
    record Status(int requests, int reservedCredits, int maxCredits, BigDecimal reportedCredits,
                  int usageReports, String problem) {}
}
