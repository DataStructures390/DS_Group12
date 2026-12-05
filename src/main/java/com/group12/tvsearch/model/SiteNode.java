package com.group12.tvsearch.model;

import java.util.List;

/** One permitted page; pageScore excludes descendants, availability is independent of score. */
public record SiteNode(String url, String title, double pageScore, List<SiteNode> children, boolean contentAvailable) {
    /** Compatibility for existing tree builders; C can opt into the explicit availability flag. */
    public SiteNode(String url,String title,double pageScore,List<SiteNode> children) {
        this(url,title,pageScore,children,true);
    }
    public SiteNode { children = List.copyOf(children); }
}
