package dev.rclient.mixin;

import dev.rclient.mods.SolarMods;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Zoom: the scroll wheel changes the zoom while the key is held (instead of the hotbar), and the mouse turns slower while zoomed. */
@Mixin(MouseHandler.class)
public abstract class ZoomMouseMixin {
    @Inject(method = "onScroll(JDD)V", at = @At("HEAD"), cancellable = true)
    private void rclient$zoomScroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
        if (SolarMods.ZOOM.onScroll(yOffset)) ci.cancel();
    }

    @ModifyArg(method = "turnPlayer(D)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"), index = 0)
    private double rclient$zoomTurnX(double dx) {
        return dx * SolarMods.ZOOM.sensitivity();
    }

    @ModifyArg(method = "turnPlayer(D)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"), index = 1)
    private double rclient$zoomTurnY(double dy) {
        return dy * SolarMods.ZOOM.sensitivity();
    }
}
