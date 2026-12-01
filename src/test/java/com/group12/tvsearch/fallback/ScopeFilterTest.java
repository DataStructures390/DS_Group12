package com.group12.tvsearch.fallback;

import com.group12.tvsearch.model.ResultCategory;
import com.group12.tvsearch.model.SearchResult;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.*;

class ScopeFilterTest {
    private final ScopeFilter filter = new ScopeFilter();

    private static SearchResult result(String title, String snippet, ResultCategory category) {
        return new SearchResult("https://discussion.example/page", "[假資料] " + title,
                snippet, "TEST_FIXTURE", category, 100, 100, 0, 0);
    }

    static Stream<String> inScopeTitles() {
        return Stream.of("Breaking Bad（電視劇）", "Harbor Lights（电视剧）", "虛構劇 真人影集",
                "虛構劇 連續劇", "虛構劇 连续剧", "虛構劇 迷你劇", "虛構劇 迷你剧",
                "Harbor Lights (TV series)", "Harbor Lights (miniseries)",
                "Harbor Lights — live-action series");
    }

    @ParameterizedTest(name = "保留：{0}")
    @MethodSource("inScopeTitles")
    void keepsTenExplicitSeriesTitles(String title) {
        var decision = filter.evaluate(result(title, "", ResultCategory.SERIES_INFORMATION));
        assertEquals(ScopeFilter.Action.KEEP, decision.action());
        assertEquals(ScopeFilter.Reason.SERIES_LABEL, decision.reason());
    }

    static Stream<Arguments> outOfScopeTitles() {
        return Stream.of(
                Arguments.of("家有仙妻（2005年電影）", ScopeFilter.Reason.MOVIE_LABEL),
                Arguments.of("Harbor Lights (2020 film)", ScopeFilter.Reason.MOVIE_LABEL),
                Arguments.of("進擊的巨人（動畫）", ScopeFilter.Reason.ANIMATION_LABEL),
                Arguments.of("Harbor Lights (animated TV series)", ScopeFilter.Reason.ANIMATION_LABEL),
                Arguments.of("虛構節目（綜藝節目）", ScopeFilter.Reason.VARIETY_LABEL),
                Arguments.of("虛構節目（综艺节目）", ScopeFilter.Reason.VARIETY_LABEL),
                Arguments.of("Harbor Lights (reality show)", ScopeFilter.Reason.REALITY_LABEL),
                Arguments.of("Harbor Lights 遊戲攻略", ScopeFilter.Reason.GAME_LABEL),
                Arguments.of("Breaking Bad 周邊商品購買", ScopeFilter.Reason.PRODUCT_LABEL),
                Arguments.of("Harbor Lights 商品售價", ScopeFilter.Reason.PRODUCT_LABEL));
    }

    @ParameterizedTest(name = "排除：{0}")
    @MethodSource("outOfScopeTitles")
    void excludesTenExplicitOutOfScopeTitles(String title, ScopeFilter.Reason reason) {
        var decision = filter.evaluate(result(title, "", ResultCategory.SERIES_INFORMATION));
        assertEquals(ScopeFilter.Action.EXCLUDE, decision.action());
        assertEquals(reason, decision.reason());
        assertFalse(decision.reason().message().isBlank());
    }

    static Stream<String> discussions() {
        return Stream.of("Breaking Bad 大結局心得", "老白最後的選擇", "這集看完睡不著");
    }

    @ParameterizedTest(name = "保留待確認的討論：{0}")
    @MethodSource("discussions")
    void doesNotDiscardDiscussionsWithoutExplicitTypeLabels(String title) {
        var decision = filter.evaluate(result(title, "", ResultCategory.COMMUNITY_DISCUSSION));
        assertEquals(ScopeFilter.Action.REVIEW, decision.action());
        assertEquals(ScopeFilter.Reason.DISCUSSION_NEEDS_CONTEXT, decision.reason());
    }

    @Test void incidentalMovieAndAnimationWordsDoNotExcludeASeries() {
        var row = result("真人影集：電影感很強，片頭動畫很美", "", ResultCategory.PROFESSIONAL_REVIEW);
        assertEquals(ScopeFilter.Action.KEEP, filter.evaluate(row).action());
    }

