package com.group12.tvsearch.ai;

import com.group12.tvsearch.model.*;
import com.group12.tvsearch.person.*;
import com.group12.tvsearch.sources.*;
import java.util.*;
import java.io.StringReader;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CharacterHintsTest {
    @Test void onlyExactNamesWithOneKnownWorkRewriteTheQuery() throws Exception {
        var hints = new CharacterHints();
        var catalog = new ResultVerifier.Catalog();
        assertEquals("宜修", hints.resolve("宜修", catalog, true).query());
        catalog.add(900001L,"後宮甄嬛傳");
        for (String q : List.of("烏拉","烏拉那拉","宜修","華妃")) {
            var selected = hints.resolve(q, catalog, true);
            assertEquals("後宮甄嬛傳", selected.query());
            assertTrue(selected.hints().get(0).searched());
        }
        assertTrue(hints.resolve("宜修心得",catalog,true).hints().isEmpty());
        catalog.add(900002L,"華妃");
        assertEquals("華妃", hints.resolve("華妃",catalog,true).query());
        catalog.add(900003L,"後宮甄嬛傳");
        assertEquals("宜修", hints.resolve("宜修",catalog,true).query());
    }

    @Test void multipleWorksStayAsChoices() throws Exception {
        var hints = new CharacterHints(new StringReader("""
            term,work,mediaType,character,source,checked
            甲,劇甲,LIVE_ACTION,甲,[假資料],2026-12-15
            甲,劇乙,LIVE_ACTION,甲,[假資料],2026-12-15
            """));
        var catalog = new ResultVerifier.Catalog();
        catalog.add(900001L,"劇甲"); catalog.add(900002L,"劇乙");
        var selected = hints.resolve("甲",catalog,true);
        assertEquals("甲",selected.query());
        assertEquals(2,selected.hints().size());
        assertTrue(selected.hints().stream().noneMatch(CharacterHint::searched));
    }

    @Test void bossyCeoTermsOfferTheSameThreeWorksWithoutAiOrAnArbitrarySelection() throws Exception {
        var titles = List.of("命中注定我愛你", "社內相親", "金秘書為何那樣");
        var catalog = new ResultVerifier.Catalog();
        for (int i = 0; i < titles.size(); i++) catalog.add(900001L + i, titles.get(i));
        var hints = new CharacterHints();
        var service = integration((q, n) -> List.of());
        for (String query : List.of("霸道總裁", "霸總")) {
            var selection = hints.resolve(query, catalog, false);
            assertEquals(query, selection.query());
            assertEquals(titles, selection.hints().stream().map(CharacterHint::work).toList());
            assertTrue(selection.hints().stream().allMatch(h ->
                h.mediaType() == CharacterHint.MediaType.LIVE_ACTION && !h.searched()));
            var response = service.search(query, 10, null, null);
            assertEquals(selection.hints(), response.characterHints());
            assertEquals(0, response.diagnostics().aiRequests());
            assertTrue(response.aiCandidates().isEmpty());
            assertTrue(response.results().isEmpty());
        }
        assertTrue(hints.resolve("霸總心得", catalog, true).hints().isEmpty());
    }

    @Test void animationNeverRewritesAndMayBeHidden() throws Exception {
        var hints = new CharacterHints();
        var catalog = new ResultVerifier.Catalog();
        catalog.add(900001L,"葬送的芙莉蓮");
        for (String q : List.of("吉伊卡哇","芙莉蓮","葬送的芙莉蓮")) {
            var selection = hints.resolve(q,catalog,true);
            assertEquals(q,selection.query());
            assertEquals(CharacterHint.MediaType.ANIMATION, selection.hints().get(0).mediaType());
            assertTrue(hints.resolve(q,catalog,false).hints().isEmpty());
        }
        assertFalse(hints.resolve("芙莉蓮",catalog,true).hints().get(0).searched());
    }

    private static SearchResult page(String id, String title) {
        return new SearchResult("https://hints.example/"+id,"[假資料] "+title,"","TAVILY_FIXTURE",
            ResultCategory.SERIES_INFORMATION,100,100,100,100);
    }
    private static FallbackIntegration integration(WebSearchClient web) throws Exception {
        var people = new TmdbConfiguration().personCreditsSource(new NoOpTmdbClient(),"none");
        return new FallbackIntegration(web,new NoOpTmdbClient(),people,new ActorRecognizer(people,q -> false),
            new ActorSeriesFinder(people),new NoOpAiSuggester(),q -> List.of(),Optional.empty(),Optional.empty(),
            null,"unused",300,256,1,2,6,3,45,5,10,60);
    }

    @Test void mediaBeyondTheFirstFiveCanStillReachTheExtensionSection() throws Exception {
        var service = integration((q,n) -> q.endsWith("影視作品") ? List.of(
            page("1","水果"),page("2","果汁"),page("3","果園"),page("4","果樹"),page("5","果醬"),
            page("6","芒果 [電影]")) : List.of());
        var result = service.search("芒果",10,null,null);
        assertEquals(5,result.outOfScope().size());
        assertEquals("電影",result.outOfScope().get(0).reason());
        assertTrue(result.results().isEmpty());
    }

    @Test void bothSwitchesCanBeDisabledWithoutLosingLiveHints() throws Exception {
        var calls = new CopyOnWriteArrayList<String>();
        var service = integration((q,n) -> { calls.add(q); return List.of(); });
        service.configureHints(false,false);
        assertTrue(service.search("芙莉蓮",10,null,null).characterHints().isEmpty());
        assertEquals("芙莉蓮",calls.get(0));
        assertEquals(1,service.search("老白",10,null,null).characterHints().size());
        assertTrue(calls.stream().noneMatch(q -> q.endsWith("影視作品")));
    }

    @Test void oneExtraWebLookupPrioritizesMediaAndSharesSnapshot() throws Exception {
        var calls = new CopyOnWriteArrayList<String>();
        var service = integration(new WebSearchClient() {
            public List<SearchResult> search(String q,int n) {
                calls.add(q);
                if (q.endsWith("影視作品")) return List.of(page("a","芒果 [動畫]"),page("b","芒果影劇專訪"),
                    page("a#fragment","芒果 [動畫]"),page("c","芒果 [電影]"),page("d","芒果劇情介紹"));
                return List.of(page("fruit","芒果水果介紹"));
            }
            public WebSearchOutcome searchOutcome(String q,int n) {
                return new WebSearchOutcome(search(q,n),null,1,false);
            }
        });
        var result = service.search("芒果",10,null,null);
        assertEquals(1,Collections.frequency(calls,"芒果 動畫 電影 影視作品"));
        assertEquals(calls.size(),result.diagnostics().webRequests());
        assertEquals(calls.size(),result.diagnostics().logicalSearches());
        assertTrue(result.results().isEmpty());
        assertEquals(List.of("a","b","c","d","fruit"),result.outOfScope().stream()
            .map(r -> r.url().substring(r.url().lastIndexOf('/')+1)).toList());
        assertEquals("動畫",result.outOfScope().get(0).reason());
        assertTrue(service.search("芒果",10,null,null).diagnostics().snapshotHit());
        assertEquals(1,Collections.frequency(calls,"芒果 動畫 電影 影視作品"));
    }

    @Test void verifiedResultsSkipBroadenAndHintsNeverLeakToTitle() throws Exception {
        var calls = new CopyOnWriteArrayList<String>();
        var service = integration((q,n) -> {
            calls.add(q);
            return List.of(page("1","Breaking Bad 真人影集"),page("2","Breaking Bad 真人影集"),
                page("3","Breaking Bad 真人影集"));
        });
        var result = service.search("海森堡",10,null,null);
        assertEquals("海森堡",result.query());
        assertEquals(3,result.results().size());
        assertTrue(result.message().contains("絕命毒師"));
        assertTrue(result.characterHints().get(0).searched());
        var direct = service.search("絕命毒師",10,null,null);
        assertTrue(direct.characterHints().isEmpty());
        assertTrue(direct.diagnostics().snapshotHit());
        assertFalse(direct.message().contains("海森堡"));
        assertEquals(List.of("絕命毒師"),calls);
    }

    @Test void symbolsAndEmojiNeverReachTheProviderButNumericTitlesCan() throws Exception {
        var calls = new CopyOnWriteArrayList<String>();
        var service = integration((q,n) -> { calls.add(q); return List.of(); });
        for (String query : List.of("   ","？！……！！！","🎬🍎","1️⃣","👨‍👩‍👧","🆒")) {
            var response = service.search(query,10,null,null);
            assertEquals("EMPTY_QUERY",response.status());
            assertEquals(0,response.diagnostics().webRequests());
            assertNull(response.aiNotice());
        }
        assertTrue(calls.isEmpty());
        service.search("24",10,null,null);
        assertEquals("24",calls.get(0));
    }

    @Test void actorVariantsUseOneVerifiedWorkWithoutFuzzyMatching() throws Exception {
        var hints = new CharacterHints();
        var catalog = new ResultVerifier.Catalog();
        assertTrue(hints.resolve("Bryan Cranston",catalog,true).hints().isEmpty());
        catalog.add(900001,"絕命毒師");
        for (String q : List.of("bRyAn CRANSTON","BryanCranston","布萊恩克蘭斯頓",
                "布萊恩·克蘭斯頓","布萊恩 ・ 克蘭斯頓","布萊恩克雷斯頓")) {
            var result = hints.resolve(q,catalog,false);
            assertEquals("絕命毒師",result.query());
            assertTrue(result.actor());
            assertEquals(1,result.hints().size());
            var hint = result.hints().get(0);
            assertTrue(hint.searched());
            assertEquals("演員 Bryan Cranston → 絕命毒師",hint.label());
            assertEquals(CharacterHint.MediaType.LIVE_ACTION,hint.mediaType());
        }
        assertTrue(hints.resolve("Bryan Cransto",catalog,true).hints().isEmpty());
        assertTrue(hints.resolve("老·白",catalog,true).hints().isEmpty());
        catalog.add(900002,"Bryan Cranston");
        assertEquals("Bryan Cranston",hints.resolve("Bryan Cranston",catalog,true).query());
    }

    @Test void actorWithTwoKnownWorksOnlyOffersChoices() throws Exception {
        var hints = new CharacterHints();
        var catalog = new ResultVerifier.Catalog();
        catalog.add(900001,"絕命毒師");
        catalog.add(900002,"絕命律師");
        for (String q : List.of("Jonathan Banks","強納森・班克斯")) {
            var selection = hints.resolve(q,catalog,true);
            assertEquals(q,selection.query());
            assertEquals(List.of("絕命毒師","絕命律師"),selection.hints().stream().map(CharacterHint::work).toList());
            assertTrue(selection.hints().stream().noneMatch(CharacterHint::searched));
        }
    }

    @Test void actorLookupSharesTitleCacheWithoutChangingRoleHints() throws Exception {
        var calls = new CopyOnWriteArrayList<String>();
        var service = integration((q,n) -> {
            calls.add(q);
            return List.of(page("1","Breaking Bad 真人影集"),page("2","Breaking Bad 真人影集"),
                page("3","Breaking Bad 真人影集"));
        });
        var actor = service.search("布萊恩克蘭斯頓",10,null,null);
        assertTrue(actor.message().contains("演員「布萊恩克蘭斯頓」→《絕命毒師》"));
        assertEquals(3,actor.results().size());
        assertEquals(0,actor.diagnostics().aiRequests());
        assertTrue(service.search("Bryan Cranston",10,null,null).diagnostics().snapshotHit());
        var role = service.search("老白",10,null,null);
        assertTrue(role.message().contains("角色"));
        assertFalse(role.message().contains("演員"));
        assertEquals(List.of("絕命毒師"),calls);
    }
}
