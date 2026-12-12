package dev.rclient.gui.solar;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Right Shift is OneConfig's own key. When it opens OneConfig straight from the game, Solar's screen
 * ({@link SolarHomeScreen}: draggable HUD, the logo and "Solar Settings") is shown instead. The same for OneConfig's
 * sun button in the pause menu; OneConfig's menu stays
 * reachable from there ("More mods"). Hooked in {@code mixin.ScreenSwapMixin}.
 */
public final class RightShift {
    private RightShift() {}

    /** True while Solar itself opens OneConfig's menu (so it is not swapped again). */
    private static boolean allowOneConfig;

    private static final String PAUSE = "net.minecraft.client.gui.screens.PauseScreen";

    /**
     * Whether a screen of class {@code screenClass} should be replaced by the Solar screen. {@code openClass} is the
     * screen open right now (null in game): from the game (Right Shift) or the pause menu (the sun next to Options)
     * the Solar screen shows; from any other screen OneConfig opens as asked.
     */
    public static boolean replaces(String screenClass, String openClass, boolean allowed) {
        boolean fromGameOrPause = openClass == null || openClass.equals(PAUSE);
        return screenClass != null && screenClass.startsWith("org.polyfrost.") && fromGameOrPause && !allowed;
    }

    /** From the setScreen hook: the screen to show instead of {@code next}, or null to keep it. */
    public static Screen swap(Screen next) {
        Minecraft mc = Minecraft.getInstance();
        // by instanceof: in production Minecraft's class names are remapped
        String open = mc.screen == null ? null
                : mc.screen instanceof net.minecraft.client.gui.screens.PauseScreen ? PAUSE : mc.screen.getClass().getName();
        if (next == null || !replaces(next.getClass().getName(), open, allowOneConfig)) return null;
        // from the pause menu, Done goes back to it
        return new SolarHomeScreen(mc.screen, next);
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
