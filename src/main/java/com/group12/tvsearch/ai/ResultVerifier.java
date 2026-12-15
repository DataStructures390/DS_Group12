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
        private final Map<String,Set<Long>> localDocuments=new HashMap<>();
        private static String documentKey(String url,String title,String body) { return url+"\u0000"+title+"\u0000"+body; }
        private void localDocument(MetadataDocument document,long tmdbId) {
            localDocuments.computeIfAbsent(documentKey(document.url(),document.title(),document.body()),k -> new HashSet<>()).add(tmdbId);
        }
        public SearchResult localResult(SearchResult row) {
            var ids=localDocuments.getOrDefault(documentKey(row.url(),row.title(),row.snippet()),Set.of());
            return row.withSeriesId(ids.size()==1?ids.iterator().next():null);
        }
        public Catalog() {}
        public void add(long id,String title) {
            if(title==null || title.isBlank()) return;
            names.computeIfAbsent(id,k -> new HashSet<>()).add(title);
            ids.computeIfAbsent(normalize(title),k -> new HashSet<>()).add(id);
            originals.putIfAbsent(id,title);
        }
        private final Map<Long,Integer> years=new HashMap<>();
        private final Map<Long,String> countries=new HashMap<>();
        public String country(long id) { return countries.getOrDefault(id,""); }
        /** First-air year of a series, from TMDB metadata only. */
        public void addYear(long id,int year) { if(year>=1900 && year<=2100) years.putIfAbsent(id,year); }
        public OptionalInt year(long id) { var y=years.get(id); return y==null ? OptionalInt.empty() : OptionalInt.of(y); }
        public Set<Long> ids(String title) { return Set.copyOf(ids.getOrDefault(normalize(title),Set.of())); }
        public Set<String> names(long id) { return Set.copyOf(names.getOrDefault(id,Set.of())); }
        public String original(long id,String fallback) { return originals.getOrDefault(id,fallback); }
        /** Read-only: first-air years already stored by the popular import (tmdb_basic). Missing table means no years. */
        static void loadYears(Catalog c,String database) {
            // Never let the JDBC driver create a new empty database file.
            if(database==null || !java.nio.file.Files.isRegularFile(Path.of(database))) return;
            try(var connection=java.sql.DriverManager.getConnection("jdbc:sqlite:"+Path.of(database).toAbsolutePath());
                var statement=connection.createStatement();
                var rows=statement.executeQuery("SELECT series_id, first_air_date FROM tmdb_basic WHERE first_air_date <> ''")) {
                while(rows.next()) {
                    String date=rows.getString(2);
                    if(date!=null && date.matches("(19|20)\\d{2}-\\d{2}-\\d{2}")) c.addYear(rows.getLong(1),Integer.parseInt(date.substring(0,4)));
                }
            } catch(java.sql.SQLException e) {
                // Older databases without tmdb_basic simply contribute no years.
            }
        }
        public static Catalog load(Optional<PopularSearchProvider> popular,String database) throws Exception {
            var c=new Catalog();
            if(popular.isPresent()) {
                var store=new PopularCatalogStore(Path.of(database),500,false,Clock.systemUTC());
                var snapshot=store.snapshot();
                snapshot.series().forEach(s -> { c.add(s.id(),s.originalTitle()); c.countries.put(s.id(),s.originCountry()); });
                for(var document:snapshot.documents()) for(var series:snapshot.series())
                    if(document.seriesId()==series.id() && ("tmdb:tv:"+series.id()).equals(series.externalId())) c.localDocument(document,series.id());
                snapshot.aliases().forEach(a -> c.add(a.alias().seriesId(),a.alias().title()));
                store.entries().forEach(e -> c.add(e.id(),e.displayTitle()));
                PopularTranslationStore.load(store).forEach(t -> c.add(t.seriesId(),t.title()));
                loadYears(c,database);
            }
            var mapper=new ObjectMapper();
            try(var stream=Catalog.class.getResourceAsStream("/data/curated-tmdb-identities.json")) {
                var identities=mapper.readTree(stream).path("identities");
                var entries=CuratedCatalog.load().series();
                for(var identity:identities) for(var e:entries) if(e.id()==identity.path("localSeriesId").asLong()) {
                    long id=identity.path("tmdbId").asLong(); c.add(id,e.originalTitle()); c.countries.put(id,e.country());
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
    private final Map<String,Set<Long>> extraOwners=new ConcurrentHashMap<>();
    private final Map<Long,Integer> extraYears=new ConcurrentHashMap<>();
    private final Queue<String> pending=new java.util.concurrent.ConcurrentLinkedQueue<>();

    /** PASS enters formal results; REJECT and PENDING do not. PENDING means "maybe, but no distinguishing evidence". */
    public enum Verdict { PASS, REJECT, PENDING }
    public record Decision(Verdict verdict,String reason,Long seriesId) {
        public Decision(Verdict verdict,String reason) { this(verdict,reason,null); }
    }
    private final Map<SearchResult,Set<Long>> passed=new ConcurrentHashMap<>();
    /** Per-search evidence from completed verification, never a fresh lookup or URL/title inference. */
    public SearchResult verifiedResult(SearchResult row) {
        var ids=passed.getOrDefault(row,Set.of());
        return row.withSeriesId(ids.size()==1?ids.iterator().next():null);
    }

    static final int MAX_PENDING_REASONS=10;
    /** Hosts whose pages are word definitions, never evidence for a TV identity. */
    static final List<String> DICTIONARY_HOSTS=List.of("wiktionary.org","merriam-webster.com","dictionary.com",
        "dictionary.cambridge.org","collinsdictionary.com","oxfordlearnersdictionaries.com","oed.com","thefreedictionary.com",
        "vocabulary.com","ldoceonline.com","urbandictionary.com","moedict.tw","dict.revised.moe.edu.tw",
        "dict.concised.moe.edu.tw","zdic.net","hanyu.baidu.com","dict.naver.com","kotobank.jp","weblio.jp","jisho.org",
        "dictionary.goo.ne.jp","dict.youdao.com","dict.cn",
        "thesaurus.com","synonyms.com","wordhippo.com","powerthesaurus.org","vocabulary.com.tw");
    /** Encyclopedias: an article counts only when its title, snippet or URL marks it as a TV series. */
    static final List<String> ENCYCLOPEDIA_HOSTS=List.of("wikipedia.org","wikiwand.com","baike.baidu.com",
        "baike.sogou.com","baike.so.com","namu.wiki","britannica.com");
    static final List<String> SERIES_MARKERS=List.of("tv series","television series","tv show","television show",
        "miniseries","mini-series","limited series","web series","drama series","sitcom","tv_series","tv_program",
        "電視劇","电视剧","影集","劇集","剧集","連續劇","连续剧","迷你劇","迷你剧","電視節目","电视节目","ドラマ","드라마");
    private static final Pattern GENERAL_ENTRY = Pattern.compile(
        "\\b(?:disambiguation|synonyms?|antonyms?|thesaurus|dictionary|definition)\\b|消歧[義义]|同[義义][詞词]|反[義义][詞词]");
    private static final Pattern EPISODE = Pattern.compile(
        "\\b(?:episodes?|season\\s*\\d+|s\\d+e\\d+)\\b|第[一二三四五六七八九十0-9]+[集季]|美劇|美剧|德劇|德剧");
    private static final Pattern WORK_PATH = Pattern.compile(
        "/(?:tv|series|shows|title|tv-shows)/[^/]+");
    /** Only years stated as the work's premiere; posting dates and review years are ignored on purpose. */
    private static final Pattern PREMIERE_YEAR=Pattern.compile(
        "(19\\d{2}|20\\d{2})\\s*年\\s*(?:首播|開播|开播)"
        +"|首播(?:於|于|日期)?\\s*[:：]?\\s*(19\\d{2}|20\\d{2})"
        +"|(?:premiered|first aired)\\s+(?:on\\s+|in\\s+)?(?:[a-z]+\\s+\\d{1,2},?\\s+)?(19\\d{2}|20\\d{2})"
        +"|(19\\d{2}|20\\d{2})\\s+(?:[a-z]+\\s+){0,2}(?:tv|television|web)\\s+(?:series|show)");
    private static final Pattern YEAR=Pattern.compile("(?<!\\d)(19\\d{2}|20\\d{2})(?!\\d)");

    public void addIdentity(long id,String name) {
        if(name!=null && !name.isBlank()) {
            extraNames.computeIfAbsent(id,k -> ConcurrentHashMap.newKeySet()).add(name);
            extraOwners.computeIfAbsent(normalize(name),k -> ConcurrentHashMap.newKeySet()).add(id);
        }
    }
    /** Same as addIdentity(id,name) plus a TMDB first-air date (yyyy-MM-dd); a blank date adds no year. */
    public void addIdentity(long id,String name,String firstAirDate) {
        addIdentity(id,name);
        if(firstAirDate!=null && firstAirDate.matches("(19|20)\\d{2}(-\\d{2}-\\d{2})?"))
            extraYears.putIfAbsent(id,Integer.parseInt(firstAirDate.substring(0,4)));
    }
    public ResultVerifier(Catalog catalog,TmdbClient tmdb) { this.catalog=catalog; this.tmdb=tmdb; }
    public Optional<Series> candidate(String name) {
        return resolved.computeIfAbsent(normalize(name),q -> tmdb.resolveSeries(name));
    }

    /** C's boolean contract: only PASS is identity evidence. PENDING reasons are kept for diagnostics. */
    public boolean verify(VerificationQuery context,SearchResult row) {
        var decision=decide(context,row);
        if(decision.verdict()!=Verdict.PASS) return false;
        passed.compute(row,(key,old) -> {
            var ids=new HashSet<Long>(old==null?Set.of():old); ids.add(decision.seriesId()); return Set.copyOf(ids);
        });
        return true;
    }

    /** Pending reasons seen by this verifier, in order, without duplicates. */
    public List<String> pendingReasons() {
        return pending.stream().distinct().limit(MAX_PENDING_REASONS).toList();
    }

    public Decision decide(VerificationQuery context,SearchResult row) {
        Set<Long> expected=context.expectedTvId()==null ? catalog.ids(context.query()) : Set.of(context.expectedTvId());
        if(expected.isEmpty()) expected=catalog.ids(context.originalQuery());
        Optional<Series> live=Optional.empty();
        if(expected.isEmpty() && context.stage()==Stage.VERIFY) {
            live=candidate(context.query());
            if(live.isPresent()) expected=Set.of(live.get().id());
        }
        String host=host(row.url());
        if(expected.isEmpty()) return reject("沒有可對應的影集身分");
        if(expected.size()>1) return pending("查詢對應多部同名作品，無法判斷是哪一部",host);
        long id=expected.iterator().next();
        if(host!=null && isHost(host,DICTIONARY_HOSTS)) return reject("字典詞條，不是影集頁面");
        if(host!=null && (host.equals("www.themoviedb.org") || host.equals("themoviedb.org"))) {
            String path=URI.create(row.url()).getPath();
            if(path.matches("/tv/[0-9]+(?:-[^/]*)?/?"))
                return path.matches("/tv/"+id+"(?:-[^/]*)?/?") ? new Decision(Verdict.PASS,"TMDB TV ID 相符",id)
                    : reject("TMDB TV ID 不符");
        }
        var names=new HashSet<>(catalog.names(id));
        names.addAll(extraNames.getOrDefault(id,Set.of()));
        live.ifPresent(s -> { names.add(s.originalTitle()); names.add(context.query()); });
        String text=normalize(row.title()+" "+Objects.toString(row.snippet(),""));
        List<String> matched=new ArrayList<>();
        for(String name:names) {
            String normalized=normalize(name);
            if(!normalized.isBlank() && contains(text,normalized)) matched.add(normalized);
        }
        if(matched.isEmpty()) return reject("標題與摘要沒有這部影集的名稱");
        String path = host == null ? "" : normalize(Objects.toString(URI.create(row.url()).getPath(),"")).replace('_',' ');
        if (GENERAL_ENTRY.matcher(normalize(row.title())+" "+path).find())
            return reject("一般詞條或消歧義頁面");
        boolean seriesMarker = SERIES_MARKERS.stream().anyMatch(m -> text.contains(m) || path.contains(m));
        if(host!=null && isHost(host,ENCYCLOPEDIA_HOSTS)
                && !seriesMarker)
            return reject("百科一般詞條，沒有影集標示");
        Set<Integer> years=premiereYears(text,matched);
        OptionalInt expectedYear=extraYears.containsKey(id) ? OptionalInt.of(extraYears.get(id)) : catalog.year(id);
        if(expectedYear.isPresent() && !years.isEmpty()) {
            return years.contains(expectedYear.getAsInt()) ? new Decision(Verdict.PASS,"首播年份相符",id)
                : reject("首播年份不符（網頁 "+years+"，預期 "+expectedYear.getAsInt()+"）");
        }
        // A single Latin word often matches unrelated pages. Keep verified local records intact.
        String source = Objects.toString(row.source(),"");
        boolean web = source.startsWith("TAVILY") || source.startsWith("BRAVE");
        if (web && matched.stream().allMatch(n -> n.matches("\\p{IsLatin}+"))
                && years.isEmpty() && !seriesMarker && !EPISODE.matcher(text).find() && !WORK_PATH.matcher(path).find())
            return pending("單字劇名缺少影集證據",host);
        boolean shared=matched.stream().anyMatch(n -> { var owners=new HashSet<>(catalog.ids(n)); owners.addAll(extraOwners.getOrDefault(n,Set.of())); return owners.size()>1 || (!owners.isEmpty() && !owners.contains(id)); });
        if(shared) return pending(years.isEmpty() ? "同名作品，網頁沒有首播年份或 TV ID 可區別"
            : "同名作品，缺少可比對的首播年份",host);
        return new Decision(Verdict.PASS,"劇名相符",id);
    }

    /** Years written as this work's premiere: right after the title in parentheses, or an explicit premiere phrase. */
    static Set<Integer> premiereYears(String text,List<String> names) {
        Set<Integer> years=new TreeSet<>();
        for(String name:names) {
            var m=Pattern.compile(Pattern.quote(name)+"\\s*\\(([^()]{0,40})\\)").matcher(text);
            while(m.find()) { var y=YEAR.matcher(m.group(1)); if(y.find()) years.add(Integer.parseInt(y.group(1))); }
        }
        var p=PREMIERE_YEAR.matcher(text);
        while(p.find()) for(int g=1;g<=p.groupCount();g++) if(p.group(g)!=null) years.add(Integer.parseInt(p.group(g)));
        return years;
    }

    private static boolean contains(String text,String name) {
        if(name.matches("[\\p{IsLatin}0-9 .'-]+"))
            return Pattern.compile("(?<![\\p{L}\\p{N}])"+Pattern.quote(name)+"(?![\\p{L}\\p{N}])").matcher(text).find();
        return text.contains(name);
    }
    private static boolean isHost(String host,List<String> domains) {
        return domains.stream().anyMatch(d -> host.equals(d) || host.endsWith("."+d));
    }
    private static String host(String url) {
        try { var h=URI.create(url).getHost(); return h==null ? null : h.toLowerCase(Locale.ROOT); }
        catch(IllegalArgumentException e) { return null; }
    }
    private static Decision reject(String reason) { return new Decision(Verdict.REJECT,reason); }
    private Decision pending(String reason,String host) {
        pending.add(reason+(host==null?"":"（"+host+"）"));
        return new Decision(Verdict.PENDING,reason);
    }
    private static String normalize(String q) { return new QueryProcessor().normalize(q); }
}
