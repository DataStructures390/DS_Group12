package com.group12.tvsearch.fallback;

import com.group12.tvsearch.model.ResultCategory;
import com.group12.tvsearch.model.SearchResult;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/** Offline title/summary screening. KEEP is a heuristic, never a verified series identity. */
public final class ScopeFilter {
    public enum Action { KEEP, EXCLUDE, REVIEW }

    public enum Reason {
        SERIES_LABEL("標題有影集類型標示，仍需確認是否與查詢相關。"),
        MOVIE_LABEL("標題明確標示為電影。"),
        ANIMATION_LABEL("標題明確標示為動畫。"),
        VARIETY_LABEL("標題明確標示為綜藝節目。"),
        REALITY_LABEL("標題明確標示為實境節目。"),
        GAME_LABEL("標題明確標示為遊戲或攻略。"),
        PRODUCT_LABEL("標題明確標示為商品交易頁。"),
        SUMMARY_SERIES("摘要自述為影集，仍需確認作品身分與查詢相關性。"),
        SUMMARY_MOVIE("摘要自述為電影。"),
        SUMMARY_ANIMATION("摘要自述為動畫。"),
        SUMMARY_VARIETY("摘要自述為綜藝節目。"),
        SUMMARY_REALITY("摘要自述為實境節目。"),
        SUMMARY_GAME("摘要自述為電子遊戲。"),
        SUMMARY_PRODUCT("摘要自述為商品交易頁。"),
        CONFLICTING_EVIDENCE("標題與摘要或摘要內的類型線索互相矛盾，保留待確認。"),
        CONFLICTING_LABELS("標題同時涉及影集與範圍外類型，保留待確認。"),
        DISCUSSION_NEEDS_CONTEXT("討論標題缺少明確類型，保留待確認，不因缺少劇名而刪除。"),
        INSUFFICIENT_EVIDENCE("標題資訊不足，保留待確認；不能視為已驗證影集結果。");

        private final String message;
        Reason(String message) { this.message = message; }
        public String message() { return message; }
    }

    public record Decision(Action action, Reason reason) {}
    private record Rule(Pattern pattern, Reason reason) {}

    private static final Pattern SERIES = Pattern.compile(
            "真人影集|電視劇|电视剧|連續劇|连续剧|迷你劇|迷你剧"
            + "|\\b(?:live[- ]action (?:tv )?series|tv series|television series|miniseries|mini-series)\\b");
    private static final List<Rule> EXCLUSIONS = List.of(
            rule("\\((?:\\d{4}\\s*年?\\s*)?(?:電影|电影|film)\\)|\\[(?:電影|电影|film)\\]", Reason.MOVIE_LABEL),
            rule("\\((?:動畫|动画)(?:影集|剧集|電影|电影)?\\)"
                    + "|\\((?:anime|animated)(?: (?:tv )?(?:series|film))?\\)"
                    + "|\\[(?:動畫|动画|anime)\\]|\\b(?:anime|animated) (?:tv )?series\\b", Reason.ANIMATION_LABEL),
            rule("綜藝節目|综艺节目|\\bvariety show\\b", Reason.VARIETY_LABEL),
            rule("實境節目|实境节目|真人秀|\\breality (?:tv |television )?(?:show|series)\\b", Reason.REALITY_LABEL),
            rule("遊戲攻略|游戏攻略|\\((?:電子遊戲|电子游戏|video game)\\)", Reason.GAME_LABEL),
            rule("周邊商品購買|周边商品购买|商品售價|商品售价|\\b(?:buy merchandise|merchandise for sale)\\b", Reason.PRODUCT_LABEL));

    private static Rule rule(String expression, Reason reason) {
        return new Rule(Pattern.compile(expression), reason);
    }

    public Decision evaluate(SearchResult result) {
        Objects.requireNonNull(result, "result");
        String title = normalize(result.title());
        Decision heading = evaluateTitle(title, result.category());
        Decision summary = evaluateSummary(title, normalize(result.snippet()));
        if (summary == null || heading.reason() == Reason.CONFLICTING_LABELS) return heading;
        if (summary.action() == Action.REVIEW || (heading.action() != Action.REVIEW
                && heading.action() != summary.action()))
            return new Decision(Action.REVIEW, Reason.CONFLICTING_EVIDENCE);
        return heading.action() == Action.REVIEW ? summary : heading;
    }

