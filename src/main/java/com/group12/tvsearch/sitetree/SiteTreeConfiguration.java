package com.group12.tvsearch.sitetree;

import com.group12.tvsearch.service.SiteRankingSource;
import com.group12.tvsearch.sources.PageSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.*;
import org.springframework.core.Ordered;
import org.springframework.core.type.AnnotationMetadata;

/** Register after user/test beans, but before A's deferred NoOp fallback. */
@Configuration(proxyBeanMethods = false)
@Import(SiteTreeConfiguration.Registration.class)
public class SiteTreeConfiguration {
    public static class Registration implements DeferredImportSelector, Ordered {
        @Override public int getOrder() { return Ordered.HIGHEST_PRECEDENCE; }
        @Override public String[] selectImports(AnnotationMetadata metadata) {
            return new String[]{SiteTreeContribution.class.getName()};
        }
    }
}

// Top-level and not component-scanned: register only through the deferred selector.
class SiteTreeContribution {
    @Bean @ConditionalOnMissingBean(SiteRankingSource.class)
    SiteRankingSource siteTreeRankingSource(PageSource source) { return new SiteScorer(source); }
}
