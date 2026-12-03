package com.group12.tvsearch.sources;

import com.group12.tvsearch.ai.CallBudget;
import java.io.IOException;
import java.net.URI;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

/**
 * Tavily Search: POST /search with Bearer authentication; basic depth only.
 * One HTTP request per call, no pagination and no retry. 401/403/429/other errors and timeouts
 * become a TavilySearchException with an honest message. The key is never logged or echoed.
 */
public final class TavilyHttpTransport implements TavilyTransport {
    public static final URI DEFAULT_ENDPOINT = URI.create("https://api.tavily.com/search");
    /** Application safety limit; fallback queries are already limited to 300 characters. */
    static final int MAX_QUERY_CHARS = 600;
    static final int MAX_BODY_CHARS = 2_000_000;
    private final HttpClient http;
    private final URI endpoint;
    private final String apiKey;
    private final Duration timeout;
    private final CallBudget budget;
    private final List<String> domains;
    private final boolean includeRawContent;

    public TavilyHttpTransport(HttpClient http, URI endpoint, String apiKey, Duration timeout, CallBudget budget, List<String> domains) {
        this(http,endpoint,apiKey,timeout,budget,domains,false);
    }
    public TavilyHttpTransport(HttpClient http, URI endpoint, String apiKey, Duration timeout, CallBudget budget,
            List<String> domains,boolean includeRawContent) {
        this.http = http;
        this.endpoint = endpoint;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.timeout = timeout;
        this.budget = budget;
        this.includeRawContent=includeRawContent;
        this.domains = domains.stream().map(String::trim).filter(d -> !d.isEmpty()).distinct().toList();
    }

    public static TavilyHttpTransport create(String apiKey, Duration timeout, CallBudget budget, List<String> domains) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NEVER).build();
        return new TavilyHttpTransport(http, DEFAULT_ENDPOINT, apiKey, timeout, budget, domains);
    }

    public static TavilyHttpTransport create(String apiKey, Duration timeout, CallBudget budget,
            List<String> domains,boolean includeRawContent) {
        var http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        return new TavilyHttpTransport(http,DEFAULT_ENDPOINT,apiKey,timeout,budget,domains,includeRawContent);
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

    @Override
    public Optional<String> fetchMeasured(String normalizedQuery, int count, java.util.function.IntConsumer onRequest) {
        if (!configured()) {
            throw new TavilySearchException("尚未設定 Tavily 金鑰（TAVILY_API_KEY），網頁搜尋未連接。");
        }
        if (normalizedQuery == null || normalizedQuery.isBlank()) return Optional.empty();
        if (normalizedQuery.length() > MAX_QUERY_CHARS) {
            throw new TavilySearchException("查詢超過本系統的 600 字上限，沒有送出網頁搜尋。");
        }
        if (!budget.tryAcquire()) {
            throw new TavilySearchException("網頁搜尋額度已用完；本次啟動的 Tavily 查詢次數已達上限（" + budget.limit()
                + " 次），網頁搜尋已停用；重新啟動程式後重置。");
        }
        int bounded = Math.max(1, Math.min(TavilyWebSearchClient.MAX_COUNT, count));
        var payload = new ObjectMapper().createObjectNode();
        payload.put("query", normalizedQuery);
        payload.put("search_depth", "basic");
        payload.put("auto_parameters", false);
        payload.put("max_results", bounded);
        payload.put("include_answer", false);
        payload.put("include_raw_content", includeRawContent);
        payload.put("include_images", false);
        payload.put("include_published_date", true);
        if (!domains.isEmpty()) {
            var included = payload.putArray("include_domains");
            domains.forEach(included::add);
            payload.put("include_domains_mode", "prefer");
        }
        HttpRequest request = HttpRequest.newBuilder(endpoint).timeout(timeout)
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer " + apiKey)
            .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8)).build();
        HttpResponse<String> response;
        try {
            onRequest.accept(1);
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new TavilySearchException("Tavily 網頁搜尋逾時或連線失敗，這次沒有重試。");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TavilySearchException("Tavily 網頁搜尋被中斷。");
        }
        int status = response.statusCode();
        if (status == 401 || status == 403) throw new TavilySearchException("Tavily 金鑰未通過驗證，請檢查伺服器設定。");
        if (status == 429) throw new TavilySearchException("Tavily 回應請求過多（429），請稍後再試；系統不會自動重試。");
        if (status != 200) throw new TavilySearchException("Tavily 網頁搜尋暫時無法使用（HTTP " + status + "）。");
        String body = response.body();
        if (body == null || body.length() > MAX_BODY_CHARS) {
            throw new TavilySearchException("Tavily 回應格式異常，已略過這次網頁搜尋。");
        }
        return Optional.of(body);
    }
}
