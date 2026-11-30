package dev.rclient.lite;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BrandingTest {
    @Test
    void moddedTitleSaysSolarClient() {
        assertEquals("Solar Client 1.20.1", Branding.windowTitle("Minecraft* 1.20.1"));
        assertEquals("Solar Client 1.20.1 - Singleplayer", Branding.windowTitle("Minecraft* 1.20.1 - Singleplayer"));
    }

    @Test
    void plainTitleToo() {
        assertEquals("Solar Client 1.16.5 - Multiplayer (3rd-party Server)",
                Branding.windowTitle("Minecraft 1.16.5 - Multiplayer (3rd-party Server)"));
    }

    @Test
    void otherTitlesAreLeftAlone() {
        assertEquals("Something else", Branding.windowTitle("Something else"));
        assertNull(Branding.windowTitle(null));
    }
}
