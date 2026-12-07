package com.group12.tvsearch.ai;

import com.group12.tvsearch.fallback.ScopeFilter;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.ranking.ResultMerger;
import java.net.URI;
import java.util.*;

/** One search's already-acquired web rows only. No searching, scoring or identity inference. */
final class OutOfScopeCollector {
    static final String EMPTY_MESSAGE="這個查詢跟真人影集無關（或找不到符合的真人影集），但你可能想找：";
    private final ScopeFilter scope=new ScopeFilter();
    private final Set<SearchResult> fetched=new HashSet<>();
    private final Map<String,OutOfScopeResult> rejected=new LinkedHashMap<>();
    synchronized void fetched(List<SearchResult> rows) {
        for(var row:rows) if(safe(row)) {
            fetched.add(row);
            var decision=scope.evaluate(row);
            if(decision.action()==ScopeFilter.Action.EXCLUDE) reject(row,reason(decision.reason()));
        }
    }
    synchronized void unverified(SearchResult row) {
        if(fetched.contains(row)) reject(row,reason(scope.evaluate(row).reason()));
    }
    private void reject(SearchResult row,String reason) {
        String url=ResultMerger.canonicalUrl(row.url());
        var result=new OutOfScopeResult(row.title(),url,Objects.toString(row.snippet(),""),reason,row.source());
        var previous=rejected.get(url);
        if(previous==null || previous.reason().equals("其他非影集")) rejected.put(url,result);
    }
    synchronized List<OutOfScopeResult> results(List<SearchResult> formal,List<AiCandidateResult> ai) {
        var verified=new HashSet<String>(); formal.forEach(r -> verified.add(ResultMerger.canonicalUrl(r.url())));
        ai.forEach(c -> c.results().forEach(r -> verified.add(ResultMerger.canonicalUrl(r.result().url()))));
        return rejected.values().stream().filter(r -> !verified.contains(r.url())).limit(5).toList();
    }
    private static String reason(ScopeFilter.Reason reason) {
        return switch(reason) {
            case ANIMATION_LABEL, SUMMARY_ANIMATION -> "動畫";
            case MOVIE_LABEL, SUMMARY_MOVIE -> "電影";
            case VARIETY_LABEL, SUMMARY_VARIETY -> "綜藝";
            case REALITY_LABEL, SUMMARY_REALITY -> "實境";
            default -> "其他非影集";
        };
    }
    private static boolean safe(SearchResult row) {
        if(row==null || row.title()==null || row.title().isBlank() || row.url()==null) return false;
        try {
            var url=URI.create(row.url().trim());
            return url.getHost()!=null && url.getRawUserInfo()==null
                && ("https".equalsIgnoreCase(url.getScheme()) || "http".equalsIgnoreCase(url.getScheme()));
        } catch(IllegalArgumentException e) { return false; }
    }
}
