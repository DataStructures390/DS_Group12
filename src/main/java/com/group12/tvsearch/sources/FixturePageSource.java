package com.group12.tvsearch.sources;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Self-authored .example pages. Null text represents an unavailable page. No network access. */
public final class FixturePageSource implements PageSource {
    public static final String RESOURCE = "fixtures/page-source-fixture.json";
    private final Map<String, Optional<PageContent>> pages = new HashMap<>();
    private final Map<String, List<String>> links = new HashMap<>();
    public FixturePageSource(String json) {
        try {
            var rows = new ObjectMapper().readTree(json).path("pages");
            if (!rows.isArray()) throw new IllegalArgumentException("Fixture needs pages");
            for (var row : rows) {
                String url = PageUrls.normalize(row.path("url").asText()).orElseThrow();
                pages.put(url, row.path("text").isTextual()
                    ? Optional.of(new PageContent(url, row.path("title").asText(""), row.path("text").asText()))
                    : Optional.empty());
                var children = new ArrayList<String>();
                row.path("children").forEach(n -> children.add(n.asText()));
                links.put(url, List.copyOf(children));
            }
        } catch (IOException e) { throw new IllegalArgumentException("Invalid page fixture", e); }
    }
    public static FixturePageSource fromClasspath() {
        try (var in = FixturePageSource.class.getClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) throw new IllegalStateException("Missing " + RESOURCE);
            return new FixturePageSource(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) { throw new IllegalStateException("Cannot read page fixture", e); }
    }
    public Optional<PageContent> content(String url) {
        return PageUrls.normalize(url).flatMap(u -> pages.getOrDefault(u, Optional.empty()));
    }
    public List<String> childLinks(String rootUrl, int limit) {
        if (limit <= 0) return List.of();
        return PageUrls.normalize(rootUrl).map(u -> PageUrls.children(u, links.getOrDefault(u, List.of()), limit))
            .orElse(List.of());
    }
}
