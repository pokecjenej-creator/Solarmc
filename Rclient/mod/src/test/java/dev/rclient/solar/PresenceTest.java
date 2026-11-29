package dev.rclient.solar;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PresenceTest {
    @Test
    void normalizesAddress() {
        assertEquals("mc.hypixel.net", Presence.normalize("MC.Hypixel.NET.:25565"));
        assertEquals("play.x.net:25566", Presence.normalize("play.x.net:25566"));
        assertEquals("mc.hypixel.net", Presence.normalize("  mc.hypixel.net  "));
        assertEquals("[2001:db8::1]:25570", Presence.normalize("[2001:DB8::1]:25570"));
        assertNull(Presence.normalize(""));
        assertNull(Presence.normalize(null));
    }

    @Test
    void privateRanges() {
        for (String h : new String[] {"192.168.1.4", "10.0.0.1", "172.20.1.1", "127.0.0.1", "localhost", "foo.local",
                "box.lan", "169.254.3.3", "::1", "fe80::1", "fd00::5", "myserver"}) {
            assertTrue(Presence.isPrivate(h), h);
        }
        for (String h : new String[] {"172.32.0.1", "8.8.8.8", "mc.hypixel.net", "2001:db8::1"}) {
            assertFalse(Presence.isPrivate(h), h);
        }
    }

    @Test
    void multiplayerReportsPublicAddress() {
        assertEquals(new Presence.Report("multiplayer", "mc.hypixel.net"), Presence.classify(false, false, "mc.hypixel.net:25565", false));
        assertEquals(new Presence.Report("private", null), Presence.classify(false, false, "192.168.1.4:25565", false));
        assertEquals(new Presence.Report("private", null), Presence.classify(false, false, "[::1]:25565", false));
    }

    @Test
    void hiddenSendsNoAddress() {
        assertEquals(new Presence.Report("hidden", null), Presence.classify(false, false, "mc.hypixel.net", true));
    }

    @Test
    void realmsAndSingleplayer() {
        assertEquals(new Presence.Report("singleplayer", null), Presence.classify(true, false, null, false));
        assertEquals(new Presence.Report("realms", null), Presence.classify(false, true, "realms.example", false));
        assertEquals(new Presence.Report("menu", null), Presence.classify(false, false, null, false));
    }
}