    private Decision evaluateTitle(String title, ResultCategory category) {
        for (Rule rule : EXCLUSIONS) {
            var match = rule.pattern().matcher(title);
            if (match.find()) {
                // "animated TV series" is out of scope; a separate "TV series" label may
                // instead indicate a comparison of different works and needs human review.
                if (SERIES.matcher(match.replaceAll(" ")).find())
                    return new Decision(Action.REVIEW, Reason.CONFLICTING_LABELS);
                return new Decision(Action.EXCLUDE, rule.reason());
            }
        }
        if (SERIES.matcher(title).find()) return new Decision(Action.KEEP, Reason.SERIES_LABEL);
        return new Decision(Action.REVIEW, category == ResultCategory.COMMUNITY_DISCUSSION
                ? Reason.DISCUSSION_NEEDS_CONTEXT : Reason.INSUFFICIENT_EVIDENCE);
    }

    private static final Pattern SENTENCES = Pattern.compile("(?<=[。！？!?])\\s*|[\\r\\n]+|(?<=\\.)\\s+");
    private static final Pattern DESCRIPTION = Pattern.compile(
            "^(.+?)(?:是|為|为|\\s+is\\s+)(?:一部|一齣|一出|an?\\s+)?(.+)$");
    private static final Pattern UNCERTAIN = Pattern.compile(
            "比較|比较|不確定|不确定|可能|\\b(?:comparison|compared|possibly|maybe|not)\\b");
    private static final Set<String> SELF = Set.of("本作", "本片", "本劇", "本剧", "本節目", "本节目",
            "本頁", "本页", "該作品", "该作品", "this work", "this film", "this series", "this show", "this page");
    private static final String TYPE_END = "(?=$|[\\s,，;；:：.。!?！？])";
    private static final List<Rule> SUMMARY_TYPES = List.of(
            type("動畫影集|动画影集|动画剧集|動畫|动画|(?:anime|animated) (?:tv )?series", Reason.SUMMARY_ANIMATION),
            type("電影|电影|(?:feature )?film|movie", Reason.SUMMARY_MOVIE),
            type("綜藝節目|综艺节目|variety show", Reason.SUMMARY_VARIETY),
            type("實境節目|实境节目|真人秀|reality (?:tv )?(?:show|series)", Reason.SUMMARY_REALITY),
            type("電子遊戲|电子游戏|video game", Reason.SUMMARY_GAME),
            type("商品購買頁|商品购买页|merchandise for sale", Reason.SUMMARY_PRODUCT),
            type("真人影集|電視劇|电视剧|迷你劇|迷你剧|連續劇|连续剧"
                    + "|live[- ]action (?:tv )?series|tv series|television series|mini-?series", Reason.SUMMARY_SERIES));

    private static Rule type(String expression, Reason reason) {
        return rule("^(?:" + expression + ")" + TYPE_END, reason);
    }

    /** Only sentence-initial self-descriptions count; mentions of another work do not. */
    private Decision evaluateSummary(String title, String snippet) {
        String workTitle = title.replaceFirst("^\\[假資料\\]\\s*", "");
        boolean series = false;
        Reason excluded = null;
        for (String sentence : SENTENCES.split(snippet)) {
            String text = sentence.trim();
            if (text.endsWith("?") || text.endsWith("？") || UNCERTAIN.matcher(text).find()) continue;
            var clause = DESCRIPTION.matcher(text);
            if (!clause.matches()) continue;
            String subject = clause.group(1).trim();
            if (!SELF.contains(subject) && !subject.equals(workTitle)
                    && !subject.equals("《" + workTitle + "》")) continue;
            for (Rule rule : SUMMARY_TYPES) {
                if (rule.pattern().matcher(clause.group(2).trim()).find()) {
                    if (rule.reason() == Reason.SUMMARY_SERIES) series = true;
                    else excluded = rule.reason();
                    break;
                }
            }
        }
        if (series && excluded != null) return new Decision(Action.REVIEW, Reason.CONFLICTING_EVIDENCE);
        if (series) return new Decision(Action.KEEP, Reason.SUMMARY_SERIES);
        return excluded == null ? null : new Decision(Action.EXCLUDE, excluded);
    }

    private static String normalize(String text) {
        return text == null ? "" : Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).trim();
    }
}
