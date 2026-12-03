package com.group12.tvsearch.service;

import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.model.SiteRanking;
import java.util.List;

/** C implements this using the injected shared PageSource and its process-wide credit budget. */
@FunctionalInterface
public interface SiteRankingSource {
    List<SiteRanking> rankSites(String query, List<SearchResult> topResults);
}
