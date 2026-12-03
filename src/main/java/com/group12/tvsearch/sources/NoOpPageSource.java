package com.group12.tvsearch.sources;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public final class NoOpPageSource implements PageSource {
    public Optional<PageContent> content(String url) { return Optional.empty(); }
    public List<String> childLinks(String rootUrl, int limit) { return List.of(); }
    public Status status() { return new Status(0, 0, 0, BigDecimal.ZERO, 0, "網頁內容來源未啟用（search.page.provider=none）。"); }
}
