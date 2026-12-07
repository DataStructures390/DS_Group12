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
 * Stop words, the query and every checked title of the series it names are left out.
 */
public final class RelatedKeywordDeriver implements RelatedKeywordSource {
    public static final String STOPWORDS_RESOURCE = "/data/stopwords/related-keywords.txt";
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

    private final AliasCatalog aliases;
    private final Set<String> stopwords;

    public RelatedKeywordDeriver(AliasCatalog aliases, Set<String> stopwords) {
        this.aliases = Objects.requireNonNull(aliases);
        this.stopwords = Set.copyOf(stopwords);
    }

    public static RelatedKeywordDeriver fromClasspath(AliasCatalog aliases) throws IOException {
        return new RelatedKeywordDeriver(aliases, loadStopwords());
    }

    static Set<String> loadStopwords() throws IOException {
        try (InputStream stream = RelatedKeywordDeriver.class.getResourceAsStream(STOPWORDS_RESOURCE)) {
            if (stream == null) throw new IOException("找不到停用詞檔：" + STOPWORDS_RESOURCE);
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

        PriorityQueue<Map.Entry<String, Stats>> best = new PriorityQueue<>(ORDER.reversed());
        for (Map.Entry<String, Stats> entry : counts.entrySet()) {
            if (entry.getValue().pages < MIN_PAGE_COUNT) continue;
            String term = entry.getKey();
            if (stopwords.contains(term) || excluded.covers(term)) continue;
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

    private static void count(Map<String, Stats> counts, String term, int page) {
        Stats stats = counts.computeIfAbsent(term, t -> new Stats(counts.size()));
        stats.total++;
        if (stats.lastPage != page) {
            stats.lastPage = page;
            stats.pages++;
        }
    }

    /**
     * Consecutive 3-grams of one Han run that share page and total counts always occur together, so
     * they spell one longer phrase. The pieces are replaced by the phrase, or dropped when the phrase
     * is longer than {@link #MAX_PHRASE}. Runs only on counts from the first pass.
     */
    private static void mergeTrigramChains(Map<String, Stats> counts, List<String> texts) {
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
                    if (i - start >= 2) { // at least two 3-grams: a phrase of four or more characters
                        String phrase = run.substring(start, i + 2);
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

    /** A 2-gram counted exactly as often as a 3-gram containing it only ever appears inside it. */
    private static void dropBigramsInsideTrigrams(Map<String, Stats> counts, Set<String> trigrams) {
        Set<String> inside = new HashSet<>();
        for (String trigram : trigrams) {
            Stats outer = counts.get(trigram);
            if (outer == null) continue; // already merged into a longer phrase
            for (String bigram : List.of(trigram.substring(0, 2), trigram.substring(1))) {
                Stats inner = counts.get(bigram);
                if (inner != null && inner.pages == outer.pages && inner.total == outer.total) inside.add(bigram);
            }
        }
        counts.keySet().removeAll(inside);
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
