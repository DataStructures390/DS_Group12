package com.group12.tvsearch.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.group12.tvsearch.query.QueryProcessor;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Gemini Interactions API client (POST /v1beta/interactions, x-goog-api-key), checked against the
 * official docs on 2026-11-30: generateContent is "legacy" but supported; new work should use
 * Interactions. store=false keeps the request stateless. JSON output is constrained by a schema
 * and asks for 1-3 candidate live-action TV series names or keywords only.
 * One HTTP request per call, no retry; any failure returns an empty candidate list.
 */
public final class GeminiAiSuggester implements AiSuggester {
    public static final URI DEFAULT_ENDPOINT = URI.create("https://generativelanguage.googleapis.com/v1beta/interactions");
    /** Api-Revision shown in the official REST examples on 2026-11-30. */
    static final String API_REVISION = "2026-05-20";
    static final int MAX_CANDIDATES = 3;
    static final int MAX_CANDIDATE_CHARS = 100;
    static final int MAX_BODY_CHARS = 200_000;
    static final String PROMPT = """
        你是影集搜尋引擎的查詢輔助。使用者想找「真人劇情影集或迷你劇」（不含電影、動畫、綜藝、實境節目），
        但系統無法從查詢直接辨識出是哪一部。查詢可能是：影集的別名或譯名、錯字、演員或導演姓名、角色名稱、劇情描述或台詞。
        請提出最多 3 個最相關的真人劇情影集正式名稱，優先使用該劇在原產地的正式劇名（華語劇用中文劇名）：
        - 查詢是演員或導演時，列出他／她最知名的真人劇情影集；
        - 查詢是角色、劇情或台詞時，列出最符合的影集。
        規則：只能回傳 JSON；只寫劇名，不要加說明或網址；查詢與影集無關或無法判斷時回傳空陣列；不要編造不存在的作品。
        使用者查詢（JSON 字串）：""";
    private final ObjectMapper mapper = new ObjectMapper();
    private final QueryProcessor processor = new QueryProcessor();
    private final HttpClient http;
    private final URI endpoint;
    private final String apiKey;
    private final String model;
    private final String thinkingLevel;
    private final Duration timeout;
    private final CallBudget budget;

    public GeminiAiSuggester(HttpClient http, URI endpoint, String apiKey, String model,
                             String thinkingLevel, Duration timeout, CallBudget budget) {
        this.http = http;
        this.endpoint = endpoint;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null ? "" : model.trim();
        this.thinkingLevel = thinkingLevel == null ? "" : thinkingLevel.trim();
        this.timeout = timeout;
        this.budget = budget;
    }

