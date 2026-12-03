package com.group12.tvsearch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@org.springframework.context.annotation.Import(com.group12.tvsearch.service.IntegrationHooksConfiguration.class)
@SpringBootApplication
public class TvSearchApplication {
    public static void main(String[] args) {
        SpringApplication.run(TvSearchApplication.class, args);
    }
}
