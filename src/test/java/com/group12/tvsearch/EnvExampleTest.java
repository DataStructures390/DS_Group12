package com.group12.tvsearch;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * .env.example is the only list teammates get of the environment variables the app reads.
 * Every upper-case placeholder such as ${WEB_SEARCH_PROVIDER:none} in application.properties
 * or in a Java @Value must appear there (name only, never a value), so a new setting cannot
 * be added silently. Reads repository files only; no network and no real environment.
 */
class EnvExampleTest {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([A-Z][A-Z0-9_]*)[:}]");
    private static final Pattern DECLARED = Pattern.compile("(?m)^([A-Z][A-Z0-9_]*)=");

    @Test
    void everyEnvironmentPlaceholderIsListedInEnvExample() throws IOException {
        Set<String> declared = matches(DECLARED, Files.readString(Path.of(".env.example")));
        Set<String> used = new TreeSet<>(matches(PLACEHOLDER,
                Files.readString(Path.of("src/main/resources/application.properties"))));
        try (Stream<Path> sources = Files.walk(Path.of("src/main/java"))) {
            for (Path source : sources.filter(p -> p.toString().endsWith(".java")).toList())
                used.addAll(matches(PLACEHOLDER, Files.readString(source)));
        }
        assertTrue(used.contains("WEB_SEARCH_PROVIDER"), "scan should find known placeholders");
        Set<String> missing = new TreeSet<>(used);
        missing.removeAll(declared);
        assertEquals(Set.of(), missing, "add these names (without values) to .env.example");
    }

    @Test
    void secretsAreListedWithoutValues() throws IOException {
        for (String line : Files.readAllLines(Path.of(".env.example"))) {
            String name = line.contains("=") ? line.substring(0, line.indexOf('=')) : "";
            if (name.endsWith("_API_KEY") || name.endsWith("_TOKEN"))
                assertEquals(name + "=", line.strip(), "secret must stay blank: " + name);
        }
    }

    private static Set<String> matches(Pattern pattern, String text) {
        Set<String> names = new TreeSet<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) names.add(matcher.group(1));
        return names;
    }
}
