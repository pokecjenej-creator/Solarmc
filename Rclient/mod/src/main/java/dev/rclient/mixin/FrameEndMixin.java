package dev.rclient.mixin;

import dev.rclient.clips.Clips;
import dev.rclient.clips.ClipsHook;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Solar Clips: hands the finished frame (world + GUI, just before it is shown) to the clip recorder. Does nothing
 * while recording is off. 1.21.x hooks updateDisplay (blitToScreen is skipped while the window is minimized).
 */
@Mixin(Minecraft.class)
public abstract class FrameEndMixin {
    //? if >=26.3 {
    /*@Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuSurface;blitFromTexture(Lcom/mojang/renderpearl/api/commands/CommandEncoder;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V"))
    *///?} elif >=26.2 {
    /*@Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/GpuSurface;blitFromTexture(Lcom/mojang/blaze3d/systems/CommandEncoder;Lcom/mojang/blaze3d/textures/GpuTextureView;)V"))
    *///?} elif >=26.1 {
    /*@Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitToScreen()V"))
    *///?} elif >=1.21.3 {
    // full descriptor: Loom only remaps INVOKE targets that have one (without it the obfuscated game can't find it)
    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;updateDisplay(Lcom/mojang/blaze3d/TracyFrameCapture;)V"))
    //?} else {
    /*@Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;updateDisplay()V"))
    *///?}
    private void rclient$clipFrame(boolean renderLevel, CallbackInfo ci) {
        if (Clips.active()) ClipsHook.frameEnd((Minecraft) (Object) this);
    }
}