    @Test void explicitConflictingLabelsRequireReviewInsteadOfAnArbitraryWinner() {
        var row = result("家有仙妻（電視劇）與家有仙妻（電影）比較", "", ResultCategory.SERIES_INFORMATION);
        var decision = filter.evaluate(row);
        assertEquals(ScopeFilter.Action.REVIEW, decision.action());
        assertEquals(ScopeFilter.Reason.CONFLICTING_LABELS, decision.reason());
    }

    @Test void movieDiscussionIsNotAutomaticallyTrustedBecauseOfItsCategory() {
        var row = result("家有仙妻（電影）心得", "", ResultCategory.COMMUNITY_DISCUSSION);
        assertEquals(ScopeFilter.Action.EXCLUDE, filter.evaluate(row).action());
    }

    @Test void unknownPagesAndUnrelatedFruitAreNotConfirmedAsSeries() {
        for (String title : new String[] {"Harbor Lights", "芒果的營養成分", "進擊的巨人"}) {
            var decision = filter.evaluate(result(title, "", ResultCategory.SERIES_INFORMATION));
            assertEquals(ScopeFilter.Action.REVIEW, decision.action());
            assertEquals(ScopeFilter.Reason.INSUFFICIENT_EVIDENCE, decision.reason());
        }
    }

    @Test void snippetMentionsDoNotRelabelTheSubjectOfAnUnknownPage() {
        var row = result("Harbor Lights", "曾與動畫、電影及真人影集比較。", ResultCategory.SERIES_INFORMATION);
        assertEquals(ScopeFilter.Action.REVIEW, filter.evaluate(row).action());
    }

    @Test void handlesFullWidthEnglishAndNullSnippetWithoutChangingTheResult() {
        var row = result("Ｈａｒｂｏｒ Ｌｉｇｈｔｓ （ＴＶ ＳＥＲＩＥＳ）", null,
                ResultCategory.SERIES_INFORMATION);
        assertEquals(ScopeFilter.Action.KEEP, filter.evaluate(row).action());
        assertNull(row.snippet());
        assertEquals(100, row.keywordRelevance());
    }

    @Test void aSeparateEnglishSeriesLabelMakesAMovieComparisonAmbiguous() {
        var row = result("Harbor Lights (TV series) compared with Harbor Lights (film)", "",
                ResultCategory.PROFESSIONAL_REVIEW);
        assertEquals(ScopeFilter.Reason.CONFLICTING_LABELS, filter.evaluate(row).reason());
        assertEquals(ScopeFilter.Action.REVIEW, filter.evaluate(row).action());
    }

    @Test void aParentheticalMentionOfFilmIsNotNecessarilyATypeLabel() {
        for (String title : new String[] {"Harbor Lights (not a film)", "Harbor Lights (film studies)"}) {
            assertEquals(ScopeFilter.Action.REVIEW,
                    filter.evaluate(result(title, "", ResultCategory.SERIES_INFORMATION)).action());
        }
    }

    static Stream<Arguments> summaryTypes() {
        return Stream.of(
                Arguments.of("《Harbor Lights》是一部電影。", ScopeFilter.Action.EXCLUDE),
                Arguments.of("本作為一部动画影集。", ScopeFilter.Action.EXCLUDE),
                Arguments.of("本節目是綜藝節目。", ScopeFilter.Action.EXCLUDE),
                Arguments.of("本節目是實境節目。", ScopeFilter.Action.EXCLUDE),
                Arguments.of("本作是電子遊戲。", ScopeFilter.Action.EXCLUDE),
                Arguments.of("本頁是商品購買頁。", ScopeFilter.Action.EXCLUDE),
                Arguments.of("《Harbor Lights》是一部真人影集。", ScopeFilter.Action.KEEP),
                Arguments.of("本作為迷你劇。", ScopeFilter.Action.KEEP),
                Arguments.of("Harbor Lights is a film.", ScopeFilter.Action.EXCLUDE),
                Arguments.of("This work is an animated TV series.", ScopeFilter.Action.EXCLUDE),
                Arguments.of("Harbor Lights is a live-action series.", ScopeFilter.Action.KEEP),
                Arguments.of("THIS WORK IS A MINISERIES.", ScopeFilter.Action.KEEP));
    }

