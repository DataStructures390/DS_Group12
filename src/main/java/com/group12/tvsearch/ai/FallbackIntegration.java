package com.group12.tvsearch.ai;

import com.group12.tvsearch.fallback.*;
import com.group12.tvsearch.fallback.FallbackTypes.*;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.person.*;
import com.group12.tvsearch.query.*;
import com.group12.tvsearch.ranking.*;
import com.group12.tvsearch.service.*;
import com.group12.tvsearch.sources.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** A-owned composition root. Each session captures its own callbacks/counters across C's workers. */
@Component
public final class FallbackIntegration {
    private final WebSearchClient web;
    private final TmdbClient tmdb;
    private final PersonCreditsSource people;
    private final ActorRecognizer actorRecognizer;
    private final ActorSeriesFinder actorFinder;
    private final AiSuggester ai;
    private final KeywordExpander aliases;
    private final Optional<PopularSearchProvider> popular;
    private final Optional<CuratedSearchProvider> curated;
    private final LocalSearchProvider local;
    private final ResultVerifier.Catalog catalog;
    private final FallbackPolicy policy;
    private final FallbackSearchCache<String,SearchResponse> snapshots;
    private final QueryProcessor processor=new QueryProcessor();

    private final CharacterHints characterHints = new CharacterHints();
    private boolean broadenScope = true;
    private boolean animationHints = true;

    @org.springframework.beans.factory.annotation.Autowired
    void configureHints(@Value("${search.fallback.broaden-scope-enabled:true}") boolean broaden,
                        @Value("${search.character-hints.animation:true}") boolean animation) {
        broadenScope = broaden;
        animationHints = animation;
    }

    public FallbackIntegration(WebSearchClient web,TmdbClient tmdb,PersonCreditsSource people,
            ActorRecognizer actorRecognizer,ActorSeriesFinder actorFinder,AiSuggester ai,KeywordExpander aliases,
            Optional<PopularSearchProvider> popular,Optional<CuratedSearchProvider> curated,LocalSearchProvider local,
            @Value("${search.popular.database:data/tmdb-popular.sqlite}") String database,
            @Value("${search.web.cache-seconds:300}") int cacheSeconds,
            @Value("${search.web.cache-capacity:256}") int capacity,
            @Value("${search.web.max-extra-queries:1}") int extra,
            @Value("${search.fallback.related-queries:2}") int related,
            @Value("${search.fallback.max-searches:6}") int maxSearches,
            @Value("${search.fallback.required-results:3}") int required,
            @Value("${search.fallback.minimum-score:45}") double score,
            @Value("${search.web.timeout-seconds:${search.web.brave.timeout-seconds:5}}") int webTimeout,
            @Value("${ai.timeout-seconds:10}") int aiTimeout,
            @Value("${search.fallback.total-timeout-seconds:60}") int totalTimeout) throws Exception {
        this.web=web; this.tmdb=tmdb; this.people=people; this.actorRecognizer=actorRecognizer; this.actorFinder=actorFinder;
        this.ai=ai; this.aliases=aliases; this.popular=popular; this.curated=curated; this.local=local;
        if(maxSearches>6) throw new IllegalArgumentException("每次網頁搜尋不可超過 6 次。");
        policy=new FallbackPolicy(extra,related,maxSearches,300,required,score,
            Duration.ofSeconds(Math.max(webTimeout,aiTimeout)),Duration.ofSeconds(totalTimeout));
        snapshots=new FallbackSearchCache<>(Duration.ofSeconds(cacheSeconds),capacity,Clock.systemUTC());
        catalog=ResultVerifier.Catalog.load(popular,database);
        // Synthetic identities exist only when an explicitly selected fixture needs them.
        // Use B's existing scope-filtered credits; do not register animation/reality credits.
        if(people instanceof FixturePersonCreditsSource || ai instanceof FixtureAiSuggester) {
            var fixtures=new ActorSeriesFinder(new FixturePersonCreditsSource());
            for(long person:List.of(800001L,800002L,800003L)) for(var series:fixtures.seriesOf(person)) {
                catalog.add(series.tmdbTvId(),series.name());
                catalog.add(series.tmdbTvId(),series.originalName());
            }
        }
    }

