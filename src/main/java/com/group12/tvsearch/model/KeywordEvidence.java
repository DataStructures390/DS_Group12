package com.group12.tvsearch.model;

/** Actual non-overlapping keyword occurrences; weights are defined in KeywordFrequency. */
public record KeywordEvidence(int titleMatches, int snippetMatches, int bodyMatches, long weightedTotal) {}
