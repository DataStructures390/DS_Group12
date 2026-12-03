package com.group12.tvsearch.ranking;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
class KeywordFrequencyTest {
    @Test void weightedOccurrencesAreCountedInsteadOfPresence() {
        var x=KeywordFrequency.calculate("dark","[假資料] dark dark","dark","[假資料] dark dark dark");
        // Full coverage already reaches the ceiling; the evidence keeps the real counts.
        assertEquals(100,x.score()); assertEquals(2,x.evidence().titleMatches());
        assertEquals(1,x.evidence().snippetMatches()); assertEquals(3,x.evidence().bodyMatches());
        assertEquals(16,x.evidence().weightedTotal());
    }
    @Test void unicodeNormalizationWordBoundariesAndRepeatedQueryTerms() {
        var x=KeywordFrequency.calculate("ＤＡＲＫ dark","dark darkness dark","dark","dark");
        assertEquals(100,x.score()); assertEquals(2,x.evidence().titleMatches());
        assertEquals(14,x.evidence().weightedTotal());
    }
    @Test void cjkTermsAreCountedAsWholeQueryWordsWithoutBigramDoubleCounting() {
        var x=KeywordFrequency.calculate("絕命毒師","[假資料] 絕命毒師","絕命毒師 絕命毒師","絕命毒師 絕命毒師 絕命毒師");
        assertEquals(100,x.score()); assertEquals(3,x.evidence().bodyMatches());
        assertEquals(14,x.evidence().weightedTotal());
    }
    @Test void bodyOnlyBonusSaturatesAtHalfTheHeadroomButEvidenceKeepsTheActualTotal() {
        var x=KeywordFrequency.calculate("dark","","","dark ".repeat(200));
        assertEquals(50,x.score()); assertEquals(200,x.evidence().weightedTotal());
        assertEquals(0,KeywordFrequency.calculate("",null,null,null).score());
    }
    @Test void scaleFormulaMatchesTheDocumentedConstants() {
        // 50 + 50 * 0.5 * (1 - e^-1) = 65.8 at weightedTotal = SATURATION.
        assertEquals(65.8,KeywordFrequency.scale(50,20));
        assertEquals(50,KeywordFrequency.scale(50,0));
        assertEquals(100,KeywordFrequency.scale(100,1000));
        assertEquals(0,KeywordFrequency.scale(Double.NaN,0));
        assertEquals(100,KeywordFrequency.scale(150,0));
    }
}
