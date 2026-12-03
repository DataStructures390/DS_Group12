package com.group12.tvsearch.model;

/** A root URL, aggregate website score and its page tree. */
public record SiteRanking(String rootUrl, double siteScore, SiteNode root) {}
