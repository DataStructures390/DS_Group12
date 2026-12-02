package com.group12.tvsearch.sources;

import com.group12.tvsearch.ai.CallBudget;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

/**
 * Live Brave Web Search transport: GET /res/v1/web/search with X-Subscription-Token.
 * One HTTP request per call, no pagination and no retry. 401/403/429/other errors and timeouts
 * become a BraveSearchException with an honest message. The key is never logged or echoed.
 */
public final class BraveHttpTransport implements BraveTransport {
    public static final URI DEFAULT_ENDPOINT = URI.create("https://api.search.brave.com/res/v1/web/search");
    /** Brave documents a 600-character, 75-word maximum for q. */
    static final int MAX_QUERY_CHARS = 600;
    static final int MAX_BODY_CHARS = 2_000_000;
    private final HttpClient http;
    private final URI endpoint;
    private final String apiKey;
    private final Duration timeout;
    private final CallBudget budget;

    public BraveHttpTransport(HttpClient http, URI endpoint, String apiKey, Duration timeout, CallBudget budget) {
        this.http = http;
        this.endpoint = endpoint;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.timeout = timeout;
        this.budget = budget;
    }

    public static BraveHttpTransport create(String apiKey, Duration timeout, CallBudget budget) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NEVER).build();
        return new BraveHttpTransport(http, DEFAULT_ENDPOINT, apiKey, timeout, budget);
    }

    /** A usable key is present: non-empty and only visible ASCII, so it is safe as a header value. */
    public boolean configured() {
        return !apiKey.isEmpty() && apiKey.chars().allMatch(c -> c > 0x20 && c < 0x7f);
    }

    public CallBudget budget() {
        return budget;
    }

    @Override
    public Optional<String> fetch(String normalizedQuery, int count) {
        return fetchMeasured(normalizedQuery, count, ignored -> {});
    }

    Optional<String> fetchMeasured(String normalizedQuery, int count, java.util.function.IntConsumer onRequest) {
        if (!configured()) {
            throw new BraveSearchException("尚未設定 Brave 金鑰（BRAVE_SEARCH_API_KEY），網頁搜尋未連接。");
        }
        if (normalizedQuery == null || normalizedQuery.isBlank()) return Optional.empty();
        if (normalizedQuery.length() > MAX_QUERY_CHARS) {
            throw new BraveSearchException("查詢超過 Brave 的 600 字上限，沒有送出網頁搜尋。");
        }
        if (!budget.tryAcquire()) {
            throw new BraveSearchException("網頁搜尋額度已用完；本次啟動的 Brave 查詢次數已達上限（" + budget.limit()
                + " 次），網頁搜尋已停用；重新啟動程式後重置。");
        }
        int bounded = Math.max(1, Math.min(BraveWebSearchClient.MAX_COUNT, count));
        // URLEncoder produces form encoding; use %20 for spaces in a URI query string.
        String q = URLEncoder.encode(normalizedQuery, StandardCharsets.UTF_8).replace("+", "%20");
        URI uri = URI.create(endpoint + "?q=" + q + "&count=" + bounded);
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(timeout)
            .header("Accept", "application/json")
            .header("X-Subscription-Token", apiKey)
            .GET().build();
        HttpResponse<String> response;
        try {
            onRequest.accept(1);
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new BraveSearchException("Brave 網頁搜尋逾時或連線失敗，這次沒有重試。");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BraveSearchException("Brave 網頁搜尋被中斷。");
        }
        int status = response.statusCode();
        if (status == 401 || status == 403) throw new BraveSearchException("Brave 金鑰未通過驗證，請檢查伺服器設定。");
        if (status == 429) throw new BraveSearchException("Brave 回應請求過多（429），請稍後再試；系統不會自動重試。");
        if (status != 200) throw new BraveSearchException("Brave 網頁搜尋暫時無法使用（HTTP " + status + "）。");
        String body = response.body();
        if (body == null || body.length() > MAX_BODY_CHARS) {
            throw new BraveSearchException("Brave 回應格式異常，已略過這次網頁搜尋。");
        }
        return Optional.of(body);
    }
}
