package com.group12.tvsearch.model;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;

class SiteNodeTest {
    @Test void fourArgumentConstructorKeepsExistingCallersAvailableInJson() throws Exception {
        var children=new ArrayList<SiteNode>();
        var node=new SiteNode("https://drama.example/","[假資料] root",0,children);
        children.add(new SiteNode("https://drama.example/leaf","[假資料] leaf",0,List.of()));
        assertTrue(node.children().isEmpty());
        assertTrue(new ObjectMapper().valueToTree(node).path("contentAvailable").asBoolean());
    }
    @Test void unavailableContentIsDistinctFromAnAvailableZeroScorePage() throws Exception {
        var available=new SiteNode("https://drama.example/leaf","[假資料] leaf",0,List.of());
        var missing=new SiteNode("https://drama.example/unavailable","[假資料] missing",0,List.of(),false);
        var mapper=new ObjectMapper();
        assertTrue(available.contentAvailable()); assertFalse(missing.contentAvailable());
        var json=mapper.readTree(mapper.writeValueAsString(missing));
        assertFalse(json.path("contentAvailable").asBoolean(true));
        assertEquals(missing,mapper.treeToValue(json,SiteNode.class));
    }
}
