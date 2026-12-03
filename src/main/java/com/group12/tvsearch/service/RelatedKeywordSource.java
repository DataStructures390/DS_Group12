package com.group12.tvsearch.service;

import com.group12.tvsearch.model.RelatedKeyword;
import com.group12.tvsearch.model.SearchResult;
import java.util.List;

/** B implements this using supplied ranked pages; do not issue additional Extract/Map requests. */
@FunctionalInterface
public interface RelatedKeywordSource {
    List<RelatedKeyword> relatedKeywords(String query, List<SearchResult> topResults);
}
