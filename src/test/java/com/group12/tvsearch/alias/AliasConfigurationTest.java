package com.group12.tvsearch.alias;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.query.KeywordExpander;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class AliasConfigurationTest {
    @Test void springProvidesOneExpanderBackedByTheCheckedAliases() {
        new ApplicationContextRunner().withUserConfiguration(AliasConfiguration.class).run(context -> {
            assertNull(context.getStartupFailure());
            var expander = context.getBean(KeywordExpander.class);
            assertEquals("Breaking Bad", expander.expand("絕命毒師").get(0));
            assertEquals(List.of(), expander.expand("芒果"));
        });
    }
}
