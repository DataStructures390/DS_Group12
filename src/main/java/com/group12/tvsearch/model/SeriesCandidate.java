package com.group12.tvsearch.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Objects;

/** Exact-title TMDB search candidate; external scope is checked by ID before presenting choices. */
public record SeriesCandidate(long tvId,String title,String originalTitle,String originCountry,String firstAirDate) {
    public SeriesCandidate {
        if(tvId<=0 || title==null || title.isBlank()) throw new IllegalArgumentException("影集候選無效。");
        Objects.requireNonNull(originalTitle); Objects.requireNonNull(originCountry); Objects.requireNonNull(firstAirDate);
    }
    @JsonProperty public Integer year() {
        return firstAirDate.matches("(19|20)\\d{2}(?:-\\d{2}-\\d{2})?")?Integer.parseInt(firstAirDate.substring(0,4)):null;
    }
    @JsonProperty public String selectionQuery() {
        String qualifier=(year()==null?"":year().toString())+(originCountry.isBlank()?"":" "+originCountry.split(",")[0]);
        return qualifier.isBlank()?title:title+" ("+qualifier.trim()+")";
    }
}
