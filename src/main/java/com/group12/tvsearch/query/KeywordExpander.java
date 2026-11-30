package com.group12.tvsearch.query;

import java.util.List;

/**
 * Other checked names of the series a query names exactly. The query itself is not repeated, and
 * the list is empty when the series is unknown or cannot be told apart from another one.
 */
public interface KeywordExpander {
    List<String> expand(String normalizedQuery);
}
