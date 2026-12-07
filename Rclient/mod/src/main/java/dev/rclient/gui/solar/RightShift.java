package dev.rclient.gui.solar;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Right Shift is OneConfig's own key. When it opens OneConfig straight from the game, Solar's screen
 * ({@link SolarHomeScreen}: draggable HUD, the logo and "Solar Settings") is shown instead; OneConfig's menu stays
 * reachable from there ("More mods"). Hooked in {@code mixin.ScreenSwapMixin}.
 */
public final class RightShift {
    private RightShift() {}

    /** True while Solar itself opens OneConfig's menu (so it is not swapped again). */
    private static boolean allowOneConfig;

    /** Whether a screen of class {@code screenClass} should be replaced by the Solar screen. */
    public static boolean replaces(String screenClass, boolean screenOpen, boolean allowed) {
        return screenClass != null && screenClass.startsWith("org.polyfrost.") && !screenOpen && !allowed;
    }

    /** From the setScreen hook: the screen to show instead of {@code next}, or null to keep it. */
    public static Screen swap(Screen next) {
        Minecraft mc = Minecraft.getInstance();
        if (next == null || !replaces(next.getClass().getName(), mc.screen != null, allowOneConfig)) return null;
        return new SolarHomeScreen(next);
    }

    /** Opens OneConfig's menu (the screen Right Shift had asked for) on top of a Solar screen. */
    public static void openOneConfig(Screen oneConfig) {
        if (oneConfig == null) return;
        allowOneConfig = true;
        try {
            show(oneConfig);
        } finally {
            allowOneConfig = false;
        }
    }

    /** Through a local named mc so the 26.2+ rewrite (mc.setScreen -> mc.gui.setScreen) applies. */
    private static void show(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(screen);
    }
}
