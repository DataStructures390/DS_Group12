package com.group12.tvsearch.sources;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.group12.tvsearch.ai.FallbackSearchCache;
import java.io.*;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.*;

/** One basic Extract/Map request on a miss; no retry, pagination, redirect or direct website request. */
public final class TavilyPageSource implements PageSource {
    private record Read<T>(T value, String problem) {}
    private final HttpClient http;
    private final URI extract, map;
    private final String key;
    private final Duration timeout;
    private final int maxCredits;
    private final AtomicInteger reserved = new AtomicInteger(), requests = new AtomicInteger(), reports = new AtomicInteger();
    private final AtomicReference<BigDecimal> reported = new AtomicReference<>(BigDecimal.ZERO);
    private final AtomicReference<String> problem = new AtomicReference<>();
    private final ObjectMapper json = new ObjectMapper();
    private final FallbackSearchCache<String, Read<Optional<PageContent>>> contents;
    private final FallbackSearchCache<String, Read<List<String>>> children;

    public TavilyPageSource(HttpClient http, URI extract, URI map, String key, Duration timeout,
            int maxCredits, Duration ttl, int capacity, Clock clock) {
        if (maxCredits < 0 || timeout.isZero() || timeout.isNegative()) throw new IllegalArgumentException("網頁內容設定無效。");
        this.http=http; this.extract=extract; this.map=map; this.key=key==null?"":key.trim();
        this.timeout=timeout; this.maxCredits=maxCredits;
        contents=new FallbackSearchCache<>(ttl, capacity, clock);
        children=new FallbackSearchCache<>(ttl, capacity, clock);
    }
    public static TavilyPageSource create(String key, Duration timeout, int maxCredits, Duration ttl, int capacity) {
        var http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        return new TavilyPageSource(http, URI.create("https://api.tavily.com/extract"), URI.create("https://api.tavily.com/map"),
            key, timeout, maxCredits, ttl, capacity, Clock.systemUTC());
    }
    public Status status() {
        String reason=problem.get();
        if (!configured()) reason="尚未設定 Tavily 金鑰（TAVILY_API_KEY），網頁內容來源未連接。";
        else if (reserved.get() >= maxCredits) reason="網頁內容額度已用完，停止新的 Extract／Map 請求。";
        return new Status(requests.get(), reserved.get(), maxCredits, reported.get(), reports.get(), reason);
    }
    private boolean configured() { return !key.isEmpty() && key.chars().allMatch(c -> c>0x20 && c<0x7f); }
    private boolean reserve(int amount) {
        while (true) {
            int used=reserved.get();
            if (amount > maxCredits-used) return false;
            if (reserved.compareAndSet(used, used+amount)) return true;
        }
    }
    public Optional<PageContent> content(String url) {
        var normalized=PageUrls.normalize(url);
        if (normalized.isEmpty()) { problem.set("網址格式無效，未發出內容請求。"); return Optional.empty(); }
        try {
            var read=contents.get(normalized.get(), () -> extract(normalized.get()), r -> r.problem()==null).value();
            problem.set(read.problem()); return read.value();
        } catch (RuntimeException e) { problem.set("網頁內容暫時無法使用，未重試。"); return Optional.empty(); }
    }
    private Read<Optional<PageContent>> extract(String url) {
        try {
            var payload=json.createObjectNode(); payload.putArray("urls").add(url);
            payload.put("extract_depth", "basic"); payload.put("format", "text"); payload.put("include_images", false);
            payload.put("timeout", Math.max(1, Math.min(60, timeout.toSeconds())));
            var body=post(extract, payload, 1);
            for (var item:body.path("results")) {
                if (!PageUrls.normalize(item.path("url").asText()).filter(url::equals).isPresent()) continue;
                if (item.path("raw_content").isTextual() && !item.path("raw_content").asText().isBlank())
                    return new Read<>(Optional.of(new PageContent(url, item.path("title").asText(""), item.path("raw_content").asText())), null);
            }
            return new Read<>(Optional.empty(), "取不到這頁的文字內容，未重試。");
        } catch (PageFailure e) { return new Read<>(Optional.empty(), e.getMessage()); }
    }
    public List<String> childLinks(String rootUrl, int limit) {
        if (limit<=0) return List.of();
        var normalized=PageUrls.normalize(rootUrl);
        if (normalized.isEmpty()) { problem.set("網址格式無效，未發出子連結請求。"); return List.of(); }
        int count=Math.min(PageUrls.MAX_LINKS, limit);
        try {
            var read=children.get(normalized.get()+"\u0000"+count, () -> map(normalized.get(), count), r -> r.problem()==null).value();
            problem.set(read.problem()); return read.value();
        } catch (RuntimeException e) { problem.set("子連結暫時無法使用，未重試。"); return List.of(); }
    }
    private Read<List<String>> map(String url, int limit) {
        try {
            var payload=json.createObjectNode(); payload.put("url", url); payload.put("max_depth", 1);
            payload.put("max_breadth", limit); payload.put("limit", limit); payload.put("allow_external", false);
            payload.putArray("select_domains").add("^"+URI.create(url).getHost().replace(".", "[.]")+"$");
            payload.put("timeout", Math.max(10, Math.min(150, timeout.toSeconds())));
            // No instructions: Map's basic price (no advanced/instruction multiplier).
            var body=post(map, payload, (limit+9)/10);
            var urls=new ArrayList<String>();
            for (var item:body.path("results")) {
                if (!item.isTextual()) throw new PageFailure("Tavily 子連結回應格式異常。");
                urls.add(item.asText());
            }
            return new Read<>(PageUrls.children(url, urls, limit), null);
        } catch (PageFailure e) { return new Read<>(List.of(), e.getMessage()); }
    }
    private JsonNode post(URI endpoint, ObjectNode payload, int credits) {
        if (!configured()) throw new PageFailure("尚未設定 Tavily 金鑰（TAVILY_API_KEY），網頁內容來源未連接。");
        if (!reserve(credits)) throw new PageFailure("網頁內容額度不足，停止新的 Extract／Map 請求。");
        payload.put("include_usage", true);
        try {
            var request=HttpRequest.newBuilder(endpoint).timeout(timeout).header("Authorization", "Bearer "+key)
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8)).build();
            requests.incrementAndGet();
            var future=http.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
            HttpResponse<byte[]> response;
            try { response=future.get(Math.max(1, timeout.toMillis()), TimeUnit.MILLISECONDS); }
            catch (TimeoutException | InterruptedException e) { future.cancel(true); throw e; }
            int status=response.statusCode();
            if (status!=200) throw new PageFailure(status==401 || status==403
                ? "Tavily 金鑰驗證失敗或頁面無法存取，未重試。" : "Tavily 網頁內容服務失敗（HTTP "+status+"），未重試。");
            byte[] bytes=response.body();
            if (bytes==null || bytes.length>2_000_000) throw new PageFailure("Tavily 網頁內容回應過大，已略過。");
            var body=json.readTree(bytes);
            if (body==null || !body.path("results").isArray()) throw new PageFailure("Tavily 網頁內容回應格式異常。");
            var usage=body.path("usage").path("credits");
            if (usage.isNumber() && usage.decimalValue().signum()>=0) {
                reported.updateAndGet(n -> n.add(usage.decimalValue())); reports.incrementAndGet();
            }
            return body;
        } catch (IOException | ExecutionException | TimeoutException e) { throw new PageFailure("Tavily 網頁內容逾時、連線失敗或格式異常，未重試。"); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new PageFailure("網頁內容請求已中斷，未重試。"); }
    }
    private static final class PageFailure extends RuntimeException { PageFailure(String message) { super(message); } }
}
