package com.group12.tvsearch.model;
import com.group12.tvsearch.person.ActorSeriesFinder.ActorSeries;
import com.group12.tvsearch.sources.PersonCreditsSource.PersonCandidate;
import java.util.List;
public record ActorSearchResult(String status, String message, List<PersonCandidate> candidates,
        Long selectedPersonId, List<ActorSeries> series) {
    public ActorSearchResult { candidates=List.copyOf(candidates); series=List.copyOf(series); }
    public static ActorSearchResult empty() { return new ActorSearchResult("NOT_AN_ACTOR","",List.of(),null,List.of()); }
}
