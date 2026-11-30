package dev.rclient.mods;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rclient.gui.solar.SolarModsScreen;
import dev.rclient.oneconfig.Rconfig;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * The Solar menu key (Right Shift by default, changeable in Controls). OneConfig also opens its menu on Right Shift;
 * when that happens right after our key was pressed, its screen is swapped for the Solar Mods menu. SolarConfig itself opens
 * from the menu's "More mods (SolarConfig)" button.
 */
public final class MenuKey {
    private static final String ONECONFIG_UI = "org.polyfrost.oneconfig.api.ui.v1.OneConfigUI";
    private static KeyMapping key;
    private static boolean oneConfigShown;
    /** When the menu key was last pressed (raw key event, also seen while a screen is open). */
    private static long lastPress;
    private static boolean openRequested, closeRequested;
    /** The last press closed the menu: a OneConfig screen from that same press is dropped, not swapped. */
    private static boolean pressClosed;
    private static java.lang.reflect.Method isOneConfigScreen;
    private static boolean lookedUp;

    private MenuKey() {}

    public static void register() {
        //? if >=26.1 {
        /*key = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.rclient.menu", InputConstants.Type.KEYSYM, InputConstants.KEY_RSHIFT, KeyMapping.Category.MISC));
        *///?} elif >=1.21.9 {
        /*key = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.rclient.menu", InputConstants.Type.KEYSYM, InputConstants.KEY_RSHIFT, KeyMapping.Category.MISC));
        *///?} else {
        key = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.rclient.menu", InputConstants.Type.KEYSYM, InputConstants.KEY_RSHIFT, "key.categories.misc"));
        //?}
    }

    private static int boundKey() {
        //? if >=26.1 {
        /*return net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.getBoundKeyOf(key).getValue();
        *///?} else {
        return net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(key).getValue();
        //?}
    }

    public static String boundName() {
        return key == null ? "Right Shift" : key.getTranslatedKeyMessage().getString();
    }

    /** Opens the menu on the key in game; also catches a OneConfig screen that slipped past {@link #swap}. */
    public static void tick(Minecraft mc) {
        if (key == null) return;
        // Opened from the raw press: other mods may also bind this key, and before 1.21.9 a key clicks only one binding.
        while (key.consumeClick()) { } // the raw press (onKeyPressed) decides
        boolean open = openRequested, close = closeRequested;
        openRequested = closeRequested = false;
        if (open && mc.screen == null) mc.setScreen(new SolarModsScreen(null));
        else if (close && mc.screen instanceof SolarModsScreen s && !s.typing()) s.onClose();
        if (mc.screen != null && !SolarModsScreen.allowOneConfig && recentPress(1000) && Rconfig.present() && isOneConfig(mc.screen)) {
            mc.setScreen(pressClosed ? null : new SolarModsScreen(null));
        }
    }

    private static boolean recentPress(long ms) {
        return System.currentTimeMillis() - lastPress < ms;
    }

    /** Raw key press (KeyPressMixin): the menu key closes the Solar Mods menu unless its search box has focus. */
    public static void onKeyPressed(int k) {
        if (key == null || k != boundKey()) return;
        lastPress = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        pressClosed = false;
        if (mc.screen == null) openRequested = true;
        else if (mc.screen instanceof SolarModsScreen s && !s.typing()) closeRequested = pressClosed = true;
    }

    /**
     * Called before every setScreen: returns true to cancel it. A OneConfig screen opened by OneConfig's own Right
     * Shift handler becomes the Solar Mods menu; one opened from "More mods" or any other way goes through.
     */
    public static boolean swap(Minecraft mc, Screen next) {
        if (next == null || !Rconfig.present() || !isOneConfig(next)) {
            if (oneConfigShown) SolarModsScreen.allowOneConfig = oneConfigShown = false;
            return false;
        }
        if (SolarModsScreen.allowOneConfig) {
            oneConfigShown = true;
            return false;
        }
        if (!recentPress(300)) return false; // opened some other way (mod list, command): leave it
        if (!pressClosed && !(mc.screen instanceof SolarModsScreen)) mc.setScreen(new SolarModsScreen(mc.screen));
        return true;
    }

    private static boolean isOneConfig(Screen s) {
        if (!lookedUp) {
            lookedUp = true;
            try {
                isOneConfigScreen = Class.forName(ONECONFIG_UI, true, MenuKey.class.getClassLoader())
                        .getMethod("isOneConfigScreen", Object.class);
            } catch (Throwable t) {
                isOneConfigScreen = null;
            }
        }
        if (isOneConfigScreen != null) {
            try {
                return (boolean) isOneConfigScreen.invoke(null, s);
            } catch (Throwable ignored) {
                // fall through to the package check
            }
        }
        return s.getClass().getName().startsWith("org.polyfrost.oneconfig");
    }
}
