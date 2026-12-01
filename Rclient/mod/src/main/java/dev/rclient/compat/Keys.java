package dev.rclient.compat;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** Key bindings in the "Solar Client" category of Controls, and reading whether a binding's key is held, on every version. */
public final class Keys {
    private Keys() {}

    /** Default key for "no key" (unbound). */
    public static final int UNBOUND = -1;

    //? if >=1.21.9 {
    /*private static KeyMapping.Category category;

    private static KeyMapping.Category category() {
        if (category == null) category = KeyMapping.Category.register(Gfx.id("rclient", "solar"));
        return category;
    }
    *///?}

    /** Registers a key binding (translation key {@code name}) under "Solar Client"; {@code key} is a GLFW key code or {@link #UNBOUND}. */
    public static KeyMapping register(String name, int key) {
        //? if >=26.1 {
        /*return net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(
                new KeyMapping(name, InputConstants.Type.KEYSYM, key, category()));
        *///?} elif >=1.21.9 {
        /*return net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
                new KeyMapping(name, InputConstants.Type.KEYSYM, key, category()));
        *///?} else {
        return net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
                new KeyMapping(name, InputConstants.Type.KEYSYM, key, "key.categories.rclient"));
        //?}
    }

    public static InputConstants.Key bound(KeyMapping k) {
        //? if >=26.1 {
        /*return net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.getBoundKeyOf(k);
        *///?} else {
        return net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(k);
        //?}
    }

    /** "C", "Right Shift", "Not bound"... */
    public static String name(KeyMapping k) {
        if (k == null) return "?";
        return bound(k).getValue() == UNBOUND ? "Not bound" : k.getTranslatedKeyMessage().getString();
    }

    /**
     * True if the binding's keyboard key is held right now (read from the keyboard, so it also works when another
     * binding shares the key). Mouse buttons are read from the binding itself.
     */
    public static boolean held(KeyMapping k) {
        if (k == null) return false;
        if (k.isDown()) return true;
        return physicallyDown(k);
    }

    /** The keyboard key of the binding is held (false for mouse buttons and unbound keys). */
    public static boolean physicallyDown(KeyMapping k) {
        if (k == null) return false;
        InputConstants.Key key = bound(k);
        if (key.getType() != InputConstants.Type.KEYSYM || key.getValue() == UNBOUND) return false;
        Minecraft mc = Minecraft.getInstance();
        //? if >=26.3 {
        /*return InputConstants.isKeyDown(key.getValue());
        *///?} elif >=1.21.9 {
        /*return InputConstants.isKeyDown(mc.getWindow(), key.getValue());
        *///?} else {
        return InputConstants.isKeyDown(mc.getWindow().getWindow(), key.getValue());
        //?}
    }

    /** Short message above the hotbar. */
    public static void actionBar(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        //? if >=26.1 {
        /*mc.player.sendOverlayMessage(net.minecraft.network.chat.Component.literal(text));
        *///?} else {
        mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(text), true);
        //?}
    }
}
