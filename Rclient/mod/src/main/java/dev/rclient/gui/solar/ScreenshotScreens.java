package dev.rclient.gui.solar;

import net.minecraft.client.gui.screens.Screen;

/** Factory for the screenshot gallery (for the title screen and pause menu screenshot buttons). */
public final class ScreenshotScreens {
    private ScreenshotScreens() {}

    public static Screen screenshots(Screen parent) {
        return new ScreenshotsScreen(parent);
    }
}
