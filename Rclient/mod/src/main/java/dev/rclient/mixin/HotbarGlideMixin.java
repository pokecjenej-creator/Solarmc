package dev.rclient.mixin;

import dev.rclient.gui.Motion;
import dev.rclient.mods.SolarMods;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Smooth hotbar (switch "Smooth hotbar" in SolarConfig settings): the selection frame glides to the new slot instead
 * of jumping. Only the frame's x changes; the selected slot itself is vanilla. The hotbar is drawn by Gui until 26.1
 * and by Hud from 26.2; the second sprite drawn there is the selection frame.
 */
//? if >=26.2 {
/*@Mixin(net.minecraft.client.gui.Hud.class)
*///?} else {
@Mixin(net.minecraft.client.gui.Gui.class)
//?}
public abstract class HotbarGlideMixin {
    @Unique private final Motion.Glide rclient$glide = new Motion.Glide();

    //? if >=26.3 {
    /*@ModifyArg(method = "extractItemHotbar", at = @At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/ResourceLocation;IIII)V"), index = 2, require = 0)
    *///?} elif >=26.1 {
    /*@ModifyArg(method = "extractItemHotbar", at = @At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/ResourceLocation;IIII)V"), index = 2, require = 0)
    *///?} elif >=1.21.6 {
    /*@ModifyArg(method = "renderItemHotbar", at = @At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/ResourceLocation;IIII)V"), index = 2, require = 0)
    *///?} elif >=1.21.2 {
    @ModifyArg(method = "renderItemHotbar", at = @At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Ljava/util/function/Function;Lnet/minecraft/resources/ResourceLocation;IIII)V"), index = 2, require = 0)
    //?} else {
    /*@ModifyArg(method = "renderItemHotbar", at = @At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"), index = 1, require = 0)
    *///?}
    private int rclient$glideSelection(int x) {
        if (!SolarMods.GLOBAL.smoothHotbar.get()) return x;
        return rclient$glide.step(x, System.nanoTime());
    }
}
