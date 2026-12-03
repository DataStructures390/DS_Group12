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
        var matches=new ArrayList<SeriesCandidate>();
        for(var c:found.items()) if((year==null || year.equals(c.year()))
                && (country==null || Arrays.asList(c.originCountry().split(",")).contains(country.toUpperCase(Locale.ROOT)))) matches.add(c);
        if(found.items().isEmpty() && found.complete()) return new Selection(base,List.of(),null,null,false);
        if(matches.size()!=1 || !found.complete()) return new Selection(base,found.items(),null,null,true);
        var choice=matches.get(0);
        var verified=local?Optional.of(new Series(choice.tvId(),choice.originalTitle(),choice.originCountry(),"tmdb:tv:"+choice.tvId()))
            :tmdb.resolveSeriesById(choice.tvId());
        if(verified.isEmpty()) return new Selection(base,List.of(),null,null,false);
        var processor=new QueryProcessor();
        if(verified.get().id()!=choice.tvId()
                || !(processor.normalize(verified.get().originalTitle()).equals(processor.normalize(choice.originalTitle()))
                    || processor.normalize(verified.get().originalTitle()).equals(processor.normalize(choice.title())))
                || (!choice.originCountry().isBlank() && !new HashSet<>(Arrays.asList(verified.get().originCountry().split(",")))
                    .containsAll(Arrays.asList(choice.originCountry().split(",")))))
            throw new TmdbAccessException(TmdbAccessException.Reason.ID_MISMATCH);
        return new Selection(base,found.items(),choice,verified.get(),false);
    }
    static String message(Selection result) {
        return "找到多部同名影集或候選尚未完整，請補國家或年份後再搜尋："
            +String.join("；",result.candidates().stream().map(SeriesCandidate::selectionQuery).toList())+"。未自行選擇作品。";
    }
}
