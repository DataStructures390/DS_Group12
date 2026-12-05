package com.group12.tvsearch.indexing;

import static org.junit.jupiter.api.Assertions.*;
import com.group12.tvsearch.model.*;
import com.group12.tvsearch.sources.*;
import com.group12.tvsearch.ai.*;
import com.group12.tvsearch.person.*;
import java.util.*;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalResultSeriesIdTest {
    @TempDir Path temporary;
    private void save(SqliteMetadataRepository repo,long localId,String external,String title) throws Exception {
        repo.saveSeries(new Series(localId,title,"TW",external),true);
        repo.saveDocument(new MetadataDocument("doc-"+localId,localId,"https://info.example/tv/"+localId,
            title,"[假資料] 真人影集欄位",ResultCategory.SERIES_INFORMATION,"[假資料] checked identity","[假資料] authored"));
    }
    @Test void sqliteForeignKeyUsesTheStoredExternalTmdbIdNotItsInternalId() throws Exception {
        var repo=new SqliteMetadataRepository(temporary.resolve("index.sqlite"));
        save(repo,1,"tmdb:tv:990001","[假資料] 清晨計畫");
        assertEquals(990001L,new MetadataSearchIndex(repo).search("[假資料] 清晨計畫",10,null).results().get(0).result().seriesId());
    }
    @Test void internalIdWithoutExternalEvidenceRemainsNullDespiteItsUrl() throws Exception {
        var repo=new SqliteMetadataRepository(temporary.resolve("index.sqlite"));
        save(repo,990001,null,"[假資料] 清晨計畫");
        assertNull(new MetadataSearchIndex(repo).search("[假資料] 清晨計畫",10,null).results().get(0).result().seriesId());
    }
    @Test void curatedUsesTheExistingCheckedMappingInsteadOfItsInternalId() throws Exception {
        var source=new CuratedSearchProvider(temporary.resolve("curated.sqlite").toString());
        var rows=source.search("Breaking Bad",10,null).results();
        assertFalse(rows.isEmpty()); assertTrue(rows.stream().allMatch(r -> Long.valueOf(1396).equals(r.result().seriesId())));
    }
    @Test void popularNoWebApiPathPreservesDatabaseIdentityWithoutChangingB() throws Exception {
        var path=temporary.resolve("popular.sqlite");
        var store=new PopularCatalogStore(path,500,true,java.time.Clock.systemUTC());
        store.addPage(new TmdbCatalogSource.Page(1,1,List.of(990001L)));
        store.finish(990001,Optional.of(new TmdbCatalogSource.Basic(new Series(990001,"[假資料] 清晨計畫","TW","tmdb:tv:990001"),
            "[假資料] 清晨計畫","zh","2020-01-01")));
        var source=new PopularSearchProvider(store);
        var people=new TmdbConfiguration().personCreditsSource(new NoOpTmdbClient(),"none");
        var integration=new FallbackIntegration(new NoOpWebSearchClient(),new NoOpTmdbClient(),people,
            new ActorRecognizer(people,q -> false),new ActorSeriesFinder(people),new NoOpAiSuggester(),q -> List.of(),
            Optional.of(source),Optional.empty(),null,path.toString(),300,256,1,2,6,3,45,5,10,60);
        var rows=integration.search("[假資料] 清晨計畫",10,null,null).results();
        assertFalse(rows.isEmpty()); assertTrue(rows.stream().allMatch(r -> Long.valueOf(990001).equals(r.result().seriesId())));
    }
}
