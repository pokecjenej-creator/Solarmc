package dev.rclient.solar;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SocialJsonTest {
    @Test
    void parsesOutfitsAndApplyResult() {
        SocialJson.Outfits o = SocialJson.parseOutfits("""
                {"max":10,"outfits":[
                  {"id":4,"name":"PvP","items":{"cape":"aurora","hat":"none","aura":"aura_sparks","boots":"none","back":"none","face":"none","pet":"none"}},
                  {"id":"7","name":"Chill","items":{"cape":"classic"}}],
                 "applied":{"cape":"aurora","aura":"aura_sparks"},"skipped":["Sun Halo"]}""");
        assertEquals(10, o.max());
        assertEquals(2, o.outfits().size());
        SocialJson.Outfit pvp = o.outfits().get(0);
        assertEquals(4, pvp.id());
        assertEquals("PvP", pvp.name());
        assertEquals("aurora", pvp.items().get("cape"));
        assertEquals(7, pvp.items().size());
        SocialJson.Outfit chill = o.outfits().get(1);
        assertEquals(7, chill.id());
        assertEquals("none", chill.items().get("pet"));
        assertEquals("aurora", o.applied().get("cape"));
        assertEquals(2, o.applied().size());
        assertEquals(List.of("Sun Halo"), o.skipped());
    }

    @Test
    void minimalOutfitsReply() {
        SocialJson.Outfits o = SocialJson.parseOutfits("{\"outfits\":null}");
        assertTrue(o.outfits().isEmpty());
        assertTrue(o.applied().isEmpty());
        assertTrue(o.skipped().isEmpty());
        assertEquals(10, o.max());
    }

    @Test
    void parsesGifts() {
        List<SocialJson.Gift> gifts = SocialJson.parseGifts("""
                {"gifts":[{"id":3,"from":"Steve","item":"aurora","itemName":"Aurora"},
                          {"id":0,"from":"x"},
                          {"id":5,"from":null,"item":"ember"}]}""");
        assertEquals(2, gifts.size());
        assertEquals("Steve sent you Aurora!", gifts.get(0).message());
        assertEquals("A friend sent you ember!", gifts.get(1).message());
        assertTrue(SocialJson.parseGifts("{}").isEmpty());
    }

    @Test
    void parsesGiftSent() {
        SocialJson.GiftSent g = SocialJson.parseGiftSent("{\"ok\":true,\"to\":\"Alex\",\"item\":\"Nebula\",\"coins\":120}");
        assertEquals("Alex", g.to());
        assertEquals("Nebula", g.item());
        assertEquals(120, g.coins());
    }

    @Test
    void giftWatcherSkipsGiftsAlreadyShown() {
        List<SocialJson.Gift> gifts = List.of(new SocialJson.Gift(1, "A", "x", "X"), new SocialJson.Gift(2, "B", "y", "Y"));
        List<SocialJson.Gift> fresh = GiftWatcher.fresh(gifts, Set.of(1L));
        assertEquals(1, fresh.size());
        assertEquals(2, fresh.get(0).id());
    }

    @Test
    void parsesLeaderboard() {
        SocialJson.Leaderboard b = SocialJson.parseLeaderboard("""
                {"byHours":[{"name":"Steve","hours":12.5,"invites":2},{"name":"Alex","hours":3,"invites":0}],
                 "byStreak":[{"name":"Alex","streak":9}],
                 "byInvites":[{"name":"Steve","hours":12.5,"invites":2}],
                 "me":{"name":"Alex","hours":3,"streak":9,"invites":0,"rankHours":2,"rankStreak":1,"rankInvites":5}}""");
        assertEquals(2, b.byHours().size());
        assertEquals(12.5, b.byHours().get(0).value());
        assertEquals(9, b.byStreak().get(0).value());
        assertEquals(2, b.byInvites().get(0).value());
        assertEquals("Alex", b.me().name());
        assertEquals(1, b.me().rankStreak());
        assertEquals(5, b.me().rankInvites());
    }

    @Test
    void oldServerLeaderboardHasNoStreakOrMe() {
        SocialJson.Leaderboard b = SocialJson.parseLeaderboard("{\"byHours\":[{\"name\":\"Steve\",\"hours\":1}],\"byInvites\":[]}");
        assertEquals(1, b.byHours().size());
        assertTrue(b.byStreak().isEmpty());
        assertEquals("", b.me().name());
        assertEquals(0, b.me().rankHours());
    }
}
