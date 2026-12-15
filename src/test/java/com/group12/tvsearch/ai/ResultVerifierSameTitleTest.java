package com.group12.tvsearch.ai;

import static org.junit.jupiter.api.Assertions.*;

import com.group12.tvsearch.fallback.FallbackTypes.*;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.sources.NoOpTmdbClient;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Same-title, year and general-entry regressions. Written first against the boolean verify()
 * so they fail on the old verifier; all pages are [假資料] on .example or a URL shape only.
 */
class ResultVerifierSameTitleTest {
    private static SearchResult page(String url, String title, String snippet) {
        return new SearchResult(url, title, snippet, "TAVILY", ResultCategory.SERIES_INFORMATION, 100, 100, 70, 0);
    }

    /** The Office: 2316 (US, 2005) and 2996 (UK, 2001) share the title. */
    private static ResultVerifier office() {
        var catalog = new ResultVerifier.Catalog();
        catalog.add(2316, "The Office");
        catalog.add(2996, "The Office");
        catalog.addYear(2316, 2005);
        catalog.addYear(2996, 2001);
        return new ResultVerifier(catalog, new NoOpTmdbClient());
    }

    private static VerificationQuery usOffice() {
        return new VerificationQuery("The Office", "The Office", Stage.ACTOR, 2316L);
    }

    @Test void sameTitleWithConflictingPremiereYearIsRejected() {
        assertFalse(office().verify(usOffice(),
            page("https://review.example/uk", "[假資料] The Office (2001 TV series) 心得", "")));
    }

    @Test void sameTitleWithoutDistinguishingEvidenceIsNotFormal() {
        assertFalse(office().verify(usOffice(),
            page("https://review.example/x", "[假資料] The Office 心得", "[假資料] 很好看")));
    }

    @Test void articleAndReviewDatesAreNotPremiereYears() {
        // 2005 appears only as a posting date and a review year: still no identity evidence.
        assertFalse(office().verify(usOffice(), page("https://review.example/y",
            "[假資料] The Office review 2005", "[假資料] Posted 2005-06-01. 2005 年最佳評論")));
    }

    @Test void dictionaryEntriesNeverPass() {
        var catalog = new ResultVerifier.Catalog();
        catalog.add(70523, "Dark");
        var verifier = new ResultVerifier(catalog, new NoOpTmdbClient());
        var q = new VerificationQuery("Dark", "Dark", Stage.ORIGINAL, null);
        assertFalse(verifier.verify(q, page("https://www.merriam-webster.com/dictionary/dark",
            "[假資料] Dark Definition & Meaning", "[假資料] dark: devoid of light")));
        assertFalse(verifier.verify(q, page("https://en.wiktionary.org/wiki/dark", "[假資料] dark", "")));
    }

    @Test void decisionsCarryVerdictAndReason() {
        var verifier = office();
        var match = verifier.decide(usOffice(), page("https://review.example/us", "[假資料] The Office (2005) 心得", ""));
        assertEquals(ResultVerifier.Verdict.PASS, match.verdict());
        var phrase = verifier.decide(usOffice(), page("https://review.example/us2", "[假資料] The Office 介紹",
            "[假資料] 是2005年首播的美國電視劇"));
        assertEquals(ResultVerifier.Verdict.PASS, phrase.verdict());
        var english = verifier.decide(usOffice(), page("https://review.example/us3", "[假資料] The Office",
            "[假資料] The series premiered on March 24, 2005"));
        assertEquals(ResultVerifier.Verdict.PASS, english.verdict());
        var conflict = verifier.decide(usOffice(), page("https://review.example/uk", "[假資料] The Office（2001年英國電視劇）", ""));
        assertEquals(ResultVerifier.Verdict.REJECT, conflict.verdict());
        assertTrue(conflict.reason().contains("首播年份不符"), conflict.reason());
        var unknown = verifier.decide(usOffice(), page("https://review.example/x", "[假資料] The Office 心得", ""));
        assertEquals(ResultVerifier.Verdict.PENDING, unknown.verdict());
        assertTrue(unknown.reason().contains("同名作品"), unknown.reason());
        assertEquals(List.of("同名作品，網頁沒有首播年份或 TV ID 可區別（review.example）"), verifier.pendingReasons());
    }

