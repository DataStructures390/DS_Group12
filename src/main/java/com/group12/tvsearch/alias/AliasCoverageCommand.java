package com.group12.tvsearch.alias;

import com.group12.tvsearch.sources.PopularCatalogStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;

/**
 * Writes coverage-summary.md (counts only, may be shared) and coverage-detail.txt (TMDB cache
 * content, stays on this computer). Offline and read-only; needs no key.
 */
public final class AliasCoverageCommand {
    private static final List<String> LANGUAGES = List.of("zh-Hant", "zh-Hans", "ja", "ko", "en");

    private AliasCoverageCommand() {}

    public static void main(String[] args) {
        if (args.length != 2) {
            System.out.println("Usage: AliasCoverageCommand <popular-database> <local-output-folder>");
            System.exit(2);
        }
        try {
            run(Path.of(args[0]), Path.of(args[1]), Clock.systemUTC());
            System.out.println("ALIAS_COVERAGE: COMPLETE; coverage-summary.md and coverage-detail.txt written");
        } catch (IllegalArgumentException e) {
            System.out.println("ALIAS_COVERAGE: " + e.getMessage());
            System.exit(2);
        } catch (Exception e) {
            // Database messages may contain local paths.
            System.out.println("ALIAS_COVERAGE: LOCAL_CONFIGURATION_OR_STORAGE_ERROR");
            System.exit(2);
        }
    }

    static void run(Path database, Path folder, Clock clock) throws Exception {
        Path output = folder.toAbsolutePath().normalize();
        for (Path p = output; p != null; p = p.getParent())
            if (Files.exists(p.resolve(".git")))
                throw new IllegalArgumentException("OUTPUT_INSIDE_GIT_REPOSITORY; choose a folder outside the project");
        var catalog = new PopularCatalogStore(database, 500, false, clock);
        var coverage = new AliasCoverage(catalog, AliasCatalog.fromClasspath());
        Files.createDirectories(output);
        Files.writeString(output.resolve("coverage-summary.md"), summary(coverage));
        Files.writeString(output.resolve("coverage-detail.txt"), detail(coverage));
    }

