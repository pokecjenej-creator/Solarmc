package dev.rclient.solar;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ClubsJsonTest {
    static final String FULL = """
            {"me":{"uuid":"aaaa","name":"Me"},
             "club":{"id":5,"name":"Sun Riders","tag":"SUN","color":"#FF9A3A","owner":"aaaa","description":"We ride",
               "open":true,"createdAt":"2026-11-30T10:00:00Z","role":"owner",
               "members":[{"uuid":"aaaa","name":"Me","role":"owner","online":true,"joinedAt":"2026-11-30T10:00:00Z","hours":12.5},
                          {"uuid":"bbbb","name":"Alex","role":"officer","online":false,"joinedAt":"2026-11-30T11:00:00Z","hours":3},
                          {"uuid":"cccc","name":"Bo","role":"member","online":null,"joinedAt":null,"hours":null}],
               "invited":[{"uuid":"dddd","name":"Cy","at":"2026-11-30T12:00:00Z"}]},
             "invites":[{"club":9,"name":"Moon","tag":"MOON","color":"bad","from":"eeee","fromName":"Di","at":"2026-11-30T12:00:00Z"}],
             "top":[{"id":5,"name":"Sun Riders","tag":"SUN","color":"#FF9A3A","open":true,"description":"We ride","members":3,"hours":15.5}],
             "openClubs":[{"id":5,"name":"Sun Riders","tag":"SUN","color":"#FF9A3A","open":true,"members":3,"hours":15.5}]}""";

    @Test
    void parsesFullState() {
        ClubsJson.State s = ClubsJson.parse(FULL);
        assertEquals("Me", s.me().name());
        ClubsJson.Club c = s.club();
        assertNotNull(c);
        assertEquals(5, c.id());
        assertEquals("SUN", c.tag());
        assertEquals(0xFF9A3A, c.rgb());
        assertTrue(c.open());
        assertTrue(c.isOwner());
        assertTrue(c.canManage());
        assertEquals(3, c.members().size());
        assertTrue(c.members().get(0).isOwner());
        assertTrue(c.members().get(1).isOfficer());
        assertEquals(12.5, c.members().get(0).hours());
        assertFalse(c.members().get(2).online());
        assertEquals(0, c.members().get(2).hours());
        assertEquals("Cy", c.invited().get(0).name());
        assertEquals(9, s.invites().get(0).club());
        assertEquals(ClubsJson.DEFAULT_RGB, s.invites().get(0).rgb());
        assertEquals("Di", s.invites().get(0).fromName());
        assertEquals(1, s.top().size());
        assertEquals(3, s.top().get(0).members());
        assertEquals(15.5, s.top().get(0).hours());
        assertEquals("", s.openClubs().get(0).description());
    }

    @Test
    void parsesMinimalState() {
        ClubsJson.State s = ClubsJson.parse("{\"club\":null}");
        assertNull(s.club());
        assertTrue(s.invites().isEmpty());
        assertTrue(s.top().isEmpty());
        assertTrue(s.openClubs().isEmpty());
        assertEquals("", s.me().uuid());
    }

    @Test
    void memberRoleDefaults() {
        ClubsJson.State s = ClubsJson.parse("{\"club\":{\"id\":1,\"members\":[{\"uuid\":\"x\"}]}}");
        assertEquals("member", s.club().role());
        assertFalse(s.club().canManage());
        assertEquals("member", s.club().members().get(0).role());
    }

    @Test
    void lookupTags() {
        var root = JsonParser.parseString("""
                {"capes":{},"clubs":{"0123456789abcdef0123456789abcdef":{"tag":"sun","color":"#00FF00"},
                  "ffffffffffffffffffffffffffffffff":{"tag":"TOOLONG","color":"#00FF00"},
                  "eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee":{"tag":"AB"},
                  "dddddddddddddddddddddddddddddddd":null}}""").getAsJsonObject();
        Map<String, ClubsJson.Tag> tags = ClubsJson.lookupTags(root);
        assertEquals(2, tags.size());
        assertEquals(new ClubsJson.Tag("SUN", 0x00FF00), tags.get("0123456789abcdef0123456789abcdef"));
        assertEquals(ClubsJson.DEFAULT_RGB, tags.get("eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee").rgb());
        assertTrue(ClubsJson.lookupTags(JsonParser.parseString("{}").getAsJsonObject()).isEmpty());
        assertTrue(ClubsJson.lookupTags(null).isEmpty());
    }

    @Test
    void colourAndInputHelpers() {
        assertEquals(0xABCDEF, ClubsJson.rgb("#abcdef"));
        assertEquals(ClubsJson.DEFAULT_RGB, ClubsJson.rgb("#abc"));
        assertEquals(ClubsJson.DEFAULT_RGB, ClubsJson.rgb(null));
        assertEquals("#00FF00", ClubsJson.hex(0x00FF00));
        assertEquals("SUN", ClubsJson.cleanTag(" sun "));
        assertNull(ClubsJson.cleanTag("s"));
        assertNull(ClubsJson.cleanTag("a-b"));
        assertEquals("Sun Riders", ClubsJson.cleanName("  Sun   Riders "));
        assertNull(ClubsJson.cleanName("ab"));
        assertNull(ClubsJson.cleanName("bad§"));
    }
}
