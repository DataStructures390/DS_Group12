package com.group12.tvsearch.ranking;

import com.group12.tvsearch.model.KeywordEvidence;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Full-page K: weighted occurrence counts, clamped to the existing 0..100 scale. */
public final class KeywordFrequency {
    public static final int TITLE_WEIGHT=5, SNIPPET_WEIGHT=3, BODY_WEIGHT=1;
    public static final int MAX_SCORE=100;
    private static final Pattern WORDS=Pattern.compile("[\\p{IsLatin}\\p{N}]+|[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsHangul}]+|[\\p{L}]+");
    private KeywordFrequency() {}
    public record Calculation(double score, KeywordEvidence evidence) {}
    public static Calculation calculate(String query,String title,String snippet,String body) {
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
        return new Calculation(Math.min(MAX_SCORE,weighted),new KeywordEvidence(tc,sc,bc,weighted));
    }
    private static String normalize(String text) {
        return text==null?"":Normalizer.normalize(text,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }
}
