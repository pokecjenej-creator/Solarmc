package dev.rclient.gui.solar;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RightShiftTest {
    private static final String ONECONFIG = "org.polyfrost.oneconfig.internal.ui.OneConfigScreen";
    private static final String PAUSE = "net.minecraft.client.gui.screens.PauseScreen";
    private static final String OPTIONS = "net.minecraft.client.gui.screens.options.OptionsScreen";

    @Test
    void oneConfigOpenedFromTheGameShowsTheSolarScreen() {
        assertTrue(RightShift.replaces(ONECONFIG, null, false));
    }

    @Test
    void oneConfigOpenedFromAnotherScreenStaysOneConfig() {
        // its own pages, the HUD editor, a mod's options: there is already a screen open
        assertFalse(RightShift.replaces(ONECONFIG, OPTIONS, false));
    }

    @Test
    void theSunInThePauseMenuShowsTheSolarScreen() {
        assertTrue(RightShift.replaces(ONECONFIG, PAUSE, false));
        assertFalse(RightShift.replaces(ONECONFIG, PAUSE, true));
    }

    @Test
    void moreModsInSolarSettingsOpensOneConfig() {
        assertFalse(RightShift.replaces(ONECONFIG, null, true));
    }

    @Test
    void otherScreensAreLeftAlone() {
        assertFalse(RightShift.replaces(PAUSE, null, false));
        assertFalse(RightShift.replaces(null, null, false));
    }
}
