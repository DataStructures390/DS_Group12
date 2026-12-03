package com.group12.tvsearch.ranking;

import com.group12.tvsearch.indexing.Tokenizer;
import com.group12.tvsearch.model.KeywordEvidence;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Full-page K on the same 0..100 scale as the title+snippet coverage K.
 * K = coverage + (100 - coverage) * BODY_SHARE * (1 - exp(-weightedTotal / SATURATION)).
 * Coverage is the floor, so turning page text on never lowers K; occurrence counts only add a
 * saturating bonus that can fill at most BODY_SHARE of the remaining headroom. See docs/PAGE_CONTENT_KEYWORDS.md.
 */
public final class KeywordFrequency {
    public static final int TITLE_WEIGHT=5, SNIPPET_WEIGHT=3, BODY_WEIGHT=1;
    public static final int MAX_SCORE=100;
    /** Largest share of the headroom above coverage that occurrence counts can add. */
    public static final double BODY_SHARE=0.5;
    /** Weighted occurrences at which about 63% of the bonus is reached (1 - 1/e). */
    public static final double SATURATION=20;
    private static final Pattern WORDS=Pattern.compile("[\\p{IsLatin}\\p{N}]+|[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsHangul}]+|[\\p{L}]+");
    private KeywordFrequency() {}
    public record Calculation(double score, KeywordEvidence evidence) {}

    /** Computes the coverage floor the same way as the web result mappers (query-term coverage of title + snippet). */
    public static Calculation calculate(String query,String title,String snippet,String body) {
        return calculate(query,title,snippet,body,coverage(query,(title==null?"":title)+" "+(snippet==null?"":snippet)));
    }

    /** coverageK is the existing title+snippet K (0..100) of the same result; it is the floor of the full-page K. */
    public static Calculation calculate(String query,String title,String snippet,String body,double coverageK) {
        var terms=new LinkedHashSet<String>();
        WORDS.matcher(normalize(query)).results().forEach(m -> terms.add(m.group()));
        String t=normalize(title), s=normalize(snippet), b=normalize(body);
        int tc=0, sc=0, bc=0;
        for (String term:terms) {
            boolean latin=term.matches("[\\p{IsLatin}\\p{N}]+");
            var pattern=Pattern.compile(latin?"(?<![\\p{L}\\p{N}])"+Pattern.quote(term)+"(?![\\p{L}\\p{N}])":Pattern.quote(term));
            tc+=Math.toIntExact(pattern.matcher(t).results().count());
            sc+=Math.toIntExact(pattern.matcher(s).results().count());
            bc+=Math.toIntExact(pattern.matcher(b).results().count());
        }
        long weighted=(long)TITLE_WEIGHT*tc+(long)SNIPPET_WEIGHT*sc+(long)BODY_WEIGHT*bc;
        return new Calculation(scale(coverageK,weighted),new KeywordEvidence(tc,sc,bc,weighted));
    }

    /** Saturating bonus on top of the coverage floor, rounded to one decimal. */
    static double scale(double coverageK,long weightedTotal) {
        double floor=Double.isFinite(coverageK)?Math.max(0,Math.min(MAX_SCORE,coverageK)):0;
        double bonus=(MAX_SCORE-floor)*BODY_SHARE*(1-Math.exp(-Math.max(0,weightedTotal)/SATURATION));
        return Math.min(MAX_SCORE,Math.round((floor+bonus)*10)/10.0);
    }

    /** Same query-term coverage as BraveResultMapper: share of query tokens present in the text. */
    static double coverage(String query,String text) {
        List<String> queryTerms=Tokenizer.tokens(query);
        if (queryTerms.isEmpty()) return 0;
        Set<String> textTerms=Set.copyOf(Tokenizer.tokens(text));
        long matches=queryTerms.stream().filter(textTerms::contains).count();
        return 100.0*matches/queryTerms.size();
    }

    private static String normalize(String text) {
        return text==null?"":Normalizer.normalize(text,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }
}
