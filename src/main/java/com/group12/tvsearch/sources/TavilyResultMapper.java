package com.group12.tvsearch.sources;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.group12.tvsearch.model.SearchResult;
import java.time.Clock;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

/** Adapt only search fields to the existing four-factor mapper; ignore answer and provider score. */
public final class TavilyResultMapper {
    private final ObjectMapper json = new ObjectMapper();
    private final BraveResultMapper features;

    public TavilyResultMapper(Clock clock) { features = new BraveResultMapper(clock); }

    public List<SearchResult> map(String body, String query, String source) {
        try {
            var root = json.readTree(body);
            if (root == null || !root.path("results").isArray()) throw new IllegalArgumentException();
            var translated = json.createObjectNode();
            var rows = translated.putObject("web").putArray("results");
            for (var item : root.path("results")) {
                if (!item.path("url").isTextual() || !item.path("title").isTextual()) continue;
                var row = rows.addObject();
                row.put("url", item.path("url").asText());
                row.put("title", item.path("title").asText());
                row.put("description", item.path("content").isTextual() ? item.path("content").asText() : "");
                String date = item.path("published_date").asText("");
                try { date = ZonedDateTime.parse(date, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toString(); }
                catch (DateTimeParseException ignored) { /* Existing mapper also accepts ISO dates. */ }
                row.put("page_age", date);
            }
            return features.map(translated.toString(), query, source);
        } catch (java.io.IOException | RuntimeException e) {
            throw new TavilySearchException("Tavily 回應格式異常，已略過這次網頁搜尋。");
        }
    }
}
