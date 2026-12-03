package com.group12.tvsearch.ranking;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
class KeywordFrequencyTest {
    @Test void weightedOccurrencesAreCountedInsteadOfPresence() {
        var x=KeywordFrequency.calculate("dark","[假資料] dark dark","dark","[假資料] dark dark dark");
        // Full coverage retains headroom for the frequency component.
        assertEquals(88.8,x.score()); assertEquals(2,x.evidence().titleMatches());
        assertEquals(1,x.evidence().snippetMatches()); assertEquals(3,x.evidence().bodyMatches());
        assertEquals(16,x.evidence().weightedTotal());
    }
    @Test void unicodeNormalizationWordBoundariesAndRepeatedQueryTerms() {
        var x=KeywordFrequency.calculate("ＤＡＲＫ dark","dark darkness dark","dark","dark");
        assertEquals(87.6,x.score()); assertEquals(2,x.evidence().titleMatches());
        assertEquals(14,x.evidence().weightedTotal());
    }
    @Test void cjkTermsAreCountedAsWholeQueryWordsWithoutBigramDoubleCounting() {
        var x=KeywordFrequency.calculate("絕命毒師","[假資料] 絕命毒師","絕命毒師 絕命毒師","絕命毒師 絕命毒師 絕命毒師");
        assertEquals(87.6,x.score()); assertEquals(3,x.evidence().bodyMatches());
        assertEquals(14,x.evidence().weightedTotal());
    }
    @Test void bodyOnlyContributionSaturatesAtOneQuarterButEvidenceKeepsTheActualTotal() {
        var x=KeywordFrequency.calculate("dark","","","dark ".repeat(200));
        assertEquals(25,x.score()); assertEquals(200,x.evidence().weightedTotal());
        assertEquals(0,KeywordFrequency.calculate("",null,null,null).score());
    }
    @Test void scaleFormulaMatchesTheDocumentedConstants() {
        // 0.75 * 50 + 0.25 * 100 * (1 - e^-1) = 53.3.
        assertEquals(53.3,KeywordFrequency.scale(50,20));
        assertEquals(37.5,KeywordFrequency.scale(50,0));
        assertEquals(100,KeywordFrequency.scale(100,1000));
        assertEquals(0,KeywordFrequency.scale(Double.NaN,0));
        assertEquals(75,KeywordFrequency.scale(150,0));
    }
}
