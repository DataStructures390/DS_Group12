package com.group12.tvsearch.model;

import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.group12.tvsearch.sources.PageContent;

/** Normalized relevance features. Local demo computes K/M; missing source/date use zero. */
public record SearchResult(
        String url, String title, String snippet, String source, ResultCategory category,
        double keywordRelevance, double seriesRelevance,
        double sourceRelevance, double freshness,
        @JsonIgnore PageContent pageContent, Integer originalRank, String originalQuery,
        KeywordEvidence keywordEvidence, Long seriesId) {
    /** Preserve the former full constructor; raw provider rows have no verified identity. */
    public SearchResult(String url,String title,String snippet,String source,ResultCategory category,
            double keywordRelevance,double seriesRelevance,double sourceRelevance,double freshness,
            PageContent pageContent,Integer originalRank,String originalQuery,KeywordEvidence keywordEvidence) {
        this(url,title,snippet,source,category,keywordRelevance,seriesRelevance,sourceRelevance,freshness,
            pageContent,originalRank,originalQuery,keywordEvidence,null);
    }
    public SearchResult withSeriesId(Long id) {
        return new SearchResult(url,title,snippet,source,category,keywordRelevance,seriesRelevance,sourceRelevance,
            freshness,pageContent,originalRank,originalQuery,keywordEvidence,id);
    }
    /** Preserve existing callers; absent source metadata stays null. */
    public SearchResult(String url, String title, String snippet, String source, ResultCategory category,
            double keywordRelevance, double seriesRelevance, double sourceRelevance, double freshness) {
        this(url,title,snippet,source,category,keywordRelevance,seriesRelevance,sourceRelevance,freshness,null,null,null,null);
    }
    public SearchResult {
        Objects.requireNonNull(url, "url");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(category, "category");
    }
}
