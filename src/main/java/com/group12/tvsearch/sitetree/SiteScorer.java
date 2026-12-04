package com.group12.tvsearch.sitetree;

import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.model.SiteRanking;
import com.group12.tvsearch.service.SiteRankingSource;
import com.group12.tvsearch.sources.PageSource;
import java.util.*;

/** On-demand contributor to A's cached /api/site-ranking endpoint. */
public final class SiteScorer implements SiteRankingSource {
    public static final int MAX_ROOTS = 3;
    /** Favor the selected page; a discovery hop halves its descendants' influence. Not calibrated. */
    public static final double CHILD_DECAY = 0.5;
    public static final String UNAVAILABLE_LABEL = "（內文未取得；本頁分數為 0）";
    private final SiteTreeBuilder builder;

    public SiteScorer(PageSource source) { builder = new SiteTreeBuilder(source); }

    /** Postorder: finish every child's subtotal before accumulating it into the parent. */
    public double score(SiteNode node) {
        double descendants = 0;
        for (SiteNode child : node.children()) descendants += score(child);
        return node.pageScore() + CHILD_DECAY * descendants;
    }

    @Override public List<SiteRanking> rankSites(String query, List<SearchResult> topResults) {
        if (query == null || query.isBlank() || query.length() > 300) return List.of();
        var rankings = new ArrayList<SiteRanking>();
        Set<String> roots = new HashSet<>();
        // Take the input top three BEFORE deduplication; never replace a duplicate with rank four.
        for (SearchResult result : topResults.stream().limit(MAX_ROOTS).toList()) {
            var root = SiteTreeBuilder.normalizeUrl(result.url());
            if (root.isEmpty() || !roots.add(root.get())) continue;
            SiteNode tree = builder.build(query, root.get());
            rankings.add(new SiteRanking(tree.url(), score(tree), toApi(tree)));
        }
        // Stable ties retain the original search order.
        rankings.sort(Comparator.comparingDouble(SiteRanking::siteScore).reversed());
        return List.copyOf(rankings);
    }

    private com.group12.tvsearch.model.SiteNode toApi(SiteNode node) {
        // The current shared DTO has no availability flag. This is an explicit status
        // placeholder, not an invented page title; an API field has been requested from A.
        String title = node.contentAvailable() ? node.title() : node.title() + UNAVAILABLE_LABEL;
        return new com.group12.tvsearch.model.SiteNode(node.url(), title, node.pageScore(),
                node.children().stream().map(this::toApi).toList());
    }
}
