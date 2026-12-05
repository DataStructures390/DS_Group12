package com.group12.tvsearch.ai;

import com.group12.tvsearch.query.QueryProcessor;
import java.util.List;

/** Authored offline UI sample, never an AI service or a claim about the user's intended work. */
public final class FixtureAiSuggester implements AiSuggester {
    public static final String CANDIDATE="[假資料] 港口日記";
    @Override public AiSuggestionOutcome suggest(String query) {
        String normalized=query==null?"":new QueryProcessor().normalize(query);
        return new AiSuggestionOutcome(List.of("獄方","芒果").contains(normalized)
            ? List.of(CANDIDATE):List.of(),null,false);
    }
}
