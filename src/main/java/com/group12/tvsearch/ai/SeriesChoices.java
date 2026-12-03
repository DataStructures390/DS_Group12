package com.group12.tvsearch.ai;

import com.group12.tvsearch.model.*;
import com.group12.tvsearch.query.QueryProcessor;
import com.group12.tvsearch.sources.*;
import java.util.*;
import java.util.regex.Pattern;

/** A-only bridge: discover exact-name choices before actor/AI fallback; no guessed aliases. */
final class SeriesChoices {
    private static final Pattern QUALIFIED=Pattern.compile("^(.*?)\\s*\\((?:(19\\d{2}|20\\d{2})(?:\\s+([a-z]{2}))?|([a-z]{2}))\\)$",Pattern.CASE_INSENSITIVE);
    record Selection(String query,List<SeriesCandidate> candidates,SeriesCandidate chosen,Series verified,boolean ambiguous) {}
    static Selection resolve(String query,TmdbClient tmdb,ResultVerifier.Catalog catalog) {
        var parser=QUALIFIED.matcher(query.trim());
        String base=query; Integer year=null; String country=null;
        if(parser.matches()) {
            base=parser.group(1).trim(); year=parser.group(2)==null?null:Integer.parseInt(parser.group(2));
            country=parser.group(3)==null?parser.group(4):parser.group(3);
        }
        var cached=catalog.ids(base);
        boolean local=!cached.isEmpty();
        TmdbClient.Candidates found;
        if(local) {
            var choices=new ArrayList<SeriesCandidate>();
            for(long id:new TreeSet<>(cached)) choices.add(new SeriesCandidate(id,base,catalog.original(id,base),catalog.country(id),
                catalog.year(id).isPresent()?Integer.toString(catalog.year(id).getAsInt()):""));
            found=new TmdbClient.Candidates(choices,true);
        } else found=tmdb.seriesCandidates(base);
        // Search rows are names, not scope evidence. Check every external candidate BEFORE
        // deciding ambiguity; an animation/reality title must not block actor/AI recovery.
        var eligible=new ArrayList<SeriesCandidate>();
        var identities=new HashMap<Long,Series>();
        for(var c:found.items()) {
            var identity=local?Optional.of(new Series(c.tvId(),c.originalTitle(),c.originCountry(),"tmdb:tv:"+c.tvId()))
                :tmdb.resolveSeriesById(c.tvId());
            if(identity.isEmpty()) continue;
            checkIdentity(c,identity.get());
            eligible.add(c); identities.put(c.tvId(),identity.get());
        }
        var matches=new ArrayList<SeriesCandidate>();
        for(var c:eligible) if((year==null || year.equals(c.year()))
                && (country==null || Arrays.asList(c.originCountry().split(",")).contains(country.toUpperCase(Locale.ROOT)))) matches.add(c);
        if(eligible.isEmpty()) return new Selection(base,List.of(),null,null,false);
        if(matches.size()!=1 || !found.complete()) return new Selection(base,List.copyOf(eligible),null,null,true);
        var choice=matches.get(0);
        return new Selection(base,List.copyOf(eligible),choice,identities.get(choice.tvId()),false);
    }
    private static void checkIdentity(SeriesCandidate choice,Series verified) {
        var processor=new QueryProcessor();
        if(verified.id()!=choice.tvId()
                || !(processor.normalize(verified.originalTitle()).equals(processor.normalize(choice.originalTitle()))
                    || processor.normalize(verified.originalTitle()).equals(processor.normalize(choice.title())))
                || (!choice.originCountry().isBlank() && !new HashSet<>(Arrays.asList(verified.originCountry().split(",")))
                    .containsAll(Arrays.asList(choice.originCountry().split(",")))))
            throw new TmdbAccessException(TmdbAccessException.Reason.ID_MISMATCH);
    }
    static String message(Selection result) {
        return "找到多部同名影集或候選尚未完整，請補國家或年份後再搜尋："
            +String.join("；",result.candidates().stream().map(SeriesCandidate::selectionQuery).toList())+"。未自行選擇作品。";
    }
}
