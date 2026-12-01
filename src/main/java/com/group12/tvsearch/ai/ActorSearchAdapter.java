package com.group12.tvsearch.ai;

import com.group12.tvsearch.person.*;
import com.group12.tvsearch.sources.*;
import com.group12.tvsearch.model.ActorSearchResult;
import com.group12.tvsearch.fallback.FallbackTypes.*;
import java.util.*;

/** Per-search state. B retains recognition/filter/order rules; A adapts IDs and display language. */
public final class ActorSearchAdapter {
    private final ActorRecognizer recognizer;
    private final ActorSeriesFinder finder;
    private final ResultVerifier.Catalog catalog;
    private final PersonCreditsSource source;
    private ActorSearchResult result=ActorSearchResult.empty();
    public ActorSearchAdapter(PersonCreditsSource source,ResultVerifier.Catalog catalog) {
        this(source,catalog,new ActorRecognizer(source,q -> !catalog.ids(q).isEmpty()),new ActorSeriesFinder(source));
    }
    public ActorSearchAdapter(PersonCreditsSource source,ResultVerifier.Catalog catalog,
            ActorRecognizer recognizer,ActorSeriesFinder finder) {
        this.source=source; this.catalog=catalog; this.recognizer=recognizer; this.finder=finder;
    }
    public ActorSearchResult recognize(String q,Long selected) {
        try {
            var found=recognizer.recognize(q);
            if(found.seriesFirst()) return result;
            if(found.actors().isEmpty()) {
                if(selected!=null) result=new ActorSearchResult("INVALID_SELECTION","所選演員不在本次候選清單。",List.of(),null,List.of());
                return result;
            }
            if(selected!=null && found.actors().stream().noneMatch(p -> p.personId()==selected))
                return result=new ActorSearchResult("INVALID_SELECTION","所選演員不在本次候選清單。",found.actors(),null,List.of());
            if(found.actors().size()>1 && selected==null)
                return result=new ActorSearchResult("SEVERAL_ACTORS","有同名演員，請先選擇。",found.actors(),null,List.of());
            long id=selected==null ? found.actors().get(0).personId() : selected;
            var series=finder.seriesOf(id);
            return result=new ActorSearchResult("ONE_ACTOR",series.isEmpty() ? "這位演員沒有符合範圍的影集。" : "演出的影集",found.actors(),id,series);
        } catch(TmdbAccessException e) {
            return result=new ActorSearchResult("UNAVAILABLE","暫時無法查詢演員",List.of(),null,List.of());
        }
    }
    public ActorMatches matches() {
        return new ActorMatches(result.series().stream().limit(3)
            .map(s -> new ActorWork(s.tmdbTvId(),catalog.original(s.tmdbTvId(),s.originalName().isBlank()?s.name():s.originalName()))).toList(),
            result.status().equals("SEVERAL_ACTORS"));
    }
    public Participation participation(String candidate,ResultVerifier verifier) {
        if(result.selectedPersonId()==null) return Participation.UNCONFIRMED;
        var identity=verifier.candidate(candidate);
        if(identity.isEmpty()) return Participation.UNCONFIRMED;
        return source.tvCredits(result.selectedPersonId()).stream().anyMatch(c -> c.tvId()==identity.get().id())
            ? Participation.CONFIRMED : Participation.REJECTED;
    }
}
