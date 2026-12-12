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
    void oneConfigsIconBecomesTheSolarSun() {
        assertEquals("/assets/rclient/brand/solar-icon.svg",
                Rconfig.brandPath("/assets/oneconfig/brand/oneconfig-icon.svg"));
        assertEquals("assets/rclient/brand/solar-icon.svg",
                Rconfig.brandPath("assets/oneconfig/brand/oneconfig-icon.svg"));
    }

    @Test
    void oneConfigAndPolyfrostWordmarksBecomeSolarSettings() {
        for (String mark : new String[] {"oneconfig.svg", "oneconfig-light.svg", "oneconfig-mc.svg",
                "oneconfig-mc-light.svg", "oneconfig-white.svg", "by-polyfrost.svg", "atmofrost.svg"}) {
            assertEquals("assets/rclient/brand/rconfig.svg", Rconfig.brandPath("assets/oneconfig/brand/" + mark), mark);
        }
        assertEquals("/assets/rclient/icon.png", Rconfig.brandPath("/assets/oneconfig/brand/polyfrost.png"));
    }

    @Test
    void ordinaryIconsAreLeftAlone() {
        assertEquals("assets/oneconfig/ico/cog.svg", Rconfig.brandPath("assets/oneconfig/ico/cog.svg"));
        assertNull(Rconfig.brandPath(null));
    }

    @Test
    void oneConfigShowsTheSolarIconInModMenu() {
        assertTrue(Rconfig.usesSolarIcon("oneconfig"));
        assertFalse(Rconfig.usesSolarIcon("evergreenhud"));
        assertFalse(Rconfig.usesSolarIcon("rclient")); // Solar's own icon already
        assertEquals("assets/rclient/icon.png", Rconfig.MOD_ICON);
    }
}
