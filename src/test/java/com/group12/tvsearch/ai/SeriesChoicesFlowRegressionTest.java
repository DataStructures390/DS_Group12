package com.group12.tvsearch.ai;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.person.*;
import com.group12.tvsearch.sources.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** All identities/credits below are synthetic; no service or database is accessed. */
class SeriesChoicesFlowRegressionTest {
    private final AtomicInteger ai=new AtomicInteger(), peopleCalls=new AtomicInteger(), details=new AtomicInteger();
    private final PersonCreditsSource people=new PersonCreditsSource() {
        public List<PersonCandidate> searchPerson(String q) {
            peopleCalls.incrementAndGet();
            return q.equals("Fixture Performer") ? List.of(new PersonCandidate(990001,"[假資料] Fixture Performer",List.of("Fixture Performer"),"Acting",1)) : List.of();
        }
        public List<TvCredit> tvCredits(long id) {
            return List.of(new TvCredit(990010,"[假資料] Actor Drama","[假資料] Actor Drama",List.of(18),"2020-01-01","[假資料] lead",10));
        }
    };
    private TmdbClient tmdb(String title,int count,Set<Long> allowed,boolean complete) {
        return new TmdbClient() {
            public Optional<Series> resolveSeries(String q) { return Optional.empty(); }
            public Candidates seriesCandidates(String q) {
                assertEquals(title,q);
                return new Candidates(java.util.stream.LongStream.range(990100,990100+count)
                    .mapToObj(id -> new SeriesCandidate(id,title,title,"US","2020-01-01")).toList(),complete);
            }
            public Optional<Series> resolveSeriesById(long id) {
                details.incrementAndGet();
                return allowed.contains(id)?Optional.of(new Series(id,title,"US","tmdb:tv:"+id)):Optional.empty();
            }
        };
    }
    private FallbackIntegration integration(TmdbClient tmdb) throws Exception {
        WebSearchClient web=(q,n) -> q.equals("[假資料] actor drama") ? java.util.stream.IntStream.range(0,3)
            .mapToObj(i -> new SearchResult("https://review.example/actor/"+i,"[假資料] Actor Drama (2020 TV series)",
                "[假資料] 真人劇情影集評論","TAVILY",ResultCategory.SERIES_INFORMATION,100,100,80,0)).toList():List.of();
        return new FallbackIntegration(web,tmdb,people,new ActorRecognizer(people,q -> false),new ActorSeriesFinder(people),
            q -> { ai.incrementAndGet(); return new AiSuggestionOutcome(List.of(),null,true); },q -> List.of(),
            Optional.empty(),Optional.empty(),null,"unused",300,256,1,2,6,3,45,5,10,60);
    }
    @Test void unlistedPerformerStillUsesActorWorksAfterAnEmptyTvLookup() throws Exception {
        var r=integration(tmdb("Fixture Performer",0,Set.of(),true)).search("Fixture Performer",5,null,null);
        assertEquals("ONE_ACTOR",r.actor().status()); assertEquals(990001,r.actor().selectedPersonId());
        assertEquals(3,r.results().size()); assertEquals(0,ai.get()); assertEquals(1,peopleCalls.get());
        assertTrue(r.trace().stream().anyMatch(t -> t.stage().name().equals("ACTOR")));
    }
    @Test void aSingleOutOfScopeNameDoesNotSuppressAi() throws Exception {
        for(String query:List.of("獄方","芒果")) {
            var r=integration(tmdb(query,1,Set.of(),true)).search(query,5,null,null);
            assertNotEquals("AMBIGUOUS",r.status()); assertTrue(r.seriesCandidates().isEmpty());
            assertEquals(1,r.diagnostics().aiRequests());
        }
        assertEquals(2,ai.get()); assertEquals(2,details.get());
    }
    @Test void multipleOutOfScopeNamesMustNotBlockActorOrAi() throws Exception {
        for(String query:List.of("獄方","芒果")) {
            var r=integration(tmdb(query,2,Set.of(),true)).search(query,5,null,null);
            assertNotEquals("AMBIGUOUS",r.status()); assertTrue(r.seriesCandidates().isEmpty());
            assertEquals(1,r.diagnostics().aiRequests());
        }
        assertEquals(2,ai.get());
    }
    @Test void outOfScopeNamesDoNotPreventUnlistedActorRecognition() throws Exception {
        var r=integration(tmdb("Fixture Performer",2,Set.of(),true)).search("Fixture Performer",5,null,null);
        assertEquals("ONE_ACTOR",r.actor().status()); assertEquals(3,r.results().size()); assertEquals(0,ai.get());
    }
    @Test void onlyTheInScopeCandidateCanBecomeTheChosenIdentity() {
        var r=SeriesChoices.resolve("芒果",tmdb("芒果",2,Set.of(990101L),true),new ResultVerifier.Catalog());
        assertFalse(r.ambiguous()); assertEquals(990101,r.verified().id()); assertEquals(1,r.candidates().size());
        assertEquals(2,details.get());
    }
    @Test void anIncompletePageWithNoEligibleChoicesStillAllowsAi() throws Exception {
        var r=integration(tmdb("芒果",2,Set.of(),false)).search("芒果",5,null,null);
        assertTrue(r.seriesCandidates().isEmpty()); assertEquals(1,r.diagnostics().aiRequests());
    }
    @Test void incompleteSearchStillCannotAutoSelectAnInScopeCandidate() {
        var r=SeriesChoices.resolve("芒果",tmdb("芒果",2,Set.of(990101L),false),new ResultVerifier.Catalog());
        assertTrue(r.ambiguous()); assertNull(r.verified()); assertEquals(1,r.candidates().size());
    }
}
