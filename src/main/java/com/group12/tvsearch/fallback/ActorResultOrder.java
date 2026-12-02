package com.group12.tvsearch.fallback;

import com.group12.tvsearch.model.ScoredSearchResult;
import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.ranking.RankingAlgorithm;
import com.group12.tvsearch.ranking.ResultMerger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/** First available page per verified work in B's order, then the remaining pages by score. */
final class ActorResultOrder {
    private ActorResultOrder() {}

    static List<ScoredSearchResult> arrange(List<SearchResult> pages,
            Collection<List<SearchResult>> groups, int limit) {
        var ranking = new RankingAlgorithm();
        var merger = new ResultMerger();
        var unique = merger.deduplicate(pages);
        // Rank the whole pool before selecting work representatives; otherwise a large
        // first group could push a lower-scoring work out of the initial top-K entirely.
        var ranked = ranking.rank(unique, unique.size());
        var bestByUrl = new HashMap<String, ScoredSearchResult>();
        for (var page : ranked) bestByUrl.put(ResultMerger.canonicalUrl(page.result().url()), page);
        var selected = new HashSet<String>();
        var result = new ArrayList<ScoredSearchResult>();
        for (var group : groups) {
            for (var page : ranking.rank(merger.deduplicate(group), group.size())) {
                String url = ResultMerger.canonicalUrl(page.result().url());
                if (selected.add(url)) {
                    result.add(bestByUrl.get(url));
                    break;
                }
            }
            if (result.size() >= limit) return List.copyOf(result);
        }
        for (var page : ranked) {
            if (result.size() >= limit) break;
            if (selected.add(ResultMerger.canonicalUrl(page.result().url()))) result.add(page);
        }
        return List.copyOf(result);
    }
}
