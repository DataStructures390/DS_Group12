package com.group12.tvsearch.ai;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.sources.*;
import com.group12.tvsearch.person.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class FixtureAiSuggesterTest {
    @Test void onlyDocumentedQueriesGetASyntheticCandidateWithoutAnHttpRequest() {
        var fixture=new FixtureAiSuggester();
        for(String q:List.of("獄方"," 芒果 ")) {
            var r=fixture.suggest(q);
            assertEquals(List.of("[假資料] 港口日記"),r.candidates());
            assertFalse(r.requested()); assertNull(r.problem());
        }
        assertTrue(fixture.suggest(null).candidates().isEmpty());
        assertTrue(fixture.suggest("[假資料] unknown").candidates().isEmpty());
    }
    @Test void configurationKeepsFixtureOptInAndGeminiSelectable() {
        var configuration=new AiConfiguration();
        assertInstanceOf(NoOpAiSuggester.class,configuration.aiSuggester("none","","model","minimal",10,10));
        assertInstanceOf(FixtureAiSuggester.class,configuration.aiSuggester("fixture","","model","minimal",10,10));
        assertInstanceOf(GeminiAiSuggester.class,configuration.aiSuggester("gemini","","model","minimal",10,10));
    }
    @Test void aiFixtureCanVerifyItsCandidateWithoutEnablingActorFixtures() throws Exception {
        var people=new TmdbConfiguration().personCreditsSource(new NoOpTmdbClient(),"none");
        var service=new FallbackIntegration(new TavilyWebSearchClient(TavilyFixtureTransport.fromClasspath(),new TavilyResultMapper(java.time.Clock.systemUTC()),"TAVILY_FIXTURE","[假資料]",List.of()),
            new NoOpTmdbClient(),people,new ActorRecognizer(people,q -> false),new ActorSeriesFinder(people),
            new FixtureAiSuggester(),q -> List.of(),Optional.empty(),Optional.empty(),null,"unused",0,256,1,2,6,3,45,5,10,60);
        var response=service.search("獄方",10,null,null);
        assertEquals("AI_CANDIDATES",response.status()); assertEquals(1,response.aiCandidates().size());
        assertTrue(response.trace().stream().anyMatch(t -> t.message().contains("[假資料] 離線 AI")));
        assertEquals(0,response.diagnostics().aiRequests()); assertEquals(0,response.diagnostics().tmdbRequests());
        assertTrue(people.searchPerson("[假資料] 林雨晴").isEmpty());
    }
}
