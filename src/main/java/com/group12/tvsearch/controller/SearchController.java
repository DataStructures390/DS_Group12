package com.group12.tvsearch.controller;

import com.group12.tvsearch.service.SearchResponse;
import com.group12.tvsearch.service.SearchService;
import com.group12.tvsearch.model.ResultCategory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class SearchController {
    private final SearchService searchService;
    private final com.group12.tvsearch.service.SiteRankingService siteRankings;

    public SearchController(SearchService searchService) {
        this(searchService,new com.group12.tvsearch.service.SiteRankingService(
            searchService,new com.group12.tvsearch.service.NoOpSiteRankingSource(),300,256));
    }

    @org.springframework.beans.factory.annotation.Autowired
    public SearchController(SearchService searchService, com.group12.tvsearch.service.SiteRankingService siteRankings) {
        this.searchService = searchService;
        this.siteRankings = siteRankings;
    }

    @GetMapping("/site-ranking")
    public java.util.List<com.group12.tvsearch.model.SiteRanking> siteRanking(
            @RequestParam(defaultValue = "") String q) {
        return siteRankings.rankSites(q);
    }

    @GetMapping("/search")
    public SearchResponse search(@RequestParam(defaultValue = "") String q,
                                 @RequestParam(defaultValue = "10") int limit,
                                 @RequestParam(required = false) ResultCategory category,
                                 @RequestParam(required = false) Long personId) {
        return searchService.search(q, Math.max(1, Math.min(50, limit)), category, personId);
    }
}
