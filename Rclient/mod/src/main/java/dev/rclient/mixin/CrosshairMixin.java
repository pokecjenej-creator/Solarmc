package dev.rclient.mixin;

import dev.rclient.mods.SolarMods;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Before 1.21.6 (no Fabric HUD element registry): draws the Solar crosshair instead of the vanilla one. From 1.21.6
 * the swap is done with HudElementRegistry.replaceElement in SolarMods, and this injection is optional (26.x renamed
 * the method, so it finds nothing there).
 */
@Mixin(Gui.class)
public abstract class CrosshairMixin {
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true, require = 0)
    private void rclient$solarCrosshair(GuiGraphics ctx, DeltaTracker tick, CallbackInfo ci) {
        //? if <1.21.6 {
        if (!SolarMods.CROSSHAIR.replacesVanilla()) return;
        SolarMods.CROSSHAIR.drawAtCentre(ctx);
        ci.cancel();
        //?}
    }
}
