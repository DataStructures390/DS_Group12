package com.group12.tvsearch.ranking;
import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.sources.TavilyResultMapper;
import com.group12.tvsearch.model.*;
import java.time.Clock;
import java.util.*;
import org.junit.jupiter.api.Test;
class KeywordScaleTest {
    @Test void fullTitleHitsKeepUsefulCoverageWeightWithoutPinningKAtOneHundred() {
        assertEquals(80.5,KeywordFrequency.calculate("dark","[假資料] Dark","","").score());
        assertTrue(KeywordFrequency.calculate("dark","[假資料] Dark","","dark dark dark").score()>80.5);
    }
    @Test void moreBodyOccurrencesRaiseKWithinTheSaturatingRange() {
        double previous=-1;
        for(int n:new int[]{0,1,3,10,30,100}) {
            double k=KeywordFrequency.calculate("dark","[假資料] dark","","dark ".repeat(n)).score();
            assertTrue(k>previous); assertTrue(k<=100); previous=k;
        }
    }
    @Test void completeCoverageBeatsHalfCoverageEvenWithAKeywordStuffedBody() {
        assertTrue(KeywordFrequency.scale(100,5)>KeywordFrequency.scale(50,10000));
        assertEquals(25,KeywordFrequency.scale(0,10000));
    }
    @Test void completeTitleAtWFiveStillPassesTheFortyFiveThresholdWithoutSourceOrFreshnessPoints() {
        double k=KeywordFrequency.scale(100,5);
        var ranker=new RankingAlgorithm();
        var title=new SearchResult("https://review.example/a","[假資料] Dark","","TAVILY",ResultCategory.SERIES_INFORMATION,k,100,0,0);
        assertEquals(66.225,ranker.score(title),0.000001); assertTrue(ranker.score(title)>=45);
        var snippetOnly=new SearchResult("https://review.example/b","[假資料] review","","TAVILY",ResultCategory.SERIES_INFORMATION,k,0,0,0);
        assertTrue(ranker.score(snippetOnly)<45); // K alone never promises that every page passes.
    }
    @Test void frequencyReordersEquallyCoveredPagesWhileOriginalRanksRemainTraceable() {
        String body="{\"results\":[{\"title\":\"[假資料] Dark\",\"url\":\"https://review.example/a\"},"
            +"{\"title\":\"[假資料] Dark\",\"url\":\"https://review.example/b\",\"raw_content\":\"dark dark dark dark\"}]}";
        var rows=new TavilyResultMapper(Clock.systemUTC(),true).map(body,"dark","TAVILY");
        assertEquals(0,rows.get(0).keywordEvidence().bodyMatches());
        assertTrue(rows.get(1).keywordRelevance()>rows.get(0).keywordRelevance());
        var ranked=new RankingAlgorithm().rank(rows,2);
        assertEquals(2,ranked.get(0).result().originalRank()); assertEquals(1,ranked.get(1).result().originalRank());
    }
}
