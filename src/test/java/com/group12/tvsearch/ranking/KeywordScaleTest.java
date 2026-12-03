package com.group12.tvsearch.ranking;

import static org.junit.jupiter.api.Assertions.*;

import com.group12.tvsearch.sources.TavilyResultMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Full-page K must stay on the coverage K scale: turning page text on never lowers K. All pages are [假資料]. */
class KeywordScaleTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-03T00:00:00Z"), ZoneOffset.UTC);

    private static String json(String title, String content, String raw) {
        return "{\"results\":[{\"url\":\"https://review.example/a\",\"title\":\"" + title + "\",\"content\":\"" + content
            + "\",\"raw_content\":\"" + raw + "\"}]}";
    }

    private double k(boolean pageText, String query, String title, String content, String raw) {
        return new TavilyResultMapper(clock, pageText).map(json(title, content, raw), query, "TAVILY").get(0).keywordRelevance();
    }

    @Test void titleOnlyHitIsNotBelowCoverageK() {
        var x = KeywordFrequency.calculate("dark", "[假資料] Dark", "", "");
        assertTrue(x.score() >= 100, "title hit for a one-word query must keep coverage 100, got " + x.score());
        assertTrue(k(true, "dark", "[假資料] Dark", "", "[假資料] unrelated words") >= k(false, "dark", "[假資料] Dark", "", "x"));
    }

    @Test void turningPageTextOnNeverLowersK() {
        record Case(String query, String title, String content, String raw) {}
        for (var c : List.of(
                new Case("dark", "[假資料] Dark 心得", "[假資料] 很好看", "[假資料] dark dark dark"),
                new Case("breaking bad", "[假資料] Breaking Bad review", "[假資料] season 1", "[假資料] nothing relevant here"),
                new Case("breaking bad 心得", "[假資料] Breaking Bad", "[假資料] 劇評", "[假資料] breaking bad 心得 心得"),
                new Case("絕命毒師", "[假資料] 絕命毒師 結局", "[假資料] 討論", "[假資料] 劇情很緊湊"),
                new Case("dark season", "[假資料] Netflix review", "[假資料] dark", "[假資料] season season dark"))) {
            double off = k(false, c.query(), c.title(), c.content(), c.raw());
            double on = k(true, c.query(), c.title(), c.content(), c.raw());
            assertTrue(on >= off, c + ": on=" + on + " off=" + off);
            assertTrue(on <= 100, c + ": on=" + on);
        }
    }

    @Test void moreBodyOccurrencesRaiseKButSaturateBelowOneHundred() {
        double previous = -1;
        for (int n : new int[] {0, 1, 3, 10, 30, 200}) {
            double score = KeywordFrequency.calculate("dark season", "[假資料] dark", "", "[假資料] " + "dark ".repeat(n)).score();
            assertTrue(score >= previous, "n=" + n + " score=" + score + " previous=" + previous);
            assertTrue(score <= 100);
            previous = score;
        }
        // Half coverage (only "dark" in the title) stays clearly below a full title hit even with a huge body.
        assertTrue(previous < KeywordFrequency.calculate("dark season", "[假資料] dark season", "", "").score());
    }

    @Test void bodyOnlyMatchScoresAboveZeroButBelowATitleHit() {
        double bodyOnly = KeywordFrequency.calculate("dark", "[假資料] Netflix", "", "[假資料] dark dark dark").score();
        double titleHit = KeywordFrequency.calculate("dark", "[假資料] Dark", "", "").score();
        assertTrue(bodyOnly > 0 && bodyOnly < titleHit, "bodyOnly=" + bodyOnly + " titleHit=" + titleHit);
    }
}
