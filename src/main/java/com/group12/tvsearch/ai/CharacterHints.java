package com.group12.tvsearch.ai;

import com.group12.tvsearch.model.CharacterHint;
import com.group12.tvsearch.model.CharacterHint.MediaType;
import com.group12.tvsearch.query.QueryProcessor;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Exact character and actor matches only. The curated hints never add works to the verification catalog. */
final class CharacterHints {
    private final Map<String,List<Entry>> entries = new HashMap<>();
    private final Map<String,List<Entry>> actors = new HashMap<>();
    private final QueryProcessor processor = new QueryProcessor();
    private record Entry(String work, MediaType type, String character) {}
    record Selection(String query, List<CharacterHint> hints, boolean actor) {}

    private static String actorKey(String normalized) {
        return normalized.replaceAll("[\\s·・]", "");
    }

    CharacterHints() throws IOException {
        this(new InputStreamReader(Objects.requireNonNull(
            CharacterHints.class.getResourceAsStream("/data/character-hints.csv")), StandardCharsets.UTF_8));
    }

    CharacterHints(Reader source) throws IOException {
        try (var reader = new BufferedReader(source)) {
            if (!"term,work,mediaType,character,source,checked".equals(reader.readLine()))
                throw new IOException("角色提示欄位不符");
            for (String line; (line = reader.readLine()) != null;) {
                if (line.isBlank()) continue;
                // This small table uses unquoted fields without embedded commas.
                String[] fields = line.split(",", -1);
                if (fields.length != 6 || Arrays.stream(fields).anyMatch(String::isBlank))
                    throw new IOException("角色提示資料不完整");
                String term = processor.normalize(fields[0]);
                if ("ACTOR".equals(fields[2])) {
                    actors.computeIfAbsent(actorKey(term), key -> new ArrayList<>())
                        .add(new Entry(fields[1], MediaType.LIVE_ACTION, fields[3]));
                } else {
                    entries.computeIfAbsent(term, key -> new ArrayList<>())
                        .add(new Entry(fields[1], MediaType.valueOf(fields[2]), fields[3]));
                }
            }
        }
    }

    Selection resolve(String input, ResultVerifier.Catalog catalog, boolean animation) {
        String term = processor.normalize(input);
        var characters = entries.getOrDefault(term, List.of());
        boolean actor = characters.isEmpty() && actors.containsKey(actorKey(term));
        var matches = (actor ? actors.getOrDefault(actorKey(term), List.of()) : characters).stream()
            .filter(e -> !actor || !catalog.ids(e.work()).isEmpty())
            .filter(e -> animation || e.type() != MediaType.ANIMATION).distinct().toList();
        var works = matches.stream().filter(e -> e.type() == MediaType.LIVE_ACTION)
            .map(Entry::work).filter(work -> !catalog.ids(work).isEmpty()).distinct().toList();
        String query = works.size() == 1 && catalog.ids(input).isEmpty() && catalog.ids(works.get(0)).size() == 1
            ? works.get(0) : input;
        var hints = matches.stream().map(e -> new CharacterHint(e.work(), e.type(), e.character(),
            processor.normalize(query).equals(processor.normalize(e.work())),
            actor ? "演員 " + e.character() + " → " + e.work() : e.type() == MediaType.ANIMATION ? "動畫（不在收錄範圍）" : "真人影集")).toList();
        return new Selection(query, hints, actor);
    }
}
