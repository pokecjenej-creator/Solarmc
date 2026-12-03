package dev.rclient.mixin;

import dev.rclient.mods.SolarMods;
import dev.rclient.mods.impl.WaypointsMod;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Zoom: divides the world's field of view (not the hand's) by the Solar zoom, and remembers the result for placing
 * waypoint markers. Before 26.1 the world FOV comes from GameRenderer.getFov(camera, partialTick, true) (a double on
 * 1.21.1); from 26.1 from Camera.calculateFov(partialTick).
 */
//? if >=26.1 {
/*@Mixin(net.minecraft.client.Camera.class)
*///?} else {
@Mixin(net.minecraft.client.renderer.GameRenderer.class)
//?}
public abstract class ZoomFovMixin {
    //? if >=26.1 {
    /*@Inject(method = "calculateFov(F)F", at = @At("RETURN"), cancellable = true)
    private void rclient$zoom(float partialTick, CallbackInfoReturnable<Float> cir) {
        float fov = SolarMods.ZOOM.apply(cir.getReturnValueF());
        WaypointsMod.lastFov = fov;
        cir.setReturnValue(fov);
    }
    *///?} elif >=1.21.2 {
    @Inject(method = "getFov(Lnet/minecraft/client/Camera;FZ)F", at = @At("RETURN"), cancellable = true)
    private void rclient$zoom(net.minecraft.client.Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Float> cir) {
        if (!useFovSetting) return; // the hand keeps its own view
        float fov = SolarMods.ZOOM.apply(cir.getReturnValueF());
        WaypointsMod.lastFov = fov;
        cir.setReturnValue(fov);
    }
    //?} else {
    /*@Inject(method = "getFov(Lnet/minecraft/client/Camera;FZ)D", at = @At("RETURN"), cancellable = true)
    private void rclient$zoom(net.minecraft.client.Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Double> cir) {
        if (!useFovSetting) return; // the hand keeps its own view
        float fov = SolarMods.ZOOM.apply((float) cir.getReturnValueD());
        WaypointsMod.lastFov = fov;
        cir.setReturnValue((double) fov);
    }
    *///?}
}
