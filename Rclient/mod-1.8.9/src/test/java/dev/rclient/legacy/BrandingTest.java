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
    void windowTitleNamesTheVersion() {
        assertEquals("Solar Client 1.8.9", Branding.WINDOW_TITLE);
    }
}
