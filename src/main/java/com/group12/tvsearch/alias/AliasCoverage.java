package com.group12.tvsearch.alias;

import com.group12.tvsearch.model.Series;
import com.group12.tvsearch.query.QueryProcessor;
import com.group12.tvsearch.sources.PopularCatalogStore;
import com.group12.tvsearch.sources.PopularTranslationStore;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * Coverage of the local popular catalog's names and their agreement with the checked aliases.
 * Reads only; the rules are the ones recorded in docs/tasks/B-aliases-query.md on 2026-12-01.
 */
public final class AliasCoverage {
    /** TMDB tags measured, in report order; a tag without a region accepts every region. */
    public static final List<String> TAGS = List.of("zh-TW", "zh-HK", "zh-CN", "ja", "ko", "en");
    private static final String HONG_KONG = "zh-HK";
    /** The Chinese tags; "any Chinese name" means at least one of them. */
    public static final List<String> CHINESE = List.of("zh-TW", "zh-HK", "zh-CN");
    /** Checked language -> the TMDB tag it is compared with. */
    private static final Map<String, String> COMPARED = Map.of(
        "zh-Hant", "zh-TW", "zh-Hans", "zh-CN", "ja", "ja", "ko", "ko", "en", "en");

    /**
     * translated: TMDB translations only; withOriginal: plus original titles in that language;
     * withChecked: plus checked aliases. Each number is a count of series.
     */
    public record Coverage(int translated, int withOriginal, int withChecked) {}

    public enum Verdict { MATCH, HONG_KONG_ONLY, MISMATCH, TMDB_MISSING }

    /** One checked series in one language; usedOriginal: compared with the original title. */
    public record Comparison(long seriesId, String displayTitle, String language, Set<String> checked,
                             Set<String> tmdb, Verdict verdict, boolean usedOriginal, boolean inAlternatives) {}

    public record Agreement(int matched, int hongKongOnly, int mismatched, int missing) {
        public int compared() { return matched + hongKongOnly + mismatched; }
    }

    public record SeriesNames(long id, String displayTitle, Map<String, Set<String>> names, boolean imported) {
        public boolean has(String tag) { return !names.get(tag).isEmpty(); }
    }

    private final QueryProcessor processor = new QueryProcessor();
    private final List<SeriesNames> series = new ArrayList<>();
    private final Map<String, Coverage> coverage = new HashMap<>();
    private final Map<String, Set<Long>> shared = new TreeMap<>();
    private final List<Comparison> comparisons = new ArrayList<>();
    private int titled;
    private final int[] anyChinese = new int[3];
    private int simplifiedOnly;
    /** segment -> {series, with a zh-TW name, with any Chinese name}, at the level that includes checked aliases. */
    private final Map<String, int[]> segments = new java.util.LinkedHashMap<>();
    private final Map<String, Integer> gapFilled = new HashMap<>();
    private int benchmarkSeries;
    private int gapFillSeries;

