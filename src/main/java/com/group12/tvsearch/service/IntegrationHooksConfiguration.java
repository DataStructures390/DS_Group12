package com.group12.tvsearch.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.DeferredImportSelector;
import org.springframework.core.type.AnnotationMetadata;

/** Deferred until contributor component and @Bean definitions have been registered. */
public class IntegrationHooksConfiguration implements DeferredImportSelector {
    @Override public String[] selectImports(AnnotationMetadata metadata) {
        return new String[]{Defaults.class.getName()};
    }

    public static class Defaults {
        @Bean @ConditionalOnMissingBean(RelatedKeywordSource.class)
        RelatedKeywordSource relatedKeywordSource() { return new NoOpRelatedKeywordSource(); }

        @Bean @ConditionalOnMissingBean(SiteRankingSource.class)
        SiteRankingSource siteRankingSource() { return new NoOpSiteRankingSource(); }
    }
}
