package dev.rclient.oneconfig;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RconfigTest {
    @Test
    void oneConfigsOwnGroupIsSolarConfig() {
        assertEquals("Solar Settings", Rconfig.groupTitle("oneconfig", "OneConfig"));
    }

    @Test
    void otherModsKeepTheirTitle() {
        assertEquals("EvergreenHUD", Rconfig.groupTitle("evergreenhud", "EvergreenHUD"));
    }

    @Test
    void anyTextThatSaysOneConfigIsRenamed() {
        // titles can come from another mod that names OneConfig, e.g. "Keybinds (OneConfig)"
        assertEquals("Keybinds (Solar Settings)", Rconfig.groupTitle("x", "Keybinds (OneConfig)"));
    }

    @Test
    void nonTextTitlesAreLeftAlone() {
        Object component = new Object();
        assertSame(component, Rconfig.groupTitle("oneconfig", component));
    }

    @Test
    void oneConfigShowsTheSolarIconInModMenu() {
        assertTrue(Rconfig.usesSolarIcon("oneconfig"));
        assertFalse(Rconfig.usesSolarIcon("evergreenhud"));
        assertFalse(Rconfig.usesSolarIcon("rclient")); // Solar's own icon already
        assertEquals("assets/rclient/icon.png", Rconfig.MOD_ICON);
    }
}
