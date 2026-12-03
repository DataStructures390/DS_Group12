package com.group12.tvsearch.sources;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.ranking.KeywordFrequency;
import com.group12.tvsearch.query.QueryProcessor;
import java.util.ArrayList;
import java.time.Clock;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

/** Adapt only search fields to the existing four-factor mapper; ignore answer and provider score. */
public final class TavilyResultMapper {
    private final ObjectMapper json = new ObjectMapper();
    private final BraveResultMapper features;

    private final boolean includeRawContent;
    public TavilyResultMapper(Clock clock) { this(clock,false); }
    public TavilyResultMapper(Clock clock,boolean includeRawContent) {
        features=new BraveResultMapper(clock); this.includeRawContent=includeRawContent;
    }

    public List<SearchResult> map(String body, String query, String source) {
        try {
            var root = json.readTree(body);
            if (root == null || !root.path("results").isArray()) throw new IllegalArgumentException();
            var mapped=new ArrayList<SearchResult>(); int originalRank=0;
            for (var item : root.path("results")) {
                originalRank++;
                var translated=json.createObjectNode();
                var rows=translated.putObject("web").putArray("results");
                if (!item.path("url").isTextual() || !item.path("title").isTextual()) continue;
                var row = rows.addObject();
                row.put("url", item.path("url").asText());
                row.put("title", item.path("title").asText());
                row.put("description", item.path("content").isTextual() ? item.path("content").asText() : "");
                String date = item.path("published_date").asText("");
                try { date = ZonedDateTime.parse(date, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toString(); }
                catch (DateTimeParseException ignored) { /* Existing mapper also accepts ISO dates. */ }
                row.put("page_age", date);
                for (var result:features.map(translated.toString(),query,source)) {
                    PageContent page=null;
                    var raw=item.path("raw_content");
                    if (includeRawContent && raw.isTextual() && !raw.asText().isBlank())
                        page=new PageContent(result.url(),result.title(),raw.asText());
                    var score=includeRawContent?KeywordFrequency.calculate(query,result.title(),result.snippet(),
                        page==null?"":page.text(),result.keywordRelevance()):null;
                    mapped.add(new SearchResult(result.url(),result.title(),result.snippet(),result.source(),result.category(),
                        score==null?result.keywordRelevance():score.score(),result.seriesRelevance(),result.sourceRelevance(),
                        result.freshness(),page,originalRank,new QueryProcessor().normalize(query),score==null?null:score.evidence()));
                }
            }
            return List.copyOf(mapped);
        } catch (java.io.IOException | RuntimeException e) {
            throw new TavilySearchException("Tavily 回應格式異常，已略過這次網頁搜尋。");
        }
    }
}
