package com.group12.tvsearch.ai;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.sources.*;
import com.group12.tvsearch.fallback.FallbackTypes.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;

class ResultSeriesIdentityTest {
    private SearchResult row(String title) { return new SearchResult("https://review.example/page","[假資料] "+title,
        "[假資料] 真人影集欄位","TAVILY",ResultCategory.SERIES_INFORMATION,100,100,20,0); }
    private ResultVerifier verifier() {
        var catalog=new ResultVerifier.Catalog(); catalog.add(990001,"[假資料] 清晨計畫");
        return new ResultVerifier(catalog,new NoOpTmdbClient());
    }
    @Test void passBindsItsIdWithoutChangingTheSharedProviderObjectOrRankingEvidence() {
        var verifier=verifier(); var row=row("清晨計畫");
        assertTrue(verifier.verify(new VerificationQuery("[假資料] 清晨計畫","[假資料] 清晨計畫",Stage.ORIGINAL,null),row));
        var bound=verifier.verifiedResult(row);
        assertEquals(990001,bound.seriesId()); assertNull(row.seriesId());
        assertEquals(row.withSeriesId(990001L),bound);
    }
    @Test void aTitleUrlOrPreviouslySuppliedIdIsNotEvidenceAndUnknownRowsRemainNull() {
        var verifier=verifier(); var row=row("清晨計畫").withSeriesId(123L);
        assertNull(verifier.verifiedResult(row).seriesId());
        assertFalse(verifier.verify(new VerificationQuery("unknown","unknown",Stage.ORIGINAL,null),row));
        assertNull(verifier.verifiedResult(row).seriesId());
    }
    @Test void anUnresolvedAiCandidateRemainsNull() {
        var verifier=verifier(); var row=row("不存在的候選");
        assertFalse(verifier.verify(new VerificationQuery("hint","[假資料] 不存在的候選",Stage.VERIFY,null),row));
        assertNull(verifier.verifiedResult(row).seriesId());
    }
    @Test void pendingSameTitleDoesNotAssignTheSelectedId() {
        var catalog=new ResultVerifier.Catalog(); catalog.add(990001,"[假資料] 清晨計畫"); catalog.add(990002,"[假資料] 清晨計畫");
        var verifier=new ResultVerifier(catalog,new NoOpTmdbClient());
        var row=row("清晨計畫");
        assertFalse(verifier.verify(new VerificationQuery("q","[假資料] 清晨計畫",Stage.ORIGINAL,990002L),row));
        assertNull(verifier.verifiedResult(row).seriesId());
    }
    @Test void conflictingPassesForTheSameRowStayUnidentified() {
        var catalog=new ResultVerifier.Catalog(); catalog.add(990001,"[假資料] 清晨計畫"); catalog.add(990002,"[假資料] 深夜計畫");
        var verifier=new ResultVerifier(catalog,new NoOpTmdbClient()); var row=row("清晨計畫 [假資料] 深夜計畫");
        for(long id:List.of(990001L,990002L)) assertTrue(verifier.verify(new VerificationQuery("q","q",Stage.ACTOR,id),row));
        assertNull(verifier.verifiedResult(row).seriesId());
    }
    @Test void bothLegacyConstructorsSerializeAnExplicitNullAndFullCopiesKeepAllFields() throws Exception {
        var row=row("清晨計畫");
        var full=new SearchResult(row.url(),row.title(),row.snippet(),row.source(),row.category(),100,100,20,0,
            new PageContent(row.url(),row.title(),"[假資料] text"),2,"q",new KeywordEvidence(1,0,1,6));
        assertNull(row.seriesId()); assertNull(full.seriesId());
        var json=new ObjectMapper().valueToTree(full);
        assertTrue(json.has("seriesId")); assertTrue(json.path("seriesId").isNull());
        var bound=full.withSeriesId(990001L);
        assertEquals(full.pageContent(),bound.pageContent()); assertEquals(2,bound.originalRank());
        assertEquals(full.keywordEvidence(),bound.keywordEvidence());
    }
}