    @Test void tmdbIdDecidesSameTitleBeforeAnyYear() {
        var verifier = office();
        assertEquals(ResultVerifier.Verdict.PASS,
            verifier.decide(usOffice(), page("https://www.themoviedb.org/tv/2316-the-office", "[假資料] The Office", "")).verdict());
        var other = verifier.decide(usOffice(), page("https://www.themoviedb.org/tv/2996", "[假資料] The Office (2005)", ""));
        assertEquals(ResultVerifier.Verdict.REJECT, other.verdict());
        assertTrue(other.reason().contains("TV ID"));
    }

    @Test void yearsComeFromActorCreditsWhenCatalogHasNone() {
        var catalog = new ResultVerifier.Catalog();
        catalog.add(2316, "The Office");
        catalog.add(2996, "The Office");
        var verifier = new ResultVerifier(catalog, new NoOpTmdbClient());
        assertEquals(ResultVerifier.Verdict.PENDING,
            verifier.decide(usOffice(), page("https://review.example/a", "[假資料] The Office (2005)", "")).verdict());
        verifier.addIdentity(2316, "The Office", "2005-03-24");
        assertEquals(ResultVerifier.Verdict.PASS,
            verifier.decide(usOffice(), page("https://review.example/a", "[假資料] The Office (2005)", "")).verdict());
    }

    @Test void uniqueTitleStillPassesAndConflictingPremiereRejects() {
        var catalog = new ResultVerifier.Catalog();
        catalog.add(1396, "Breaking Bad");
        catalog.addYear(1396, 2008);
        var verifier = new ResultVerifier(catalog, new NoOpTmdbClient());
        var q = new VerificationQuery("Breaking Bad", "Breaking Bad", Stage.ORIGINAL, null);
        assertTrue(verifier.verify(q, page("https://review.example/a", "[假資料] Breaking Bad 心得", "[假資料] 2019 年重看")));
        assertFalse(verifier.verify(q, page("https://review.example/b", "[假資料] Breaking Bad (2023 TV series)", "")));
        assertTrue(verifier.pendingReasons().isEmpty());
    }

    @Test void seriesArticlesOnEncyclopediasStillPass() {
        var catalog = new ResultVerifier.Catalog();
        catalog.add(70523, "Dark");
        catalog.add(70523, "暗黑");
        var verifier = new ResultVerifier(catalog, new NoOpTmdbClient());
        var q = new VerificationQuery("Dark", "Dark", Stage.ORIGINAL, null);
        assertTrue(verifier.verify(q, page("https://en.wikipedia.org/wiki/Dark_(TV_series)", "[假資料] Dark (TV series) - Wikipedia", "")));
        assertTrue(verifier.verify(new VerificationQuery("暗黑", "暗黑", Stage.ORIGINAL, null),
            page("https://zh.wikipedia.org/wiki/x", "[假資料] 暗黑 - 維基百科", "[假資料] 是一部德國電視劇")));
    }

    @Test void ambiguousQueryIsPendingNotPassed() {
        var verifier = office();
        var d = verifier.decide(new VerificationQuery("The Office", "The Office", Stage.ORIGINAL, null),
            page("https://review.example/z", "[假資料] The Office (2005)", ""));
        assertEquals(ResultVerifier.Verdict.PENDING, d.verdict());
    }

    @Test void premiereYearExtractionIgnoresDates() {
        assertEquals(java.util.Set.of(), ResultVerifier.premiereYears("the office review 2005 posted 2005-06-01", List.of("the office")));
        assertEquals(java.util.Set.of(2001), ResultVerifier.premiereYears("the office (uk, 2001) 心得", List.of("the office")));
        assertEquals(java.util.Set.of(2017), ResultVerifier.premiereYears("是2017年首播的一部臺灣電視劇集", List.of("x")));
        assertEquals(java.util.Set.of(2008), ResultVerifier.premiereYears("首播日期:2008-01-20", List.of("x")));
    }

