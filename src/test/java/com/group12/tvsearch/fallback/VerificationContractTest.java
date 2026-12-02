package com.group12.tvsearch.fallback;

import com.group12.tvsearch.ai.ResultVerifier;
import com.group12.tvsearch.model.ResultCategory;
import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.sources.NoOpTmdbClient;
import org.junit.jupiter.api.Test;
import static com.group12.tvsearch.fallback.FallbackTypes.*;
import static org.junit.jupiter.api.Assertions.*;

/** Reproduces the real verifier contract with synthetic data and no external calls. */
class VerificationContractTest {
    private ResultVerifier verifier() {
        var catalog = new ResultVerifier.Catalog();
        catalog.add(900001, "[假資料] Harbor Lights");
        return new ResultVerifier(catalog, new NoOpTmdbClient());
    }
    private SearchResult page(String url) {
        return new SearchResult(url, "[假資料] Harbor Lights", "", "TEST_FIXTURE",
                ResultCategory.SERIES_INFORMATION, 100, 100, 100, 100);
    }

    @Test void searchKeywordsAreNotInterchangeableWithCanonicalCandidateTitles() {
        var row = page("https://review.example/harbor");
        var verifier = verifier();
        assertFalse(verifier.verify(new VerificationQuery("[假資料] 模糊詞", "[假資料] Harbor Lights 影評",
                Stage.VERIFY, null), row));
        assertTrue(verifier.verify(new VerificationQuery("[假資料] 模糊詞", "[假資料] Harbor Lights",
                Stage.VERIFY, null), row));
    }

    @Test void anExpectedTvIdDoesNotPermitAnUnrelatedHighScoringPage() {
        var unrelated = new SearchResult("https://fruit.example/a", "[假資料] 芒果營養", "",
                "TEST_FIXTURE", ResultCategory.SERIES_INFORMATION, 100, 100, 100, 100);
        assertFalse(verifier().verify(new VerificationQuery("[假資料] 演員", "[假資料] Harbor Lights",
                Stage.ACTOR, 900001L), unrelated));
    }
}
