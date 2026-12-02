package com.group12.tvsearch.ai;
import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.fallback.FallbackTypes.Participation;
import com.group12.tvsearch.model.Series;
import com.group12.tvsearch.sources.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
class ActorSearchAdapterTest {
    @Test void participationUsesTvIdentityInsteadOfAiClaim() {
        var catalog=new ResultVerifier.Catalog();
        var adapter=new ActorSearchAdapter(new FixturePersonCreditsSource(),catalog);
        adapter.recognize("[假資料] 林雨晴",null);
        TmdbClient source=title -> Optional.of(new Series(title.equals("[假資料] 已參演")?900101:999999,
            title,"TW","tmdb:tv:900101"));
        var verifier=new ResultVerifier(catalog,source);
        assertEquals(Participation.CONFIRMED,adapter.participation("[假資料] 已參演",verifier));
        assertEquals(Participation.REJECTED,adapter.participation("[假資料] 未參演",verifier));
        assertEquals(Participation.UNCONFIRMED,adapter.participation("[假資料] 無證據",new ResultVerifier(catalog,new NoOpTmdbClient())));
    }
}