    @org.junit.jupiter.api.io.TempDir java.nio.file.Path temporary;

    @Test void catalogReadsStoredFirstAirYearsWithoutCreatingFiles() throws Exception {
        var db = temporary.resolve("popular.sqlite");
        try (var c = java.sql.DriverManager.getConnection("jdbc:sqlite:" + db); var s = c.createStatement()) {
            s.execute("CREATE TABLE tmdb_basic (series_id INTEGER, display_title TEXT, original_language TEXT, first_air_date TEXT, fetched_at TEXT)");
            s.execute("INSERT INTO tmdb_basic VALUES (2316,'[假資料] The Office','en','2005-03-24','x'),(2996,'[假資料] The Office','en','','x')");
        }
        var catalog = new ResultVerifier.Catalog();
        ResultVerifier.Catalog.loadYears(catalog, db.toString());
        assertEquals(2005, catalog.year(2316).getAsInt());
        assertTrue(catalog.year(2996).isEmpty());
        var missing = temporary.resolve("missing.sqlite");
        ResultVerifier.Catalog.loadYears(catalog, missing.toString());
        assertFalse(java.nio.file.Files.exists(missing));
        var empty = temporary.resolve("old.sqlite");
        try (var c = java.sql.DriverManager.getConnection("jdbc:sqlite:" + empty)) { c.createStatement().execute("CREATE TABLE other (x)"); }
        ResultVerifier.Catalog.loadYears(catalog, empty.toString());
    }

    @Test void generalEncyclopediaEntriesWithoutSeriesMarkerNeverPass() {
        var catalog = new ResultVerifier.Catalog();
        catalog.add(70523, "Dark");
        var verifier = new ResultVerifier(catalog, new NoOpTmdbClient());
        assertFalse(verifier.verify(new VerificationQuery("Dark", "Dark", Stage.ORIGINAL, null),
            page("https://en.wikipedia.org/wiki/Darkness", "[假資料] Dark - Wikipedia",
                "[假資料] Darkness is the absence of light")));
    }

    @Test void generalEntriesCannotPassEvenIfTheyMentionTheShow() {
        var catalog = new ResultVerifier.Catalog();
        catalog.add(70523,"Dark");
        var verifier = new ResultVerifier(catalog,new NoOpTmdbClient());
        var q = new VerificationQuery("Dark","Dark",Stage.ORIGINAL,null);
        for (String title : List.of("Dark (disambiguation)", "Dark Synonyms & Antonyms", "Dark 消歧義"))
            assertFalse(verifier.verify(q,page("https://reference.example/entry","[假資料] "+title,"Dark (2017 TV series)")));
        assertFalse(verifier.verify(q,page("https://en.wikipedia.org/wiki/Dark_%28disambiguation%29",
            "[假資料] Dark","2017 TV series")));
        assertFalse(verifier.verify(q,page("https://www.thesaurus.com/browse/dark","[假資料] Dark","TV series")));
    }

    @Test void singleWordNeedsWorkEvidenceOnWebPages() {
        var catalog = new ResultVerifier.Catalog();
        catalog.add(70523,"Dark");
        catalog.addYear(70523,2017);
        var verifier = new ResultVerifier(catalog,new NoOpTmdbClient());
        var q = new VerificationQuery("Dark","Dark",Stage.ORIGINAL,null);
        assertFalse(verifier.verify(q,page("https://review.example/a","[假資料] Dark","")));
        assertTrue(verifier.verify(q,page("https://review.example/a","[假資料] Dark (2017)","")));
        assertTrue(verifier.verify(q,page("https://review.example/title/abc","[假資料] Dark","")));
        assertTrue(verifier.verify(q,page("https://review.example/a","[假資料] Dark","Season 2 episode 3")));
    }
}
