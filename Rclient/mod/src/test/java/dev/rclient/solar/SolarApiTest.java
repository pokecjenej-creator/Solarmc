package dev.rclient.solar;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SolarApiTest {
    @Test
    void parsesNewsNewestFirst() {
        String body = """
                {"news":[
                  {"id":1,"title":"Old","body":"a","author":"Sol","createdAt":"2026-11-20T10:00:00Z"},
                  {"id":2,"title":"New","body":"b","author":"Sol","createdAt":"2026-11-25T10:00:00Z"}
                ]}""";
        List<Json.NewsItem> news = Json.parseNews(body);
        assertEquals(2, news.size());
        assertEquals("New", news.get(0).title());
        assertEquals("Old", news.get(1).title());
    }

    @Test
    void parsesWardrobeMergesCapes() {
        String store = """
                {"coins":120,"coinsPerHour":10,"coinsPerInvite":50,
                 "equipped":{"cape":"none","hat":"halo_sun","aura":"none","boots":"none"},
                 "items":[{"id":"halo_sun","slot":"hat","name":"Sun Halo","price":100,"description":"d","owned":true}]}""";
        String cosmetics = """
                {"equipped":"none","hours":3.5,"invites":0,
                 "capes":[{"id":"gold","name":"Gold","requirement":"10 hours","unlocked":true}]}""";
        Json.Wardrobe w = Json.parseWardrobe(store, cosmetics);
        assertEquals(120, w.coins());
        assertEquals("halo_sun", w.equipped().get("hat"));
        assertEquals(1, w.items().size());
        assertTrue(w.items().get(0).owned());
        assertEquals(1, w.solarCapes().size());
        assertEquals("gold", w.solarCapes().get(0).id());
    }

    @Test
    void wardrobeHasTheNewSlots() {
        String store = """
                {"coins":5,"equipped":{"cape":"none","hat":"none","aura":"none","boots":"none","pet":"pet_fox"},"items":[]}""";
        Json.Wardrobe w = Json.parseWardrobe(store, "{\"capes\":[]}");
        assertEquals("pet_fox", w.equipped().get("pet"));
        assertEquals("none", w.equipped().get("back"));
        assertEquals("none", w.equipped().get("face"));
    }

    @Test
    void errorBodyBecomesMessage() {
        SolarApi.Error e = assertThrows(SolarApi.Error.class,
                () -> SolarApi.handle(400, "{\"error\":\"Not enough coins\"}"));
        assertEquals("Not enough coins", e.getMessage());
    }

    @Test
    void unreadableErrorBodyGetsGenericMessage() {
        SolarApi.Error e = assertThrows(SolarApi.Error.class, () -> SolarApi.handle(502, "<html>bad gateway</html>"));
        assertEquals("The Solar Client server sent an unexpected answer.", e.getMessage());
    }

    @Test
    void okBodyIsReturned() {
        assertEquals("{\"ok\":true}", SolarApi.handle(200, "{\"ok\":true}"));
    }

    @Test
    void ignoresUnknownFields() {
        List<Json.NewsItem> news = Json.parseNews("{\"news\":[{\"id\":5,\"title\":\"T\",\"body\":\"B\",\"author\":\"A\","
                + "\"createdAt\":\"2026-11-01T00:00:00Z\",\"image\":\"x.png\",\"pinned\":true}],\"extra\":1}");
        assertEquals(1, news.size());
        assertEquals(5, news.get(0).id());
    }
}
