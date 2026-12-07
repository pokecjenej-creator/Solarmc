package dev.rclient.gui.solar;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RightShiftTest {
    private static final String ONECONFIG = "org.polyfrost.oneconfig.internal.ui.OneConfigScreen";

    @Test
    void oneConfigOpenedFromTheGameShowsTheSolarScreen() {
        assertTrue(RightShift.replaces(ONECONFIG, false, false));
    }

    @Test
    void oneConfigOpenedFromAnotherScreenStaysOneConfig() {
        // its own pages, the HUD editor, a mod's options: there is already a screen open
        assertFalse(RightShift.replaces(ONECONFIG, true, false));
    }

    @Test
    void moreModsInSolarSettingsOpensOneConfig() {
        assertFalse(RightShift.replaces(ONECONFIG, false, true));
    }

    @Test
    void otherScreensAreLeftAlone() {
        assertFalse(RightShift.replaces("net.minecraft.client.gui.screens.PauseScreen", false, false));
        assertFalse(RightShift.replaces(null, false, false));
    }
}