    public static GeminiAiSuggester create(String apiKey, String model, String thinkingLevel,
                                           Duration timeout, CallBudget budget) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NEVER).build();
        return new GeminiAiSuggester(http, DEFAULT_ENDPOINT, apiKey, model, thinkingLevel, timeout, budget);
    }

    public boolean configured() {
        return !apiKey.isEmpty() && apiKey.chars().allMatch(c -> c > 0x20 && c < 0x7f) && !model.isEmpty();
    }

    public CallBudget budget() {
        return budget;
    }

    @Override
    public AiSuggestionOutcome suggest(String normalizedQuery) {
        if (!configured()) return AiSuggestionOutcome.skipped("尚未設定 GEMINI_API_KEY，AI 補救未啟用。");
        if (normalizedQuery == null || normalizedQuery.isBlank()) return AiSuggestionOutcome.skipped(null);
        if (!budget.tryAcquire()) {
            return AiSuggestionOutcome.skipped("本次啟動的 AI 呼叫次數已達上限（" + budget.limit()
                + " 次），AI 補救已停用；重新啟動程式後重置。");
        }
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(endpoint).timeout(timeout)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("x-goog-api-key", apiKey)
                .header("Api-Revision", API_REVISION)
                .POST(HttpRequest.BodyPublishers.ofString(requestBody(normalizedQuery), StandardCharsets.UTF_8))
                .build();
        } catch (IOException e) {
            return failed("AI 請求建立失敗。");
        }
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            return failed("AI 服務逾時或連線失敗，這次沒有重試。");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return failed("AI 請求被中斷。");
        }
        int status = response.statusCode();
        if (status == 401 || status == 403) return failed("AI 金鑰未通過驗證，請檢查伺服器設定。");
        if (status == 429) return failed("AI 服務回應請求過多或額度用盡（429）；系統不會自動重試。");
        if (status == 400 || status == 404) return failed("AI 服務拒絕請求（HTTP " + status + "），請檢查模型名稱設定。");
        if (status != 200) return failed("AI 服務暫時無法使用（HTTP " + status + "）。");
        List<String> candidates = parseCandidates(response.body(), normalizedQuery);
        return new AiSuggestionOutcome(candidates, null, true);
    }

    private static AiSuggestionOutcome failed(String problem) {
        return new AiSuggestionOutcome(List.of(), problem, true);
    }

    String requestBody(String normalizedQuery) throws IOException {
        ObjectNode body = mapper.createObjectNode();
        body.put("model", model);
        body.put("input", PROMPT + mapper.writeValueAsString(normalizedQuery));
        body.put("store", false);
        ObjectNode format = body.putObject("response_format");
        format.put("type", "text");
        format.put("mime_type", "application/json");
        ObjectNode schema = format.putObject("schema");
        schema.put("type", "object");
        ObjectNode candidates = schema.putObject("properties").putObject("candidates");
        candidates.put("type", "array");
        candidates.put("maxItems", MAX_CANDIDATES);
        candidates.putObject("items").put("type", "string");
        schema.putArray("required").add("candidates");
        ObjectNode generation = body.putObject("generation_config");
        if (!thinkingLevel.isEmpty()) generation.put("thinking_level", thinkingLevel);
        generation.put("max_output_tokens", 512);
        return mapper.writeValueAsString(body);
    }

    /** Accepts output_text or steps[].content[].text from a model_output step; anything else is empty. */
    List<String> parseCandidates(String body, String normalizedQuery) {
        if (body == null || body.length() > MAX_BODY_CHARS) return List.of();
        try {
            JsonNode root = mapper.readTree(body);
            if (root == null) return List.of();
            String text = root.path("output_text").isTextual() ? root.path("output_text").asText() : modelOutput(root);
            if (text == null || text.isBlank()) return List.of();
            JsonNode inner = mapper.readTree(text);
            if (inner == null || !inner.path("candidates").isArray()) return List.of();
            return sanitize(inner.path("candidates"), normalizedQuery);
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }

    private static String modelOutput(JsonNode root) {
        StringBuilder text = new StringBuilder();
        for (JsonNode step : root.path("steps")) {
            if (!"model_output".equals(step.path("type").asText())) continue;
            for (JsonNode content : step.path("content")) {
                if (content.path("text").isTextual()) text.append(content.path("text").asText());
            }
        }
        return text.toString();
    }

    private List<String> sanitize(JsonNode array, String normalizedQuery) {
        Set<String> seen = new LinkedHashSet<>();
        seen.add(processor.normalize(normalizedQuery));
        List<String> accepted = new ArrayList<>();
        for (JsonNode node : array) {
            if (accepted.size() >= MAX_CANDIDATES) break;
            if (!node.isTextual()) continue;
            String candidate = node.asText().replaceAll("\\s+", " ").trim();
            if (candidate.isEmpty() || candidate.length() > MAX_CANDIDATE_CHARS) continue;
            if (candidate.chars().anyMatch(Character::isISOControl)) continue;
            String lower = candidate.toLowerCase(Locale.ROOT);
            if (lower.contains("://") || lower.startsWith("www.")) continue;
            if (seen.add(processor.normalize(candidate))) accepted.add(candidate);
        }
        return List.copyOf(accepted);
    }
}
