package dev.rclient.mixin;

import dev.rclient.mods.ClickCounter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts mouse presses in game (no screen open) for the CPS and Keystrokes widgets. Never changes input. */
@Mixin(MouseHandler.class)
public abstract class MouseClickMixin {
    //? if >=1.21.9 {
    /*@Inject(method = "onButton", at = @At("HEAD"))
    private void rclient$countClick(long window, net.minecraft.client.input.MouseButtonInfo info, int action, CallbackInfo ci) {
        count(info.button(), action);
    }
    *///?} else {
    @Inject(method = "onPress", at = @At("HEAD"))
    private void rclient$countClick(long window, int button, int action, int mods, CallbackInfo ci) {
        count(button, action);
    }
    //?}

    private static void count(int button, int action) {
        Minecraft mc = Minecraft.getInstance();
        if (action != 1 || mc.screen != null) return; // GLFW_PRESS, in game only
        if (button == 0) ClickCounter.LEFT.click(System.currentTimeMillis());
        else if (button == 1) ClickCounter.RIGHT.click(System.currentTimeMillis());
    }
}
