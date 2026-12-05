package com.group12.tvsearch.sitetree;

import java.util.List;

/** Immutable page snapshot; no raw page text is retained in the tree. */
public record SiteNode(String url, String title, double pageScore, boolean contentAvailable,
                       List<SiteNode> children) {
    public SiteNode { children = List.copyOf(children); }
}
