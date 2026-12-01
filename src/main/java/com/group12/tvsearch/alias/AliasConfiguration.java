package com.group12.tvsearch.alias;

import com.group12.tvsearch.query.KeywordExpander;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Offers the checked-alias expander for injection (Issue #26); reads only the bundled alias file. */
@Configuration
public class AliasConfiguration {
    @Bean
    KeywordExpander keywordExpander() throws IOException {
        return new AliasKeywordExpander(AliasCatalog.fromClasspath());
    }
}