    public SearchResponse search(String query,int limit,ResultCategory category,Long personId) {
        String normalized=processor.normalize(query);
        if (Objects.toString(query,"").replaceAll("[0-9]\\x{FE0F}?\\x{20E3}", "").codePoints().noneMatch(Character::isLetterOrDigit))
            return new SearchResponse(query,"EMPTY_QUERY","請輸入劇名、角色或演員名。",List.of());
        if(query.length()>300 || normalized.length()>300) return new SearchResponse(query,"QUERY_TOO_LONG","請使用 300 字以內的查詢。",List.of());
        if(personId!=null && personId<=0) return new SearchResponse(query,"INVALID_PERSON_ID","演員 ID 必須是正整數。",List.of());
        var selection = personId == null ? characterHints.resolve(query, catalog, animationHints)
            : new CharacterHints.Selection(query, List.of(), false);
        String effective = selection.query();
        var loaded=snapshots.get(processor.normalize(effective)+"\u0000"+personId,() -> run(effective,personId),response ->
            !Set.of("PROVIDER_ERROR","TIMEOUT","INTERRUPTED","LIMIT_REACHED","INVALID_SELECTION","CATALOG_EXPIRED").contains(response.status()));
        var response=loaded.value();
        var results=response.results().stream().filter(r -> category==null || r.result().category()==category)
            .limit(Math.max(1,Math.min(50,limit))).toList();
        var candidates=response.aiCandidates().stream().map(c -> new AiCandidateResult(c.candidate(),c.label(),
            c.results().stream().filter(r -> category==null || r.result().category()==category).toList(),c.participation()))
            .filter(c -> !c.results().isEmpty()).toList();
        var d=loaded.hit() ? new SearchDiagnostics(0,0,0,1,true,0) : response.diagnostics();
        String status=category!=null && results.isEmpty() && response.status().endsWith("RESULTS") ? "NO_RESULTS" : response.status();
        String baseMessage=results.isEmpty() && !response.outOfScope().isEmpty() && !response.results().isEmpty()
            ? OutOfScopeCollector.EMPTY_MESSAGE:response.message();
        String message=baseMessage+(loaded.hit()?"（重用尚未到期的搜尋快照，未發出新的網頁請求。）":"");
        if (!effective.equals(query)) {
            message = (selection.actor()
                ? "演員「"+query+"」→《"+effective+"》，已改用劇名搜尋。"
                : "「"+query+"」對應《"+effective+"》的角色，已改用劇名搜尋。") + message;
        }
        return new SearchResponse(query,status,message,results,candidates,response.aiNotice(),response.trace(),response.actor(),d,response.seriesCandidates(),response.relatedKeywords(),response.outOfScope(),selection.hints());
    }

    private SearchResponse local(String q) {
        if(popular.isPresent()) {
            var r=popular.get().search(q,50,null);
            return new SearchResponse(r.query(),r.status(),r.message(),r.results().stream()
                .map(row -> new ScoredSearchResult(catalog.localResult(row.result()),row.score())).toList(),
                r.aiCandidates(),r.aiNotice(),r.trace(),r.actor(),r.diagnostics(),r.seriesCandidates(),r.relatedKeywords());
        }
        if(curated.isPresent()) return curated.get().search(q,50,null);
        var rows=local==null ? List.<SearchResult>of() : local.search(processor.normalize(q));
        return new SearchResponse(q,rows.isEmpty()?"NO_LIVE_SEARCH":"LOCAL_DEMO_RESULTS",
            rows.isEmpty()?"沒有符合的本地文件；"+web.emptyNotice():"本地虛構示範資料；不是即時網頁結果。來源與日期未評分，S/F 為 0。",
            new RankingAlgorithm().rank(new ResultMerger().deduplicate(rows),50));
    }

