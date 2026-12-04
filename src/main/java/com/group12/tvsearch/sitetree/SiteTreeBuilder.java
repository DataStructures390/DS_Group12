package com.group12.tvsearch.sitetree;

import com.group12.tvsearch.ranking.KeywordFrequency;
import com.group12.tvsearch.ranking.ResultMerger;
import com.group12.tvsearch.sources.PageSource;
import java.net.URI;
import java.util.*;

/** Bounded BFS over PageSource discovery links, never a direct website crawler. */
public final class SiteTreeBuilder {
    public static final int MAX_DEPTH = 2, MAX_PAGES = 20;
    private final PageSource source;

    public SiteTreeBuilder(PageSource source) { this.source = Objects.requireNonNull(source); }

    /** Root is depth zero; unavailable pages also consume one of the twenty slots. */
    public SiteNode build(String query, String rootUrl) {
        String root = normalizeUrl(rootUrl).orElseThrow(() -> new IllegalArgumentException("網站網址須為有效的 HTTP(S) 網址。"));
        String host = URI.create(root).getHost();
        var start = new Pending(root, 0);
        Queue<Pending> queue = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        seen.add(root); queue.add(start);
        while (!queue.isEmpty()) {
            if (Thread.currentThread().isInterrupted()) throw new IllegalStateException("網站樹建立已中斷。");
            Pending current = queue.remove();
            var content = source.content(current.url);
            if (content.isPresent()) {
                var page = content.get();
                current.title = page.title();
                current.available = !page.text().isBlank();
                if (current.available)
                    current.score = KeywordFrequency.calculate(query, page.title(), "", page.text()).score();
            }
            if (current.depth >= MAX_DEPTH || seen.size() >= MAX_PAGES) continue;
            // Always request the same bounded discovery window, keeping shared cache keys reusable.
            for (String raw : source.childLinks(current.url, MAX_PAGES).stream().limit(MAX_PAGES).toList()) {
                var normalized = normalizeUrl(raw);
                if (normalized.isEmpty()) continue;
                String child = normalized.get();
                if (!URI.create(child).getHost().equalsIgnoreCase(host) || !seen.add(child)) continue;
                var next = new Pending(child, current.depth + 1);
                current.children.add(next); queue.add(next);
                if (seen.size() >= MAX_PAGES) break;
            }
        }
        return start.freeze();
    }

    static Optional<String> normalizeUrl(String raw) {
        try {
            var uri = URI.create(raw.trim());
            if (uri.getHost() == null || uri.getRawUserInfo() != null
                    || !("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())))
                return Optional.empty();
            return Optional.of(ResultMerger.canonicalUrl(raw));
        } catch (RuntimeException e) { return Optional.empty(); }
    }

    private static final class Pending {
        final String url;
        final int depth;
        final List<Pending> children = new ArrayList<>();
        String title = "";
        double score;
        boolean available;
        Pending(String url, int depth) { this.url = url; this.depth = depth; }
        SiteNode freeze() {
            return new SiteNode(url, title, score, available, children.stream().map(Pending::freeze).toList());
        }
    }
}
