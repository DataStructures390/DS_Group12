package com.group12.tvsearch.service;

import com.group12.tvsearch.model.*;
import java.util.List;

public final class NoOpRelatedKeywordSource implements RelatedKeywordSource {
    @Override public List<RelatedKeyword> relatedKeywords(String query, List<SearchResult> topResults) {
        return List.of();
    }
}