    public AliasCoverage(PopularCatalogStore catalog, AliasCatalog checkedAliases) throws SQLException {
        var snapshot = catalog.snapshot();
        var entries = catalog.entries();
        var imported = PopularTranslationStore.importedIds(catalog);
        Map<Long, List<PopularTranslationStore.Title>> titles = new HashMap<>();
        for (var title : PopularTranslationStore.load(catalog))
            titles.computeIfAbsent(title.seriesId(), id -> new ArrayList<>()).add(title);
        Set<Long> local = new HashSet<>();
        Map<Long, Series> identities = new HashMap<>();
        snapshot.series().forEach(s -> { local.add(s.id()); identities.put(s.id(), s); });
        var checked = checkedAliases.restrictedTo(local);
        titled = titles.size();
        benchmarkSeries = seriesCount(checked, false);
        gapFillSeries = seriesCount(checked, true);

        Map<String, int[]> counts = new HashMap<>();
        TAGS.forEach(tag -> counts.put(tag, new int[3]));
        Map<String, Set<Long>> owners = new HashMap<>();
        snapshot.aliases().forEach(a -> own(owners, a.alias().title(), a.alias().seriesId()));
        for (var entry : entries) {
            var rows = titles.getOrDefault(entry.id(), List.of());
            rows.forEach(row -> own(owners, row.title(), entry.id()));
            var identity = identities.get(entry.id());
            var aliases = checked.aliasesOf(entry.id());
            aliases.forEach(alias -> own(owners, alias.title(), entry.id()));
            Map<String, Set<String>> names = new HashMap<>();
            boolean[] chinese = new boolean[3];
            Map<String, Boolean> named = new HashMap<>();
            for (String tag : TAGS) {
                var translated = translations(rows, tag);
                var original = originals(entry, identity, tag);
                var verified = new TreeSet<String>();
                aliases.stream().filter(a -> tag.equals(COMPARED.get(a.language()))).forEach(a -> verified.add(a.title()));
                int[] count = counts.get(tag);
                boolean[] level = {!translated.isEmpty(), !translated.isEmpty() || !original.isEmpty(),
                    !translated.isEmpty() || !original.isEmpty() || !verified.isEmpty()};
                for (int i = 0; i < 3; i++) {
                    if (level[i]) count[i]++;
                    if (level[i] && CHINESE.contains(tag)) chinese[i] = true;
                }
                named.put(tag, level[2]);
                if (translated.isEmpty() && original.isEmpty() && !verified.isEmpty() && aliases.stream()
                        .filter(a -> tag.equals(COMPARED.get(a.language()))).allMatch(VerifiedAlias::gapFill))
                    gapFilled.merge(tag, 1, Integer::sum);
                var all = new TreeSet<>(translated);
                all.addAll(original);
                all.addAll(verified);
                names.put(tag, all);
            }
            for (int i = 0; i < 3; i++) if (chinese[i]) anyChinese[i]++;
            int[] segment = segments.computeIfAbsent(entry.segment(), key -> new int[3]);
            segment[0]++;
            if (named.get("zh-TW")) segment[1]++;
            if (chinese[2]) segment[2]++;
            if (named.get("zh-CN") && !named.get("zh-TW") && !named.get("zh-HK")) simplifiedOnly++;
            series.add(new SeriesNames(entry.id(), entry.displayTitle(), names, imported.contains(entry.id())));
            // Names added where TMDB had none cannot show whether TMDB is right (decided 2026-12-02).
            compare(entry, identity, rows, aliases.stream().filter(a -> !a.gapFill()).toList());
        }
        counts.forEach((tag, n) -> coverage.put(tag, new Coverage(n[0], n[1], n[2])));
        owners.forEach((name, ids) -> { if (ids.size() > 1) shared.put(name, Set.copyOf(ids)); });
    }

    private static int seriesCount(AliasCatalog catalog, boolean gapFill) {
        return (int) catalog.aliases().stream().filter(a -> a.gapFill() == gapFill)
            .map(VerifiedAlias::tmdbTvId).distinct().count();
    }

    private void own(Map<String, Set<Long>> owners, String title, long id) {
        owners.computeIfAbsent(processor.normalize(title), name -> new HashSet<>()).add(id);
    }

    private static Set<String> translations(List<PopularTranslationStore.Title> rows, String tag) {
        String[] parts = tag.split("-");
        Predicate<PopularTranslationStore.Title> wanted = row ->
            row.source() == PopularTranslationStore.Source.TMDB_TRANSLATION && row.language().equals(parts[0])
                && (parts.length == 1 || row.region().equals(parts[1]));
        var found = new TreeSet<String>();
        rows.stream().filter(wanted).forEach(row -> found.add(row.title()));
        return found;
    }

