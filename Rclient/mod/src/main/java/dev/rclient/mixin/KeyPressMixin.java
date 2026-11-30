package dev.rclient.mixin;

import dev.rclient.mods.MenuKey;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells MenuKey about raw key presses (also while a screen is open), so the Solar menu key can close the menu. */
@Mixin(KeyboardHandler.class)
public abstract class KeyPressMixin {
    //? if >=1.21.9 {
    /*@Inject(method = "keyPress", at = @At("HEAD"))
    private void rclient$menuKey(long window, int action, net.minecraft.client.input.KeyEvent event, CallbackInfo ci) {
        if (action == 1) MenuKey.onKeyPressed(event.key());
    }
    *///?} else {
    @Inject(method = "keyPress", at = @At("HEAD"))
    private void rclient$menuKey(long window, int key, int scancode, int action, int mods, CallbackInfo ci) {
        if (action == 1) MenuKey.onKeyPressed(key);
    }
    //?}
}
