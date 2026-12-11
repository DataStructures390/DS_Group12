package com.group12.tvsearch.query;

import com.group12.tvsearch.alias.AliasCatalog;
import com.group12.tvsearch.alias.VerifiedAlias;
import com.group12.tvsearch.model.RelatedKeyword;
import com.group12.tvsearch.model.SearchResult;
import com.group12.tvsearch.ranking.ResultMerger;
import com.group12.tvsearch.service.RelatedKeywordSource;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Demo stage 4: terms shared by several of the top-ranked pages. Reads only the text already in the
 * results (full page text, otherwise the snippet) and never fetches anything.
 *
 * <p>Latin, Hangul and Katakana runs are whole words. Han runs have no word boundaries, so they are
 * cut into 2- and 3-character n-grams; a 2-gram that only ever occurs inside one 3-gram is dropped
 * in favour of that 3-gram. Neighbouring 3-grams with identical counts are one longer repeated
 * phrase: up to {@value #MAX_PHRASE} characters it becomes a single term, beyond that it is a sentence
 * the pages share as a template and is dropped. Hiragana runs are mostly particles and endings and
 * are skipped.
 * A Han n-gram holding a function character (的、了、是、人…) is a fragment such as 他的 and is never
 * a keyword; it also never absorbs the cleaner n-gram inside it (懷特的 does not hide 懷特).
 * Latin words that sit next to each other on every page where either appears are one name:
 * "Lee Jung-jae" becomes "lee jung jae" instead of lee, jung and jae.
 * Stop words, the query and every checked title of the series it names are left out.
 */
public final class RelatedKeywordDeriver implements RelatedKeywordSource {
    public static final String STOPWORDS_RESOURCE = "/data/stopwords/related-keywords.txt";
    public static final String FUNCTION_CHARS_RESOURCE = "/data/stopwords/function-chars.txt";
    /** Longest run of glued Latin words merged into one name; a longer run is left as separate words. */
    public static final int MAX_NAME_WORDS = 4;
    /** Top-ranked results read; the task asks for 5–10. */
    public static final int MAX_PAGES = 8;
    /** Terms returned; the task asks for 5–8. */
    public static final int MAX_TERMS = 8;
    /** A term on a single page says nothing about the result set as a whole. */
    public static final int MIN_PAGE_COUNT = 2;
    /** Bounds the work per page; Tavily raw content can be very long. */
    static final int MAX_CHARS_PER_PAGE = 20_000;
    static final int MIN_WORD_LENGTH = 3;
    /** Longest Han phrase kept; a longer shared run is template text such as a disclaimer sentence. */
    public static final int MAX_PHRASE = 6;

    private static final Pattern RUNS = Pattern.compile(
            "(?<latin>[\\p{IsLatin}\\p{N}]+)|(?<han>\\p{IsHan}+)|(?<kata>[\\p{IsKatakana}ー]+)"
            + "|(?<hangul>\\p{IsHangul}+)");

    /** Document frequency and total occurrences of one term. */
    private static final class Stats {
        int pages;
        int total;
        int lastPage = -1;
        final int firstSeen;
        Stats(int firstSeen) { this.firstSeen = firstSeen; }
    }

    /** Gap between two Latin words of one name: spaces or a hyphen, as in "Lee Jung-jae". */
    private static final Pattern NAME_GAP = Pattern.compile("[\\s\\-\\u2010\\u2011]{1,3}");

    private final AliasCatalog aliases;
    private final Set<String> stopwords;
    private final Set<Integer> functionChars;

    public RelatedKeywordDeriver(AliasCatalog aliases, Set<String> stopwords, Set<String> functionChars) {
        this.aliases = Objects.requireNonNull(aliases);
        this.stopwords = Set.copyOf(stopwords);
        Set<Integer> chars = new HashSet<>();
        for (String c : functionChars) c.codePoints().forEach(chars::add);
        this.functionChars = Set.copyOf(chars);
    }

    public static RelatedKeywordDeriver fromClasspath(AliasCatalog aliases) throws IOException {
        return new RelatedKeywordDeriver(aliases, loadStopwords(), loadFunctionChars());
    }

    static Set<String> loadStopwords() throws IOException {
        return loadList(STOPWORDS_RESOURCE, "停用詞檔");
    }

    static Set<String> loadFunctionChars() throws IOException {
        return loadList(FUNCTION_CHARS_RESOURCE, "虛詞字檔");
    }

    private static Set<String> loadList(String resource, String label) throws IOException {
        try (InputStream stream = RelatedKeywordDeriver.class.getResourceAsStream(resource)) {
            if (stream == null) throw new IOException("找不到" + label + "：" + resource);
            Set<String> words = new HashSet<>();
            var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            for (String line; (line = reader.readLine()) != null; ) {
                String word = normalize(line.strip());
                if (!word.isEmpty() && !word.startsWith("#")) words.add(word);
            }
            return words;
        }
    }

    @Override
    public List<RelatedKeyword> relatedKeywords(String query, List<SearchResult> topResults) {
        if (query == null || query.isBlank() || topResults == null || topResults.isEmpty()) return List.of();
        List<String> texts = pageTexts(topResults);
        if (texts.size() < MIN_PAGE_COUNT) return List.of();
        Excluded excluded = excluded(query, topResults);

        Map<String, Stats> counts = new HashMap<>();
        Set<String> trigrams = new HashSet<>();
        for (int page = 0; page < texts.size(); page++) {
            Matcher m = RUNS.matcher(texts.get(page));
            while (m.find()) {
                if (m.group("han") != null) {
                    String run = m.group("han");
                    for (int n = 2; n <= 3; n++)
                        for (int i = 0; i + n <= run.length(); i++) {
                            String gram = run.substring(i, i + n);
                            if (n == 3) trigrams.add(gram);
                            count(counts, gram, page);
                        }
                } else {
                    String word = m.group();
                    if (word.codePointCount(0, word.length()) >= minLength(m)
                            && !word.chars().allMatch(Character::isDigit)) count(counts, word, page);
                }
            }
        }
        mergeTrigramChains(counts, texts);
        dropBigramsInsideTrigrams(counts, trigrams);
        mergeLatinNames(counts, texts, excluded);

        PriorityQueue<Map.Entry<String, Stats>> best = new PriorityQueue<>(ORDER.reversed());
        for (Map.Entry<String, Stats> entry : counts.entrySet()) {
            if (entry.getValue().pages < MIN_PAGE_COUNT) continue;
            String term = entry.getKey();
            if (stopwords.contains(term) || excluded.covers(term) || hasFunctionChar(term)) continue;
            best.add(entry);
            if (best.size() > MAX_TERMS) best.poll();
        }
        List<Map.Entry<String, Stats>> chosen = new ArrayList<>(best);
        chosen.sort(ORDER);
        return chosen.stream().map(e -> new RelatedKeyword(e.getKey(), e.getValue().pages)).toList();
    }

    /** More pages, then more occurrences, then longer, then first seen: a stable order. */
    private static final Comparator<Map.Entry<String, Stats>> ORDER = Comparator
            .<Map.Entry<String, Stats>>comparingInt(e -> -e.getValue().pages)
            .thenComparingInt(e -> -e.getValue().total)
            .thenComparingInt(e -> -e.getKey().length())
            .thenComparingInt(e -> e.getValue().firstSeen);

    private static int minLength(Matcher m) {
        // A two-letter Latin word is almost always noise; two Hangul or Katakana characters are a word.
        return m.group("latin") != null ? MIN_WORD_LENGTH : 2;
    }

    /** A Han term holding a function character is a fragment such as 他的 or 人的. */
    private boolean hasFunctionChar(String term) {
        return isHan(term) && term.codePoints().anyMatch(functionChars::contains);
    }

    private static boolean isHan(String term) {
        return term.codePoints().allMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN);
    }

    private static void count(Map<String, Stats> counts, String term, int page) {
        count(counts, term, page, counts.size());
    }

    private static void count(Map<String, Stats> counts, String term, int page, int firstSeen) {
        Stats stats = counts.computeIfAbsent(term, t -> new Stats(firstSeen));
        stats.total++;
        if (stats.lastPage != page) {
            stats.lastPage = page;
            stats.pages++;
        }
    }

    /**
     * Consecutive 3-grams of one Han run that share page and total counts always occur together, so
     * they spell one longer phrase. The pieces are replaced by the phrase, or dropped when the phrase
     * is longer than {@link #MAX_PHRASE}. A short phrase holding a function character is not a term,
     * so its pieces stay and are judged one by one. Runs only on counts from the first pass.
     */
    private void mergeTrigramChains(Map<String, Stats> counts, List<String> texts) {
        Map<String, Stats> phrases = new LinkedHashMap<>();
        Set<String> pieces = new HashSet<>();
        for (String text : texts) {
            Matcher m = RUNS.matcher(text);
            while (m.find()) {
                String run = m.group("han");
                if (run == null || run.length() < 4) continue;
                int start = 0;
                for (int i = 1; i + 3 <= run.length() + 1; i++) {
                    boolean chainEnds = i + 3 > run.length()
                            || !sameCounts(counts.get(run.substring(i - 1, i + 2)), counts.get(run.substring(i, i + 3)));
                    if (!chainEnds) continue;
                    String phrase = run.substring(start, i + 2);
                    boolean fragment = phrase.length() <= MAX_PHRASE && hasFunctionChar(phrase);
                    if (i - start >= 2 && !fragment) { // at least two 3-grams: a phrase of four or more characters
                        Stats first = counts.get(run.substring(start, start + 3));
                        for (int j = start; j < i; j++) pieces.add(run.substring(j, j + 3));
                        if (phrase.length() <= MAX_PHRASE && first.pages >= MIN_PAGE_COUNT)
                            phrases.putIfAbsent(phrase, first);
                    }
                    start = i;
                }
            }
        }
        // A 2-gram inside a removed 3-gram goes too when its counts match: it never occurs elsewhere.
        for (String piece : pieces) {
            Stats outer = counts.get(piece);
            for (String bigram : List.of(piece.substring(0, 2), piece.substring(1)))
                if (sameCounts(counts.get(bigram), outer)) counts.remove(bigram);
        }
        counts.keySet().removeAll(pieces);
        phrases.forEach(counts::putIfAbsent);
    }

    private static boolean sameCounts(Stats a, Stats b) {
        return a != null && b != null && a.pages == b.pages && a.total == b.total;
    }

    /**
     * A 2-gram counted exactly as often as a 3-gram containing it only ever appears inside it. A 3-gram
     * holding a function character is never a keyword, so it does not replace its 2-grams.
     */
    private void dropBigramsInsideTrigrams(Map<String, Stats> counts, Set<String> trigrams) {
        Set<String> inside = new HashSet<>();
        for (String trigram : trigrams) {
            Stats outer = counts.get(trigram);
            if (outer == null) continue; // already merged into a longer phrase
            if (hasFunctionChar(trigram)) continue; // 懷特的 must not hide 懷特
            for (String bigram : List.of(trigram.substring(0, 2), trigram.substring(1))) {
                Stats inner = counts.get(bigram);
                if (inner != null && inner.pages == outer.pages && inner.total == outer.total) inside.add(bigram);
            }
        }
        counts.keySet().removeAll(inside);
    }

    /** One Latin word of a page, and whether only a name gap separates it from the word before. */
    private record LatinWord(String word, boolean joinsPrevious) {}

    /** The Latin words of one page in order; any other script or punctuation between two words breaks the join. */
    private static List<LatinWord> latinWords(String text) {
        List<LatinWord> words = new ArrayList<>();
        Matcher m = RUNS.matcher(text);
        int previousEnd = -1;
        while (m.find()) {
            if (m.group("latin") == null) { previousEnd = -1; continue; }
            String word = m.group();
            boolean joins = previousEnd >= 0 && NAME_GAP.matcher(text.substring(previousEnd, m.start())).matches();
            words.add(new LatinWord(word, joins));
            previousEnd = m.end();
        }
        return words;
    }

    /**
     * Latin words that sit next to each other on every page where either of them appears are one name,
     * such as "lee jung jae" or "bryan cranston". Such a run of 2 to {@value #MAX_NAME_WORDS} words
     * replaces its words; a longer run is left alone. Stop words, title words and numbers break a run.
     * A two-letter word may sit inside a name ("jung ho yeon") although alone it is too short to count,
     * but never at either end, so "theme of it" stays the word theme.
     */
    private void mergeLatinNames(Map<String, Stats> counts, List<String> texts, Excluded excluded) {
        Map<String, Stats> words = new HashMap<>();
        Map<String, Stats> pairs = new HashMap<>();
        List<List<LatinWord>> pages = new ArrayList<>();
        for (int page = 0; page < texts.size(); page++) {
            List<LatinWord> list = latinWords(texts.get(page));
            pages.add(list);
            for (int i = 0; i < list.size(); i++) {
                if (!nameWord(list.get(i).word(), excluded)) continue;
                count(words, list.get(i).word(), page);
                if (i > 0 && list.get(i).joinsPrevious() && nameWord(list.get(i - 1).word(), excluded))
                    count(pairs, list.get(i - 1).word() + " " + list.get(i).word(), page);
            }
        }

        Map<String, Stats> names = new LinkedHashMap<>();
        Set<String> merged = new HashSet<>();
        for (int page = 0; page < pages.size(); page++) {
            List<LatinWord> list = pages.get(page);
            int start = 0;
            for (int i = 1; i <= list.size(); i++) {
                boolean glued = i < list.size() && list.get(i).joinsPrevious()
                        && nameWord(list.get(i - 1).word(), excluded) && nameWord(list.get(i).word(), excluded)
                        && alwaysTogether(list.get(i - 1).word(), list.get(i).word(), words, pairs);
                if (glued) continue;
                int length = i - start;
                List<String> parts = list.subList(start, i).stream().map(LatinWord::word).toList();
                boolean endsAreWords = parts.get(0).length() >= MIN_WORD_LENGTH
                        && parts.get(parts.size() - 1).length() >= MIN_WORD_LENGTH;
                if (length >= 2 && length <= MAX_NAME_WORDS && endsAreWords) {
                    Stats first = counts.get(parts.get(0));
                    count(names, String.join(" ", parts), page, first != null ? first.firstSeen : counts.size());
                    merged.addAll(parts);
                }
                start = i;
            }
        }
        counts.keySet().removeAll(merged);
        names.forEach(counts::putIfAbsent);
    }

    private boolean nameWord(String word, Excluded excluded) {
        return word.length() >= 2 && !word.chars().allMatch(Character::isDigit)
                && !stopwords.contains(word) && !excluded.covers(word);
    }

    /** Both words appear only on pages where they also appear side by side, on at least two pages. */
    private static boolean alwaysTogether(String left, String right, Map<String, Stats> words, Map<String, Stats> pairs) {
        Stats pair = pairs.get(left + " " + right);
        return pair != null && pair.pages >= MIN_PAGE_COUNT
                && pair.pages == words.get(left).pages && pair.pages == words.get(right).pages;
    }

    /** One text per distinct URL among the first MAX_PAGES results; the snippet stands in for missing text. */
    private static List<String> pageTexts(List<SearchResult> results) {
        Map<String, String> byUrl = new LinkedHashMap<>();
        for (SearchResult result : results.subList(0, Math.min(MAX_PAGES, results.size()))) {
            String text = result.pageContent() != null && !result.pageContent().text().isBlank()
                    ? result.pageContent().text() : result.snippet();
            if (text == null || text.isBlank()) continue;
            if (text.length() > MAX_CHARS_PER_PAGE) text = text.substring(0, MAX_CHARS_PER_PAGE);
            byUrl.putIfAbsent(ResultMerger.canonicalUrl(result.url()), normalize(text));
        }
        return List.copyOf(byUrl.values());
    }

    /** The query and every checked title of the series it names, as words and as Han text. */
    private record Excluded(Set<String> words, List<String> texts) {
        boolean covers(String term) {
            if (words.contains(term)) return true;
            if (!term.codePoints().allMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN)) return false;
            for (String text : texts) if (text.contains(term)) return true;
            return false;
        }
    }

    private Excluded excluded(String query, List<SearchResult> results) {
        Set<Long> ids = new HashSet<>(aliases.find(query));
        for (SearchResult result : results) if (result.seriesId() != null) ids.add(result.seriesId());
        List<String> titles = new ArrayList<>();
        titles.add(normalize(query));
        for (long id : ids) for (VerifiedAlias alias : aliases.aliasesOf(id)) titles.add(normalize(alias.title()));
        Set<String> words = new HashSet<>();
        for (String title : titles) {
            Matcher m = RUNS.matcher(title);
            while (m.find()) words.add(m.group());
        }
        return new Excluded(words, titles);
    }

    static String normalize(String text) {
        return text == null ? "" : Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }
}
