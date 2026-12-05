package com.group12.tvsearch.ai;
import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.sources.*;
import com.group12.tvsearch.person.*;
import com.group12.tvsearch.model.*;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;

/** Synthetic identities and loopback TMDB only; no real service. */
class YourHonorRegressionTest {
    private HttpServer server;
    private HttpTmdbClient tmdb;
    private volatile String overrideBody=null;
    private volatile int pages=1;
    private volatile int status=200;
    private volatile String detailType="Scripted", detailGenre="Drama";
    private final AtomicInteger metadata=new AtomicInteger(), web=new AtomicInteger(), ai=new AtomicInteger();
    @BeforeEach void start() throws Exception {
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/search/tv",e -> {
            metadata.incrementAndGet();
            byte[] bytes=("""
                {"total_pages":%d,"results":[
                {"id":9002018,"name":"Your Honor","original_name":"Your Honor","origin_country":["KR"],"first_air_date":"2018-07-25","genre_ids":[18]},
                {"id":9002020,"name":"Your Honor","original_name":"Your Honor","origin_country":["US"],"first_air_date":"2020-12-06","genre_ids":[18]}]}
                """.formatted(pages)).getBytes(StandardCharsets.UTF_8);
            if(overrideBody!=null) bytes=overrideBody.getBytes(StandardCharsets.UTF_8);
            e.sendResponseHeaders(status,bytes.length); e.getResponseBody().write(bytes); e.close();
        });
        server.createContext("/tv/",e -> {
            metadata.incrementAndGet();
            long id=Long.parseLong(e.getRequestURI().getPath().substring(4));
            String country=(id==9002018 || id==9002022)?"KR":"US";
            byte[] bytes=("{\"id\":"+id+",\"original_name\":\"Your Honor\",\"origin_country\":[\""+country+"\"],\"type\":\""+detailType+"\",\"genres\":[{\"name\":\""+detailGenre+"\"}]}").getBytes(StandardCharsets.UTF_8);
            e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);e.close();
        });
        server.start();
        tmdb=new HttpTmdbClient(HttpClient.newHttpClient(),URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/"),"synthetic-token",Duration.ofSeconds(2));
    }
    @AfterEach void stop() { server.stop(0); }
    private FallbackIntegration integration() throws Exception {
        PersonCreditsSource people=new PersonCreditsSource() {
            public List<PersonCandidate> searchPerson(String q) { return List.of(); }
            public List<TvCredit> tvCredits(long id) { return List.of(); }
        };
        return new FallbackIntegration((q,n) -> { web.incrementAndGet(); return List.of(
            new SearchResult("https://review.example/2018","[假資料] Your Honor (2018 TV series)","[假資料] Korean drama","TAVILY",ResultCategory.SERIES_INFORMATION,100,100,80,0),
            new SearchResult("https://review.example/2020","[假資料] Your Honor (2020 TV series)","[假資料] US drama","TAVILY",ResultCategory.SERIES_INFORMATION,100,100,80,0)); },
            tmdb,people,new ActorRecognizer(people,q -> false),new ActorSeriesFinder(people),
            q -> { ai.incrementAndGet(); return new AiSuggestionOutcome(List.of("Your Honor"),null,true); },
            q -> List.of(),Optional.empty(),Optional.empty(),null,"unused",300,256,1,2,6,3,45,5,10,60);
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"Scripted,Animation", "Reality,Reality", "Talk Show,Talk", "Documentary,Documentary", "News,News", "Unknown,Drama"})
    void actualTmdbScopeChecksRemoveAllNonDramaChoicesAndAllowAi(String type,String genre) throws Exception {
        detailType=type; detailGenre=genre;
        var response=integration().search("Your Honor",5,null,null);
        assertNotEquals("AMBIGUOUS",response.status()); assertTrue(response.seriesCandidates().isEmpty());
        assertEquals(1,ai.get()); assertEquals(1,response.diagnostics().aiRequests());
        assertEquals(3,metadata.get());
    }
    @Test void uncataloguedSameTitleShouldReturnAnAmbiguousChoiceInsteadOfAnEmptySearch() throws Exception {
        var response=integration().search("Your Honor",5,null,null);
        assertEquals("AMBIGUOUS",response.status());
        assertTrue(response.message().contains("2018")); assertTrue(response.message().contains("2020"));
        assertEquals(3,metadata.get()); assertEquals(0,web.get()); assertEquals(0,ai.get());
    }
    @Test void missingCatalogIdentityIsRejectedBeforeAnySameTitlePendingRule() {
        var verifier=new ResultVerifier(new ResultVerifier.Catalog(),new NoOpTmdbClient());
        var row=new SearchResult("https://review.example/2020","[假資料] Your Honor (2020 TV series)","[假資料] drama","TAVILY",ResultCategory.SERIES_INFORMATION,100,100,80,0);
        var d=verifier.decide(new com.group12.tvsearch.fallback.FallbackTypes.VerificationQuery("Your Honor","Your Honor",com.group12.tvsearch.fallback.FallbackTypes.Stage.ORIGINAL,null),row);
        assertEquals(ResultVerifier.Verdict.REJECT,d.verdict()); assertTrue(verifier.pendingReasons().isEmpty());
    }

    @Test void candidatesRemainAvailableOnTheCachedAmbiguousResponse() throws Exception {
        var service=integration(); var first=service.search("Your Honor",5,null,null);
        assertEquals(2,first.seriesCandidates().size());
        assertEquals("Your Honor (2018 KR)",first.seriesCandidates().get(0).selectionQuery());
        assertEquals("Your Honor (2020 US)",first.seriesCandidates().get(1).selectionQuery());
        var warm=service.search("Your Honor",5,null,null);
        assertTrue(warm.diagnostics().snapshotHit()); assertEquals(first.seriesCandidates(),warm.seriesCandidates());
        assertEquals(3,metadata.get()); assertEquals(0,warm.diagnostics().tmdbRequests());
    }
    @Test void choosingAYearAndCountryReturnsOnlyThatRemakeAndDoesNotCallAi() throws Exception {
        var service=integration(); var response=service.search("Your Honor (2020 US)",5,null,null);
        assertEquals("RESULTS",response.status()); assertEquals(1,response.results().size());
        assertTrue(response.results().get(0).result().url().endsWith("2020"));
        assertEquals(9002020L,response.results().get(0).result().seriesId());
        var warm=service.search("Your Honor (2020 US)",1,ResultCategory.SERIES_INFORMATION,null);
        assertTrue(warm.diagnostics().snapshotHit()); assertEquals(9002020L,warm.results().get(0).result().seriesId());
        assertEquals(3,metadata.get()); assertEquals(0,ai.get()); assertTrue(web.get()<=6);
    }
    @Test void wrongQualifierReturnsChoicesInsteadOfGuessing() throws Exception {
        var response=integration().search("Your Honor (2020 KR)",5,null,null);
        assertEquals("AMBIGUOUS",response.status()); assertEquals(2,response.seriesCandidates().size());
        assertEquals(3,metadata.get()); assertEquals(0,web.get()); assertEquals(0,ai.get());
    }
    @Test void truncatedCandidateSearchNeverSelectsAWork() throws Exception {
        pages=2;
        var response=integration().search("Your Honor (2020 US)",5,null,null);
        assertEquals("AMBIGUOUS",response.status()); assertEquals(2,response.seriesCandidates().size());
        assertEquals(3,metadata.get()); assertEquals(0,web.get());
    }
    @Test void upstreamFailureIsReportedWithoutRetryOrAiFallback() throws Exception {
        status=503;
        var response=integration().search("Your Honor",5,null,null);
        assertEquals("PROVIDER_ERROR",response.status());
        assertEquals(1,metadata.get()); assertEquals(0,web.get()); assertEquals(0,ai.get());
        assertFalse(response.message().contains("synthetic-token"));
    }
    @Test void localCollisionAndQualifiedChoiceNeedNoMetadataRequest() {
        var c=new ResultVerifier.Catalog(); c.add(9002018,"Your Honor"); c.addYear(9002018,2018);
        c.add(9002020,"Your Honor"); c.addYear(9002020,2020);
        var ambiguous=SeriesChoices.resolve("Your Honor",new NoOpTmdbClient(),c);
        assertTrue(ambiguous.ambiguous()); assertEquals(2,ambiguous.candidates().size());
        var chosen=SeriesChoices.resolve("Your Honor (2020)",new NoOpTmdbClient(),c);
        assertFalse(chosen.ambiguous()); assertEquals(9002020,chosen.verified().id());
        assertEquals(0,metadata.get());
    }
    @Test void chosenRemakeStillRequiresDistinguishingEvidenceWhenPageHasNoYear() {
        var verifier=new ResultVerifier(new ResultVerifier.Catalog(),new NoOpTmdbClient());
        verifier.addIdentity(9002018,"Your Honor","2018-07-25"); verifier.addIdentity(9002020,"Your Honor","2020-12-06");
        var row=new SearchResult("https://review.example/unknown","[假資料] Your Honor","[假資料] review","TAVILY",ResultCategory.SERIES_INFORMATION,100,100,80,0);
        var query=new com.group12.tvsearch.fallback.FallbackTypes.VerificationQuery("Your Honor","Your Honor",com.group12.tvsearch.fallback.FallbackTypes.Stage.ORIGINAL,9002020L);
        assertEquals(ResultVerifier.Verdict.PENDING,verifier.decide(query,row).verdict());
    }

    @Test void publicApiShowsChoicesAndAcceptsTheDisplayedSelectionText() throws Exception {
        var integration=integration();
        com.group12.tvsearch.service.SearchService service=(query,limit) -> integration.search(query,limit,null,null);
        var mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(new com.group12.tvsearch.controller.SearchController(service)).build();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/search").param("q","Your Honor"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.status").value("AMBIGUOUS"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.seriesCandidates.length()").value(2))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.seriesCandidates[1].selectionQuery").value("Your Honor (2020 US)"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/search").param("q","Your Honor (2020 US)"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.status").value("RESULTS"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.results[0].result.url").value("https://review.example/2020"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.results[0].result.seriesId").value(9002020))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.diagnostics.aiRequests").value(0));
    }
    @Test void aNonExactTitleDoesNotBecomeAnIdentityCandidate() {
        overrideBody="{\"total_pages\":1,\"results\":[{\"id\":9003000,\"name\":\"Your Honor Review\"}]}";
        assertTrue(tmdb.seriesCandidates("Your Honor").items().isEmpty());
    }
    @Test void malformedCandidateMetadataFailsWithoutEchoingTheBody() {
        for(String tail:List.of("\"first_air_date\":\"2020-99-99\"","\"origin_country\":[\"USA\"]")) {
            overrideBody="{\"total_pages\":1,\"results\":[{\"id\":9002020,\"name\":\"Your Honor\","+tail+"}]}";
            var error=assertThrows(TmdbAccessException.class,() -> tmdb.seriesCandidates("Your Honor"));
            assertEquals(TmdbAccessException.Reason.MALFORMED_RESPONSE,error.reason());
            assertFalse(error.getMessage().contains("Your Honor"));
        }
    }
    @Test void sameYearInDifferentCountriesStillNeedsACountryChoice() throws Exception {
        overrideBody="{\"total_pages\":1,\"results\":[{\"id\":9002021,\"name\":\"Your Honor\",\"first_air_date\":\"2020-01-01\",\"origin_country\":[\"US\"]},"
            +"{\"id\":9002022,\"name\":\"Your Honor\",\"first_air_date\":\"2020-02-01\",\"origin_country\":[\"KR\"]}]}";
        var response=integration().search("Your Honor (2020)",5,null,null);
        assertEquals("AMBIGUOUS",response.status()); assertEquals(2,response.seriesCandidates().size());
        assertEquals(3,metadata.get()); assertEquals(0,web.get());
    }
    @Test void aResolvedWrongIdCannotTurnAChoiceIntoVerifiedResults() {
        TmdbClient wrong=new TmdbClient() {
            public Optional<Series> resolveSeries(String q) { throw new AssertionError("legacy resolver must not select remakes"); }
            public Candidates seriesCandidates(String q) { return new Candidates(List.of(new SeriesCandidate(9002020,"Your Honor","Your Honor","US","2020-12-06")),true); }
            public Optional<Series> resolveSeriesById(long id) { return Optional.of(new Series(9002018,"Your Honor","US","")); }
        };
        var error=assertThrows(TmdbAccessException.class,() -> SeriesChoices.resolve("Your Honor",wrong,new ResultVerifier.Catalog()));
        assertEquals(TmdbAccessException.Reason.ID_MISMATCH,error.reason());
    }
}