    private SearchResponse run(String query,Long selected) {
        var webCalls=new AtomicInteger(); var aiCalls=new AtomicInteger(); var tmdbCalls=new AtomicInteger(); var hits=new AtomicInteger();
        var problem=new java.util.concurrent.atomic.AtomicReference<String>();
        TmdbClient scopedTmdb=tmdb instanceof HttpTmdbClient http ? http.withRequestObserver(tmdbCalls::addAndGet) : tmdb;
        PersonCreditsSource scopedPeople=people instanceof TmdbPersonCreditsSource http ? http.withRequestObserver(tmdbCalls::addAndGet) : people;
        // Live instances are request-scoped so concurrent searches never share measuring state.
        var actors=people instanceof TmdbPersonCreditsSource ? new ActorSearchAdapter(scopedPeople,catalog)
            : new ActorSearchAdapter(scopedPeople,catalog,actorRecognizer,actorFinder);
        var verifier=new ResultVerifier(catalog,scopedTmdb);
        var extensions=new OutOfScopeCollector();
        var initial=local(query);
        if(initial.status().equals("CATALOG_EXPIRED")) return initial;
        Set<Long> localKnown=catalog.ids(query);
        if(web instanceof NoOpWebSearchClient) {
            var actor=localKnown.isEmpty()?actors.recognize(query,selected):ActorSearchResult.empty();
            return new SearchResponse(query,actor.status().equals("UNAVAILABLE")?"PROVIDER_ERROR":initial.status(),
                actor.status().equals("UNAVAILABLE")?actor.message():initial.message(),initial.results(),List.of(),null,
                List.of(),actor,new SearchDiagnostics(0,0,tmdbCalls.get(),0,false,0));
        }
        SeriesChoices.Selection choice=null;
        if(localKnown.size()!=1 && selected==null) try { choice=SeriesChoices.resolve(query,scopedTmdb,catalog); }
        catch(TmdbAccessException e) {
            return new SearchResponse(query,"PROVIDER_ERROR","影集辨識服務暫時無法使用（"+e.reason()+"），未重試。",List.of(),List.of(),null,
                List.of(),ActorSearchResult.empty(),new SearchDiagnostics(0,0,tmdbCalls.get(),0,false,0));
        }
        if(choice!=null && choice.ambiguous()) return new SearchResponse(query,"AMBIGUOUS",SeriesChoices.message(choice),List.of(),List.of(),null,
            List.of(new Trace(Stage.DONE,query,0,"先選擇同名影集，未呼叫網頁搜尋或 AI。")),ActorSearchResult.empty(),
            new SearchDiagnostics(0,0,tmdbCalls.get(),0,false,0),choice.candidates());
        final Long chosenId=choice==null || choice.verified()==null?null:choice.verified().id();
        final String engineQuery=chosenId==null?query:choice.query();
        Set<Long> known=chosenId==null?localKnown:Set.of(chosenId);
        if(chosenId!=null) for(var c:choice.candidates()) {
            verifier.addIdentity(c.tvId(),c.title(),c.firstAirDate());
            verifier.addIdentity(c.tvId(),c.originalTitle(),c.firstAirDate());
        }
        var actorState=new java.util.concurrent.atomic.AtomicReference<>(ActorSearchResult.empty());
        Recognition recognition=known.size()>1?Recognition.AMBIGUOUS:known.size()==1?Recognition.RECOGNIZED:Recognition.UNRECOGNIZED;
        WebSearchClient webOnly=(term,max) -> {
            var outcome=web.searchOutcome(term,50);
            webCalls.addAndGet(outcome.requests()); if(outcome.cacheHit()) hits.incrementAndGet();
            if(outcome.failed()) { problem.set(outcome.problem()); throw new IllegalStateException("網頁搜尋無法使用。"); }
            return outcome.results();
        };
        WebSearchClient search=(term,max) -> {
            var localRows=local(term).results().stream().map(ScoredSearchResult::result).toList();
            var raw=webOnly.search(term,max);
            extensions.fetched(raw);
            var rows=new ArrayList<>(localRows); rows.addAll(raw);
            return new ResultMerger().deduplicate(rows);
        };
        var ports=new FallbackPorts(search,aliases,term -> {
            if(known.isEmpty()) {
                var found=actors.recognize(query,selected); actorState.set(found);
                if(found.status().equals("UNAVAILABLE") || found.status().equals("INVALID_SELECTION")) {
                    problem.set(found.message()); throw new IllegalStateException("演員資料無法使用。");
                }
                // The actor's credit carries TMDB's first-air date, which separates same-title works.
                found.series().forEach(s -> { verifier.addIdentity(s.tmdbTvId(),s.name(),s.firstAirDate());
                    verifier.addIdentity(s.tmdbTvId(),s.originalName(),s.firstAirDate()); });
            }
            return recognition;
        },term -> actors.matches(),
            (context,row) -> {
                try {
                    boolean accepted=verifier.verify(chosenId==null?context:
                        new VerificationQuery(context.originalQuery(),context.query(),context.stage(),chosenId),row);
                    if(!accepted) extensions.unverified(row);
                    return accepted;
                }
                catch(TmdbAccessException e) { problem.set("影集驗證暫時無法使用。"); throw e; }
            },(name,candidate) -> actors.participation(candidate,verifier),new AiFallbackAdapter(ai,aiCalls::addAndGet,problem::set));
        // Only C's filtered extensions may cross from this extra web lookup into the response.
        if (broadenScope) ports = ports.withBroadenSearch((term,max) ->
            extensions.mediaFirst(webOnly.search(term,max)));
        var outcome=new FallbackEngine(policy,ports).search(new Request(engineQuery,null,known.isEmpty(),50));
        var actor=actorState.get();
        var formal=new ArrayList<SearchResult>(); outcome.results().forEach(r -> formal.add(verifier.verifiedResult(r.result())));
        // Self-authored demo documents stay explicitly synthetic, never evidence for a real TV identity.
        initial.results().stream().map(ScoredSearchResult::result).filter(r -> r.source().equals("LOCAL_DEMO")).forEach(formal::add);
        // A provider error must not hide usable local candidates that C could not inspect after an exception.
        if(outcome.status()==Status.PROVIDER_ERROR || outcome.status()==Status.TIMEOUT)
            initial.results().stream().map(ScoredSearchResult::result)
                .filter(r -> verifier.verify(new VerificationQuery(query,query,Stage.ORIGINAL,null),r)).map(verifier::verifiedResult).forEach(formal::add);
        var candidates=outcome.aiCandidates().stream().map(c -> new AiCandidateResult(c.query(),c.label(),c.results().stream().map(row -> new ScoredSearchResult(verifier.verifiedResult(row.result()),row.score())).toList(),
            actor.selectedPersonId()==null?"":c.participation().label())).toList();
        String message=outcome.message()+(problem.get()==null?"":" "+problem.get());
        if(formal.stream().anyMatch(r -> r.source().startsWith("BRAVE") || r.source().startsWith("TAVILY"))) message+=" "+web.resultNotice();
        else if(formal.isEmpty() && candidates.isEmpty() && problem.get()==null)
            message+=" "+(web.sampleQueries().isEmpty()?"本次未取得通過作品驗證的網頁。":web.emptyNotice());
        var traces=new ArrayList<>(outcome.trace().stream().map(t -> t.stage()==Stage.AI_SUGGEST && ai instanceof FixtureAiSuggester
                && t.message().startsWith("已請 AI 建議一次")
            ? new Trace(t.stage(),t.query(),t.verifiedResults(),"[假資料] 離線 AI 候選，仍須搜尋驗證；未呼叫真實 AI 服務。")
            : t.stage()==Stage.AI_SUGGEST && t.message().startsWith("已請 AI 建議一次")
                && aiCalls.get()==0 && !(ai instanceof FixtureAiSuggester)
            ? new Trace(t.stage(),t.query(),t.verifiedResults(),"未送出 AI 請求（未啟用、無金鑰或額度不足）。") : t).toList());
        // C's verification port is boolean, so pending (same title, no distinguishing evidence) is reported here.
        var pendingReasons=verifier.pendingReasons();
        pendingReasons.forEach(reason -> traces.add(new Trace(Stage.VERIFY,query,0,"待確認，未列入正式結果："+reason)));
        if(!pendingReasons.isEmpty()) message+=" 有網頁因同名作品或證據不足待確認，未列入正式結果。";
        extensions.broadened(outcome.extensions());
        var outOfScope=extensions.results(formal,candidates);
        if(formal.isEmpty() && !outOfScope.isEmpty()) message=OutOfScopeCollector.EMPTY_MESSAGE
            +(problem.get()==null?"":" "+problem.get());
        String status=actor.status().equals("INVALID_SELECTION")?"INVALID_SELECTION"
            :outcome.status()==Status.NO_RESULTS && !formal.isEmpty()?"LOCAL_DEMO_RESULTS":outcome.status().name();
        return new SearchResponse(query,status,message,
            new RankingAlgorithm().rank(new ResultMerger().deduplicate(formal),50),candidates,
            candidates.isEmpty()?(outcome.status()==Status.PROVIDER_ERROR?"服務未連接，略過 AI 補救。":null)
                :(ai instanceof FixtureAiSuggester?"[假資料] 離線 AI 候選，未呼叫真實 AI 服務。":"")
                    +"AI 推測與正式結果分開顯示；參演狀態以資料來源確認。",traces,actor,
            new SearchDiagnostics(webCalls.get(),aiCalls.get(),tmdbCalls.get(),hits.get(),false,outcome.searchCalls()),List.of(),List.of(),outOfScope);
    }
}