    /**
     * TMDB usually leaves the translation blank when it equals the original title. Chinese does not
     * name its region, so an original Chinese title counts only for its countries of origin. The
     * en-US display title is TMDB's fallback for untranslated series, so it is not counted as English.
     */
    private static Set<String> originals(PopularCatalogStore.Entry entry,
                                         Series identity, String tag) {
        String[] parts = tag.split("-");
        boolean sameLanguage = entry.originalLanguage().equals(parts[0]);
        boolean sameRegion = parts.length == 1
            || Arrays.asList(identity.originCountry().split(",")).contains(parts[1]);
        return sameLanguage && sameRegion ? Set.of(identity.originalTitle()) : Set.of();
    }

    private void compare(PopularCatalogStore.Entry entry, Series identity,
                         List<PopularTranslationStore.Title> rows, List<VerifiedAlias> aliases) {
        Map<String, Set<String>> byLanguage = new TreeMap<>();
        aliases.forEach(a -> byLanguage.computeIfAbsent(a.language(), l -> new TreeSet<>()).add(a.title()));
        byLanguage.forEach((language, checked) -> {
            String tag = COMPARED.get(language);
            var translated = translations(rows, tag);
            boolean usedOriginal = translated.isEmpty();
            var tmdb = usedOriginal ? originals(entry, identity, tag) : translated;
            Verdict verdict = tmdb.isEmpty() ? Verdict.TMDB_MISSING
                : overlap(checked, tmdb) ? Verdict.MATCH : Verdict.MISMATCH;
            if (language.equals("zh-Hant") && verdict != Verdict.MATCH
                    && overlap(checked, translations(rows, HONG_KONG))) verdict = Verdict.HONG_KONG_ONLY;
            var alternatives = new TreeSet<String>();
            rows.stream().filter(r -> r.source() == PopularTranslationStore.Source.TMDB_ALTERNATIVE)
                .forEach(r -> alternatives.add(r.title()));
            comparisons.add(new Comparison(entry.id(), entry.displayTitle(), language, checked, tmdb, verdict,
                usedOriginal && !tmdb.isEmpty(), overlap(checked, alternatives)));
        });
    }

    /** Any one shared name is agreement: both sides may record several regional names. */
    private boolean overlap(Set<String> left, Set<String> right) {
        Set<String> normalized = new HashSet<>();
        left.forEach(name -> normalized.add(processor.normalize(name)));
        return right.stream().anyMatch(name -> normalized.contains(processor.normalize(name)));
    }

    static String comparedTag(String language) { return COMPARED.get(language); }

    public Agreement agreement(String language) {
        int[] n = new int[Verdict.values().length];
        comparisons.stream().filter(c -> c.language().equals(language)).forEach(c -> n[c.verdict().ordinal()]++);
        return new Agreement(n[0], n[1], n[2], n[3]);
    }

    /** Most popular first. */
    public List<SeriesNames> series() { return List.copyOf(series); }
    public Coverage coverage(String tag) { return coverage.get(tag); }
    public Map<String, Set<Long>> sharedNames() { return Map.copyOf(shared); }
    public List<Comparison> comparisons() { return List.copyOf(comparisons); }
    public int titledCount() { return titled; }
    /** Series with at least one Chinese name (zh-TW, zh-HK or zh-CN), at the three levels of {@link Coverage}. */
    public Coverage anyChinese() { return new Coverage(anyChinese[0], anyChinese[1], anyChinese[2]); }
    /** Series whose only Chinese names are zh-CN, counting checked aliases: the case script conversion could help. */
    public int simplifiedOnlyCount() { return simplifiedOnly; }
    /** Global list first, then countries in the order they were added: {series, zh-TW, any Chinese}. */
    public Map<String, int[]> segments() {
        var copy = new java.util.LinkedHashMap<String, int[]>();
        segments.forEach((key, value) -> copy.put(key, value.clone()));
        return copy;
    }
    public int benchmarkSeriesCount() { return benchmarkSeries; }
    public int gapFillSeriesCount() { return gapFillSeries; }
    /** Series that have a name in this language only because of a gap-filling alias. */
    public int gapFilled(String tag) { return gapFilled.getOrDefault(tag, 0); }
    public long notImportedCount() { return series.stream().filter(s -> !s.imported()).count(); }
}
