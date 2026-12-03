package com.group12.tvsearch.model;

/** A term and the number of distinct top-result pages containing it (not token frequency). */
public record RelatedKeyword(String term, int pageCount) {}
