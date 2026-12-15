package com.group12.tvsearch.ai;

import com.group12.tvsearch.fallback.ScopeFilter;
import com.group12.tvsearch.fallback.FallbackTypes.Extension;
import com.group12.tvsearch.fallback.FallbackTypes.MediaType;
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
        remember(result);
    }
    // C caps the broadened response at five, so group before that cap as well as after merging.
    List<SearchResult> mediaFirst(List<SearchResult> rows) {
        return rows.stream().limit(50).filter(OutOfScopeCollector::safe)
            .sorted(Comparator.comparing(row -> generic(reason(scope.evaluate(row).reason()),row.title(),row.snippet())))
            .toList();
    }
    synchronized void broadened(List<Extension> links) {
        for (var link : links) {
            String reason = link.mediaType() == MediaType.OTHER ? "其他非影集" : link.mediaType().label();
            remember(new OutOfScopeResult(link.title(),link.url(),link.snippet(),reason,link.source()));
        }
    }
    private void remember(OutOfScopeResult result) {
        String url = ResultMerger.articleKey(result.url());
        var previous=rejected.get(url);
        if (previous == null || (previous.reason().equals("其他非影集")
                && (genericPage(previous) || !genericPage(result)))) rejected.put(url,result);
    }
    synchronized List<OutOfScopeResult> results(List<SearchResult> formal,List<AiCandidateResult> ai) {
        var verified=new HashSet<String>(); formal.forEach(r -> verified.add(ResultMerger.articleKey(r.url())));
        ai.forEach(c -> c.results().forEach(r -> verified.add(ResultMerger.articleKey(r.result().url()))));
        return rejected.values().stream().filter(r -> !verified.contains(ResultMerger.articleKey(r.url())))
            .sorted(Comparator.comparing(OutOfScopeCollector::genericPage)).limit(5).toList();
    }
    // Stable grouping only: no relevance score, no change in order within either group.
    private static final java.util.regex.Pattern MEDIA = java.util.regex.Pattern.compile(
        "影視|影劇|影集|電視劇|電影|動畫|動漫|劇集|劇情|演員|綜藝|實境|卡通|(?i:\\b(?:movie|film|anime|series|drama|animation)\\b)");
    private static boolean genericPage(OutOfScopeResult row) {
        return generic(row.reason(),row.title(),row.snippet());
    }
    private static boolean generic(String reason,String title,String snippet) {
        return reason.equals("其他非影集") && !MEDIA.matcher(title+" "+Objects.toString(snippet,"")).find();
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
