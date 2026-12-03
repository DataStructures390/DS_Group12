package com.group12.tvsearch.model;

import java.util.List;

/** One permitted page; pageScore excludes descendants. */
public record SiteNode(String url, String title, double pageScore, List<SiteNode> children) {
    public SiteNode { children = List.copyOf(children); }
}