    @ParameterizedTest(name = "摘要：{0} → {1}")
    @MethodSource("summaryTypes")
    void identifiesExplicitSummarySelfDescriptions(String summary, ScopeFilter.Action expected) {
        var decision = filter.evaluate(result("Harbor Lights", summary, ResultCategory.SERIES_INFORMATION));
        assertEquals(expected, decision.action());
        assertTrue(decision.reason().name().startsWith("SUMMARY_"));
    }

    static Stream<String> ambiguousSummaries() {
        return Stream.of("這篇影評比較電影與真人影集。", "《另一部作品》是一部電影。",
                "本作不是電影。", "This work is not a film.", "有人說本作是一部電影。",
                "例如：本作是一部電影。", "Harbor Lights is not a film.",
                "這裡引用一句話：Harbor Lights is a film.", "本作可能是電影。",
                "This work is a film?", "本作是電影嗎？", "本作是電影與影集的比較文章。",
                "This work is a film and TV series comparison.", "", "   ");
    }

    @ParameterizedTest(name = "不能據此分類：{0}")
    @MethodSource("ambiguousSummaries")
    void doesNotTreatNegationComparisonsOrOtherWorksAsSelfDescriptions(String summary) {
        assertEquals(ScopeFilter.Action.REVIEW,
                filter.evaluate(result("Harbor Lights", summary, ResultCategory.SERIES_INFORMATION)).action());
    }

    @Test void titleSeriesAndSummaryMovieConflict() {
        var row = result("Harbor Lights（電視劇）", "本作是一部電影。", ResultCategory.SERIES_INFORMATION);
        var decision = filter.evaluate(row);
        assertEquals(ScopeFilter.Action.REVIEW, decision.action());
        assertEquals(ScopeFilter.Reason.CONFLICTING_EVIDENCE, decision.reason());
    }

    @Test void titleMovieAndSummarySeriesConflict() {
        var row = result("Harbor Lights（電影）", "本作是真人影集。", ResultCategory.SERIES_INFORMATION);
        assertEquals(ScopeFilter.Action.REVIEW, filter.evaluate(row).action());
    }

    @Test void conflictingSelfDescriptionsInSummaryNeedReview() {
        var row = result("Harbor Lights", "本作是電影。本作是真人影集。", ResultCategory.SERIES_INFORMATION);
        assertEquals(ScopeFilter.Reason.CONFLICTING_EVIDENCE, filter.evaluate(row).reason());
        assertEquals(ScopeFilter.Action.REVIEW, filter.evaluate(row).action());
    }

    @Test void summaryCannotResolveAnExistingTitleComparison() {
        var row = result("家有仙妻（電視劇）與家有仙妻（電影）比較", "本作是真人影集。",
                ResultCategory.PROFESSIONAL_REVIEW);
        assertEquals(ScopeFilter.Action.REVIEW, filter.evaluate(row).action());
    }

    @Test void aDiscussionCanUseItsSummaryWithoutNeedingTheSeriesTitleInItsHeading() {
        var row = result("老白最後的選擇", "本劇是真人影集。", ResultCategory.COMMUNITY_DISCUSSION);
        assertEquals(ScopeFilter.Action.KEEP, filter.evaluate(row).action());
    }

    @Test void laterSentenceCanDescribeTheSubjectWhileOtherWorksAreIgnored() {
        var row = result("Harbor Lights", "《另一部作品》是一部電影。本作是真人影集。",
                ResultCategory.SERIES_INFORMATION);
        assertEquals(ScopeFilter.Action.KEEP, filter.evaluate(row).action());
    }

    @Test void agreeingSummaryDoesNotChangeAnExplicitTitleDecision() {
        var row = result("Harbor Lights（電視劇）", "本作是真人影集。", ResultCategory.SERIES_INFORMATION);
        assertEquals(ScopeFilter.Reason.SERIES_LABEL, filter.evaluate(row).reason());
        assertEquals(ScopeFilter.Action.KEEP, filter.evaluate(row).action());
    }
}
