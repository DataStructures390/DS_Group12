package com.group12.tvsearch.alias;

import com.group12.tvsearch.query.KeywordExpander;
import com.group12.tvsearch.query.QueryProcessor;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Expands only with evidenced aliases: at most one name per language, so a caller can never be
 * handed more than {@value #MAX_TERMS} extra searches. A name shared by several series is not
 * expanded because that would silently choose one of them.
 */
public final class AliasKeywordExpander implements KeywordExpander {
    /** Order in which languages are offered, for callers that use only the first few. */
    private static final List<String> LANGUAGE_ORDER = List.of("en", "zh-Hant", "zh-Hans", "ja", "ko");
    public static final int MAX_TERMS = 5;

    private final AliasCatalog catalog;
    private final QueryProcessor processor = new QueryProcessor();

    public AliasKeywordExpander(AliasCatalog catalog) {
        this.catalog = Objects.requireNonNull(catalog);
    }

    @Override
    public List<String> expand(String normalizedQuery) {
        Set<Long> ids = catalog.find(normalizedQuery);
        if (ids.size() != 1) return List.of();
        List<VerifiedAlias> names = catalog.aliasesOf(ids.iterator().next());
        Set<String> used = new HashSet<>();
        used.add(processor.normalize(normalizedQuery));
        List<String> terms = new ArrayList<>();
        for (String language : LANGUAGE_ORDER) {
            for (VerifiedAlias name : names) {
                if (!name.language().equals(language)) continue;
                // A name that also belongs to another series would bring in that series' pages.
                if (catalog.find(name.title()).size() > 1) continue;
                if (used.add(processor.normalize(name.title()))) {
                    terms.add(name.title());
                    break;
                }
            }
        }
        return List.copyOf(terms);
    }
}
