package dev.rclient.solar;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class FriendsJsonTest {
    static final String FULL = """
            {"me":{"uuid":"aaaa","name":"Me","hideServer":true},
             "friends":[
               {"uuid":"f1","name":"Alex","online":true,"where":"multiplayer","server":"mc.hypixel.net","lastSeen":"2026-11-28T10:00:00Z"},
               {"uuid":"f2","name":"Bo","online":false,"where":"offline","server":null,"lastSeen":"2026-11-28T08:00:00Z"}],
             "incoming":[{"uuid":"r1","name":"Cy","at":"2026-11-28T09:00:00Z"}],
             "outgoing":[{"uuid":"r2","name":"Di","at":"2026-11-28T09:30:00Z"}],
             "party":{"id":12,"leader":"f1","server":"mc.hypixel.net","serverAt":"2026-11-28T10:00:00Z",
               "members":[{"uuid":"f1","name":"Alex","online":true},{"uuid":"aaaa","name":"Me","online":true}],
               "invited":[{"uuid":"f2","name":"Bo","at":"2026-11-28T10:01:00Z"}]},
             "invites":[{"party":7,"from":"f2","fromName":"Bo","at":"2026-11-28T10:02:00Z"}]}""";

    @Test
    void parsesFullState() {
        FriendsJson.State s = FriendsJson.parse(FULL);
        assertEquals("Me", s.me().name());
        assertTrue(s.me().hideServer());
        assertEquals(2, s.friends().size());
        assertEquals("mc.hypixel.net", s.friends().get(0).server());
        assertTrue(s.friends().get(0).online());
        assertNull(s.friends().get(1).server());
        assertEquals("Cy", s.incoming().get(0).name());
        assertEquals("Di", s.outgoing().get(0).name());
        assertEquals(12, s.party().id());
        assertEquals("f1", s.party().leader());
        assertEquals(2, s.party().members().size());
        assertEquals("Bo", s.party().invited().get(0).name());
        assertEquals(7, s.invites().get(0).party());
        assertEquals("Bo", s.invites().get(0).fromName());
    }

    @Test
    void parsesMinimalState() {
        FriendsJson.State s = FriendsJson.parse("{}");
        assertTrue(s.friends().isEmpty());
        assertTrue(s.incoming().isEmpty());
        assertTrue(s.outgoing().isEmpty());
        assertTrue(s.invites().isEmpty());
        assertNull(s.party());
        assertEquals("", s.me().uuid());
        assertFalse(s.me().hideServer());
        FriendsJson.State n = FriendsJson.parse("{\"party\":null,\"friends\":[{\"name\":\"X\"}]}");
        assertNull(n.party());
        assertEquals("X", n.friends().get(0).name());
        assertFalse(n.friends().get(0).online());
    }

    @Test
    void friendStatusText() {
        long now = Instant.parse("2026-11-28T10:00:00Z").toEpochMilli();
        assertEquals("on mc.hypixel.net", friend(true, "multiplayer", "mc.hypixel.net").status(now));
        assertEquals("in singleplayer", friend(true, "singleplayer", null).status(now));
        assertEquals("in the menus", friend(true, "menu", null).status(now));
        assertEquals("on a private server", friend(true, "private", null).status(now));
        assertEquals("on a server", friend(true, "hidden", null).status(now));
        assertEquals("on Realms", friend(true, "realms", null).status(now));
        assertEquals("offline · 2 h ago", new FriendsJson.Friend("u", "n", false, "offline", null, "2026-11-28T08:00:00Z").status(now));
        assertEquals("offline · 5 min ago", new FriendsJson.Friend("u", "n", false, "offline", null, "2026-11-28T09:55:00Z").status(now));
        assertEquals("offline · 3 d ago", new FriendsJson.Friend("u", "n", false, "offline", null, "2026-11-25T09:00:00Z").status(now));
        assertEquals("offline", new FriendsJson.Friend("u", "n", false, "offline", null, null).status(now));
    }

    @Test
    void onlyOnlinePublicServersCanBeJoined() {
        assertTrue(friend(true, "multiplayer", "mc.hypixel.net").canJoin());
        assertFalse(friend(false, "multiplayer", "mc.hypixel.net").canJoin());
        assertFalse(friend(true, "private", null).canJoin());
        assertFalse(friend(true, "singleplayer", null).canJoin());
    }

    private static FriendsJson.Friend friend(boolean online, String where, String server) {
        return new FriendsJson.Friend("u", "n", online, where, server, "2026-11-28T10:00:00Z");
    }
}
