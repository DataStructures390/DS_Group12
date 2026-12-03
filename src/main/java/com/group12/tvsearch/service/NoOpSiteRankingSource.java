package com.group12.tvsearch.service;

import com.group12.tvsearch.model.*;
import java.util.List;

public final class NoOpSiteRankingSource implements SiteRankingSource {
    @Override public List<SiteRanking> rankSites(String query, List<SearchResult> topResults) {
        return List.of();
    }
}
