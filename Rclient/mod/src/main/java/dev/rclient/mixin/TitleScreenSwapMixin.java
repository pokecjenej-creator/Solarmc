package dev.rclient.mixin;

import dev.rclient.gui.solar.SolarTitleScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Shows the Solar main menu wherever the game would open Minecraft's title screen. Holding Shift while it opens, or
 * a failure of the Solar menu (SolarTitleScreen.failed), keeps the vanilla title screen.
 */
//? if >=26.2 {
/*@Mixin(net.minecraft.client.gui.Gui.class)
*///?} else {
@Mixin(Minecraft.class)
//?}
public abstract class TitleScreenSwapMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void rclient$solarTitle(Screen screen, CallbackInfo ci) {
        if (screen == null || screen.getClass() != TitleScreen.class || SolarTitleScreen.failed || shiftDown()) return;
        ci.cancel();
        //? if >=26.2 {
        /*((net.minecraft.client.gui.Gui) (Object) this).setScreen(new SolarTitleScreen());
        *///?} else {
        ((Minecraft) (Object) this).setScreen(new SolarTitleScreen());
        //?}
    }

    private static boolean shiftDown() {
        //? if >=1.21.9 {
        /*return Minecraft.getInstance().hasShiftDown();
        *///?} else {
        return Screen.hasShiftDown();
        //?}
    }
}
