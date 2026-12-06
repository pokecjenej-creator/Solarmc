package dev.rclient.mixin;

import dev.rclient.gui.solar.RightShift;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Right Shift (OneConfig's key) from the game opens Solar's screen instead of OneConfig's menu, see {@link RightShift}.
 * setScreen is on Minecraft until 26.1 and on Minecraft.gui (net.minecraft.client.gui.Gui) from 26.2.
 */
//? if >=26.2 {
/*@Mixin(net.minecraft.client.gui.Gui.class)
*///?} else {
@Mixin(Minecraft.class)
//?}
public abstract class ScreenSwapMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void rclient$solarRightShift(Screen next, CallbackInfo ci) {
        Screen solar = RightShift.swap(next);
        if (solar == null) return;
        ci.cancel();
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(solar);
    }
}
