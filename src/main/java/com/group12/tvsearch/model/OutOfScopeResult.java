package com.group12.tvsearch.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Unranked extension link; deliberately has no score or seriesId. */
public record OutOfScopeResult(String title,String url,String snippet,String reason,String source) {
    @JsonProperty public String notice() { return "不在收錄範圍、未經作品驗證"; }
}
