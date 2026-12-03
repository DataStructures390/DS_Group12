package com.group12.tvsearch.ranking;
import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.sources.TavilyResultMapper;
import java.time.Clock;
import org.junit.jupiter.api.Test;
class KeywordWeightRegressionTest {
    @Test void fullCoverageStillRewardsAdditionalOccurrences() {
        double previous=-1;
        for(long w:new long[]{5,10,26,30,50,103}) {
            double score=KeywordFrequency.scale(100,w);
            assertTrue(score>previous,"W="+w+", K="+score); previous=score;
        }
    }
    @Test void missingRawContentUsesTheSameEnabledFormulaWithZeroBodyMatches() {
        String json="{\"results\":[{\"title\":\"[假資料] Dark\",\"url\":\"https://review.example/a\"}]}";
        var row=new TavilyResultMapper(Clock.systemUTC(),true).map(json,"dark","TAVILY").get(0);
        assertNotNull(row.keywordEvidence()); assertEquals(0,row.keywordEvidence().bodyMatches());
        assertEquals(80.5,row.keywordRelevance());
        assertEquals(100,new TavilyResultMapper(Clock.systemUTC(),false).map(json,"dark","TAVILY").get(0).keywordRelevance());
    }
    @Test void historicalReportWeightsProduceDistinctScoresAtFullCoverage() {
        long[] weights={50,103,26,10,30}; double[] expected={97.9,99.9,93.2,84.8,94.4};
        for(int i=0;i<weights.length;i++) assertEquals(expected[i],KeywordFrequency.scale(100,weights[i]));
    }
}
