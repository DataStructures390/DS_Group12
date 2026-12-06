package com.group12.tvsearch.query;

import com.group12.tvsearch.alias.AliasCatalog;
import com.group12.tvsearch.service.RelatedKeywordSource;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Fallback;

/**
 * Registers B's deriver for /api/search relatedKeywords, replacing A's NoOp default.
 * {@code @Fallback} lets a test that supplies its own RelatedKeywordSource bean take precedence.
 */
@Configuration
public class RelatedKeywordConfiguration {
    @Bean @Fallback
    RelatedKeywordSource relatedKeywordDeriver() throws IOException {
        return RelatedKeywordDeriver.fromClasspath(AliasCatalog.fromClasspath());
    }
}