    /** Counts only: no series titles and no TMDB content. */
    static String summary(AliasCoverage c) {
        int total = c.series().size();
        var text = new StringBuilder("# 譯名涵蓋率與一致率摘要\n\n本機熱門影集 " + total + " 部；有 TMDB 譯名 "
            + c.titledCount() + " 部；譯名匯入未完成 " + c.notImportedCount() + " 部。\n\n## 涵蓋率\n\n"
            + "| 語言 | 只算 TMDB 翻譯 | 加上原文劇名 | 再加人工查核 | 仍缺 |\n| --- | --- | --- | --- | --- |\n");
        for (String tag : AliasCoverage.TAGS) {
            var n = c.coverage(tag);
            text.append("| %s | %s | %s | %s | %d |%n".formatted(tag, share(n.translated(), total),
                share(n.withOriginal(), total), share(n.withChecked(), total), total - n.withChecked()));
        }
        var zh = c.anyChinese();
        text.append("| 任一中文（zh-TW／zh-HK／zh-CN） | %s | %s | %s | %d |%n".formatted(share(zh.translated(), total),
            share(zh.withOriginal(), total), share(zh.withChecked(), total), total - zh.withChecked()));
        text.append("\n中文原文劇名只算進製作國家／地區對應的語言。「任一中文」代表至少有一種中文名稱，"
            + "不代表輸入台灣譯名就找得到。\n\n只有簡中名稱、沒有台灣或香港名稱的影集（含人工查核）：")
            .append(c.simplifiedOnlyCount()).append(" 部。這是簡繁轉換可能有幫助的上限；兩岸譯名不同時轉換也找不到。");
        if (c.segments().size() > 1) {
            text.append("\n\n## 分段（全球熱門與各國補抓，含人工查核）\n\n| 清單 | 部數 | 有台灣名稱 | 任一中文 |\n| --- | --- | --- | --- |");
            c.segments().forEach((name, n) -> text.append("%n| %s | %d | %s | %s |".formatted(
                "GLOBAL".equals(name) ? "全球熱門" : name + " 補抓", n[0], share(n[1], n[0]), share(n[2], n[0]))));
        }
        text.append("\n\n## 補缺漏（算涵蓋率改善，不算一致率）\n\n本機清單內 ")
            .append(c.gapFillSeriesCount()).append(" 部。因為補缺漏才有名稱的影集：");
        text.append(String.join("、", AliasCoverage.TAGS.stream().filter(tag -> c.gapFilled(tag) > 0)
            .map(tag -> tag + " " + c.gapFilled(tag) + " 部").toList()));
        if (AliasCoverage.TAGS.stream().allMatch(tag -> c.gapFilled(tag) == 0)) text.append("無");
        text.append("。\n\n## 同名風險\n\n對到多部影集的名稱 ")
            .append(c.sharedNames().size()).append(" 個。\n\n## TMDB 與標準答案的一致率\n\n標準答案的影集有 ")
            .append(c.benchmarkSeriesCount()).append(" 部在本機清單內，只比對這些；一部影集的一個語言算一筆。\n\n")
            .append("| 標準答案 | 對應 TMDB | 比對筆數 | 一致 | 只和 zh-HK 相同 | 不一致 | TMDB 沒有 | 一致率 |\n")
            .append("| --- | --- | --- | --- | --- | --- | --- | --- |\n");
        for (String language : LANGUAGES) {
            var a = c.agreement(language);
            text.append("| %s | %s | %d | %d | %s | %d | %d | %s |%n".formatted(language,
                AliasCoverage.comparedTag(language), a.compared(), a.matched(),
                language.equals("zh-Hant") ? a.hongKongOnly() : "—", a.mismatched(), a.missing(),
                a.compared() == 0 ? "—" : percent(a.matched(), a.compared())));
        }
        long original = c.comparisons().stream().filter(AliasCoverage.Comparison::usedOriginal).count();
        text.append("\n比對筆數＝一致＋只和 zh-HK 相同＋不一致；只和 zh-HK 相同不算一致，TMDB 沒有名稱的不列入比對筆數。"
            + "TMDB 翻譯空白時以同語言的原文劇名比對，共 ").append(original).append(" 筆。\n");
        return text.toString().replace("\r\n", "\n");
    }

    static String detail(AliasCoverage c) {
        var text = new StringBuilder("TMDB 快取內容，只留在本機：不提交、不互傳、不提供給 AI。\n\n[每部影集的缺漏，熱門在前]\n");
        for (var s : c.series()) {
            var missing = AliasCoverage.TAGS.stream().filter(tag -> !s.has(tag)).toList();
            text.append("%d\t%s\t缺：%s%s%n".formatted(s.id(), s.displayTitle(),
                missing.isEmpty() ? "無" : String.join("、", missing), s.imported() ? "" : "（譯名匯入未完成）"));
            for (String tag : AliasCoverage.TAGS)
                if (s.has(tag)) text.append("\t%s：%s%n".formatted(tag, String.join("／", s.names().get(tag))));
        }
        text.append("\n[同一名稱對到多部影集]\n");
        new TreeMap<>(c.sharedNames()).forEach((name, ids) ->
            text.append("%s\t%s%n".formatted(name, ids.stream().sorted().toList())));
        text.append("\n[和標準答案不一致]\n");
        for (var d : c.comparisons()) {
            if (d.verdict() == AliasCoverage.Verdict.MATCH) continue;
            String reason = switch (d.verdict()) {
                case HONG_KONG_ONLY -> "只和 zh-HK 相同";
                case TMDB_MISSING -> "TMDB 沒有";
                default -> "不一致";
            };
            text.append("%d\t%s\t%s\t%s\t人工：%s\tTMDB：%s%s%n".formatted(d.seriesId(), d.displayTitle(), d.language(),
                reason, join(d.checked()), join(d.tmdb()), d.inAlternatives() ? "\t（TMDB 其他名稱中有）" : ""));
        }
        return text.toString().replace("\r\n", "\n");
    }

    private static String join(Set<String> names) { return names.isEmpty() ? "無" : String.join("／", names); }
    private static String share(int count, int total) { return count + "（" + percent(count, total) + "）"; }
    private static String percent(int count, int total) {
        return total == 0 ? "—" : String.format(Locale.ROOT, "%.1f%%", 100.0 * count / total);
    }
}
