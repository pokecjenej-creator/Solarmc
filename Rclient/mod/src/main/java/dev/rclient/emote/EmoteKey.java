package dev.rclient.emote;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** The emote wheel key (B by default, change it in Controls). */
public final class EmoteKey {
    private EmoteKey() {}

    /** GLFW key code of B (not imported: newer versions moved GLFW out of reach). */
    private static final int KEY_B = 66;
    private static KeyMapping key;

    public static void register() {
        //? if >=26.1 {
        /*key = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.rclient.emote", InputConstants.Type.KEYSYM, KEY_B, KeyMapping.Category.MISC));
        *///?} elif >=1.21.9 {
        /*key = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.rclient.emote", InputConstants.Type.KEYSYM, KEY_B, KeyMapping.Category.MISC));
        *///?} else {
        key = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.rclient.emote", InputConstants.Type.KEYSYM, KEY_B, "key.categories.misc"));
        //?}
    }

    /** Opens the wheel when the key was pressed in game. */
    public static void tick(Minecraft mc) {
        if (key == null) return;
        while (key.consumeClick()) {
            if (mc.player != null && mc.screen == null) mc.setScreen(new EmoteWheelScreen());
        }
    }
}
