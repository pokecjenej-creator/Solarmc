package dev.rclient.mods;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rclient.compat.Gfx;
import dev.rclient.gui.solar.SolarModsScreen;
import dev.rclient.oneconfig.Rconfig;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * The Solar menu key (Right Shift by default, changeable in Controls). OneConfig also opens its menu on Right Shift;
 * when that happens while our key is held, its screen is swapped for the Solar Mods menu. SolarConfig itself opens
 * from the menu's "More mods (SolarConfig)" button.
 */
public final class MenuKey {
    private static final String ONECONFIG_UI = "org.polyfrost.oneconfig.api.ui.v1.OneConfigUI";
    private static KeyMapping key;
    private static boolean wasDown, oneConfigShown;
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

    /** Opens the menu on the key in game; the same key closes it again (unless typing in its search box). */
    public static void tick(Minecraft mc) {
        if (key == null) return;
        boolean opened = false;
        while (key.consumeClick()) {
            if (mc.screen == null) {
                mc.setScreen(new SolarModsScreen(null));
                opened = true;
            }
        }
        int k = boundKey();
        boolean down = k > 0 && Gfx.keyDown(k);
        if (down && !wasDown && !opened && mc.screen instanceof SolarModsScreen s && !s.typing()) s.onClose();
        wasDown = down;
    }

    /**
     * Called before every setScreen: returns true to cancel it. A OneConfig screen opened by OneConfig's own Right
     * Shift handler becomes the Solar Mods menu; one opened from "More mods" goes through.
     */
    public static boolean swap(Minecraft mc, Screen next) {
        if (next == null || !Rconfig.present()) {
            if (oneConfigShown) SolarModsScreen.allowOneConfig = oneConfigShown = false;
            return false;
        }
        boolean oneConfig = isOneConfig(next);
        if (!oneConfig) {
            if (oneConfigShown) SolarModsScreen.allowOneConfig = oneConfigShown = false;
            return false;
        }
        if (SolarModsScreen.allowOneConfig) {
            oneConfigShown = true;
            return false;
        }
        int k = key == null ? 0 : boundKey();
        if (k <= 0 || !Gfx.keyDown(k)) return false; // opened some other way (mod list, command): leave it
        if (!(mc.screen instanceof SolarModsScreen)) mc.setScreen(new SolarModsScreen(mc.screen));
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
