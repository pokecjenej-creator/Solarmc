package dev.rclient.legacy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BrandingTest {
    @Test
    void oneConfigReadsSolarConfig() {
        assertEquals("Welcome to SolarConfig!", Branding.solarConfig("Welcome to OneConfig!", true));
        assertEquals("SolarConfig", Branding.solarConfig("OneConfig", true));
    }

    @Test
    void textsWithoutOneConfigAreUntouched() {
        String text = "Open the menu";
        assertSame(text, Branding.solarConfig(text, true));
        assertNull(Branding.solarConfig(null, true));
    }

    @Test
    void withoutOneConfigNothingIsRenamed() {
        assertEquals("OneConfig", Branding.solarConfig("OneConfig", false));
    }

    @Test
    void windowTitleNamesTheRunningVersion() {
        assertEquals("Solar Client 1.8.9", Branding.title("1.8.9"));
        assertEquals("Solar Client 1.12.2", Branding.title("1.12.2"));
    }

    @Test
    void unknownVersionStillSaysSolarClient() {
        assertEquals("Solar Client", Branding.title(null));
        assertEquals("Solar Client", Branding.title(""));
    }
}
