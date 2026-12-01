package com.group12.tvsearch.ai;
import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.fallback.FallbackTypes.*;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.sources.NoOpTmdbClient;
import org.junit.jupiter.api.Test;
class ResultVerifierTest {
    private SearchResult page(String url,String title) {
        return new SearchResult(url,title,"","BRAVE",ResultCategory.SERIES_INFORMATION,100,100,100,100);
    }
    @Test void unrelatedHighScoringFruitAndTrustedDomainAreNotIdentityEvidence() {
        var catalog=new ResultVerifier.Catalog(); catalog.add(1396,"Breaking Bad");
        var verifier=new ResultVerifier(catalog,new NoOpTmdbClient());
        assertFalse(verifier.verify(new VerificationQuery("芒果","芒果",Stage.ORIGINAL,null),
            page("https://www.themoviedb.org/","[假資料] 芒果水果營養")));
        assertFalse(verifier.verify(new VerificationQuery("Breaking Bad","Breaking Bad",Stage.ORIGINAL,null),
            page("https://www.themoviedb.org/","[假資料] 芒果水果營養")));
    }
    @Test void expectedIdOrKnownNameIsRequiredAndLatinNamesUseWordBoundaries() {
        var catalog=new ResultVerifier.Catalog(); catalog.add(1396,"Breaking Bad"); catalog.add(70523,"Dark");
        var verifier=new ResultVerifier(catalog,new NoOpTmdbClient());
        var q=new VerificationQuery("Breaking Bad","Breaking Bad",Stage.ORIGINAL,null);
        assertTrue(verifier.verify(q,page("https://www.themoviedb.org/tv/1396-breaking-bad","[假資料] 資訊")));
        assertFalse(verifier.verify(q,page("https://www.themoviedb.org/tv/999-other","[假資料] Breaking Bad comparison")));
        assertTrue(verifier.verify(q,page("https://review.example/a","[假資料] Breaking Bad 心得")));
        assertFalse(verifier.verify(q,page("https://review.example/a","[假資料] another series")));
        assertFalse(verifier.verify(new VerificationQuery("Dark","Dark",Stage.ORIGINAL,null),
            page("https://review.example/a","[假資料] darkness")));
    }
}
