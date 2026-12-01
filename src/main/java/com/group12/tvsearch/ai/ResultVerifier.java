package com.group12.tvsearch.ai;

import com.group12.tvsearch.alias.AliasCatalog;
import com.group12.tvsearch.fallback.FallbackTypes.*;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.query.QueryProcessor;
import com.group12.tvsearch.sources.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Identity evidence, never domain reputation or ranking score. No page scraping. */
public final class ResultVerifier {
    public static final class Catalog {
        private final Map<String,Set<Long>> ids=new HashMap<>();
        private final Map<Long,Set<String>> names=new HashMap<>();
        private final Map<Long,String> originals=new HashMap<>();
        public Catalog() {}
        public void add(long id,String title) {
            if(title==null || title.isBlank()) return;
            names.computeIfAbsent(id,k -> new HashSet<>()).add(title);
            ids.computeIfAbsent(normalize(title),k -> new HashSet<>()).add(id);
            originals.putIfAbsent(id,title);
        }
        public Set<Long> ids(String title) { return Set.copyOf(ids.getOrDefault(normalize(title),Set.of())); }
        public Set<String> names(long id) { return Set.copyOf(names.getOrDefault(id,Set.of())); }
        public String original(long id,String fallback) { return originals.getOrDefault(id,fallback); }
        public static Catalog load(Optional<PopularSearchProvider> popular,String database) throws Exception {
            var c=new Catalog();
            if(popular.isPresent()) {
                var store=new PopularCatalogStore(Path.of(database),500,false,Clock.systemUTC());
                var snapshot=store.snapshot();
                snapshot.series().forEach(s -> c.add(s.id(),s.originalTitle()));
                snapshot.aliases().forEach(a -> c.add(a.alias().seriesId(),a.alias().title()));
                store.entries().forEach(e -> c.add(e.id(),e.displayTitle()));
                PopularTranslationStore.load(store).forEach(t -> c.add(t.seriesId(),t.title()));
            }
            var mapper=new ObjectMapper();
            try(var stream=Catalog.class.getResourceAsStream("/data/curated-tmdb-identities.json")) {
                var identities=mapper.readTree(stream).path("identities");
                var entries=CuratedCatalog.load().series();
                for(var identity:identities) for(var e:entries) if(e.id()==identity.path("localSeriesId").asLong()) {
                    long id=identity.path("tmdbId").asLong(); c.add(id,e.originalTitle());
                    e.aliases().forEach(a -> c.add(id,a.title()));
                }
            }
            AliasCatalog.fromClasspath().aliases().forEach(a -> c.add(a.tmdbTvId(),a.title()));
            return c;
        }
    }
    private final Catalog catalog;
    private final TmdbClient tmdb;
    private final Map<String,Optional<Series>> resolved=new ConcurrentHashMap<>();
    private final Map<Long,Set<String>> extraNames=new ConcurrentHashMap<>();
    public void addIdentity(long id,String name) {
        if(name!=null && !name.isBlank()) extraNames.computeIfAbsent(id,k -> ConcurrentHashMap.newKeySet()).add(name);
    }
    public ResultVerifier(Catalog catalog,TmdbClient tmdb) { this.catalog=catalog; this.tmdb=tmdb; }
    public Optional<Series> candidate(String name) {
        return resolved.computeIfAbsent(normalize(name),q -> tmdb.resolveSeries(name));
    }
    public boolean verify(VerificationQuery context,SearchResult row) {
        Set<Long> expected=context.expectedTvId()==null ? catalog.ids(context.query()) : Set.of(context.expectedTvId());
        if(expected.isEmpty()) expected=catalog.ids(context.originalQuery());
        Optional<Series> live=Optional.empty();
        if(expected.isEmpty() && context.stage()==Stage.VERIFY) {
            live=candidate(context.query());
            if(live.isPresent()) expected=Set.of(live.get().id());
        }
        if(expected.size()!=1) return false;
        long id=expected.iterator().next();
        try {
            var uri=URI.create(row.url());
            String host=uri.getHost();
            if(host!=null && (host.equalsIgnoreCase("www.themoviedb.org") || host.equalsIgnoreCase("themoviedb.org"))) {
                if(uri.getPath().matches("/tv/[0-9]+(?:-[^/]*)?/?"))
                    return uri.getPath().matches("/tv/"+id+"(?:-[^/]*)?/?");
            }
        } catch(IllegalArgumentException ignored) {}
        var names=new HashSet<>(catalog.names(id));
        names.addAll(extraNames.getOrDefault(id,Set.of()));
        live.ifPresent(s -> { names.add(s.originalTitle()); names.add(context.query()); });
        String text=normalize(row.title()+" "+Objects.toString(row.snippet(),""));
        for(String name:names) {
            String normalized=normalize(name);
            if(normalized.matches("[\\p{IsLatin}0-9 .'-]+")) {
                if(Pattern.compile("(?<![\\p{L}\\p{N}])"+Pattern.quote(normalized)+"(?![\\p{L}\\p{N}])").matcher(text).find()) return true;
            } else if(!normalized.isBlank() && text.contains(normalized)) return true;
        }
        return false;
    }
    private static String normalize(String q) { return new QueryProcessor().normalize(q); }
}
