package dev.rclient.mixin;

import dev.rclient.gui.LoadingScreenRenderer;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Paints the Solar launch animation over the vanilla Mojang splash. */
@Mixin(LoadingOverlay.class)
public abstract class SplashOverlayMixin {
    @Shadow @Final private ReloadInstance reload;
    @Shadow private long fadeOutStart;
    @Shadow private long fadeInStart;
    @Shadow @Final private boolean fadeIn;

    @Inject(method = "render", at = @At("TAIL"))
    private void rclient$render(GuiGraphics ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        long now = Util.getMillis();
        float alpha = 1f;
        // as vanilla: fully shown for a second after loading, then faded out over the next one
        if (fadeOutStart > -1L) alpha = 1f - Math.max(0f, Math.min(1f, (now - fadeOutStart) / 1000f - 1f));
        else if (fadeIn && fadeInStart > -1L) alpha = Math.min(1f, (now - fadeInStart) / 500f);
        if (alpha <= 0f) return;
        // On the very first boot the text shader is not loaded yet, so only draw shapes + logo.
        LoadingScreenRenderer.render(ctx, reload.getActualProgress(), alpha, fadeIn || rclient$firstLoadDone);
        if (fadeOutStart > -1L) rclient$firstLoadDone = true;
    }

    private static boolean rclient$firstLoadDone;

    /** Vanilla's progress bar is replaced by Solar's. */
    @Inject(method = "drawProgressBar", at = @At("HEAD"), cancellable = true, require = 0)
    private void rclient$noVanillaBar(CallbackInfo ci) {
        ci.cancel();
    }

    //? if >=1.21.6 {
    /*/^* The Mojang logo is drawn with its own blending that shows through the animation: draw it invisible. ^/
    @ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/ResourceLocation;IIFFIIIIIII)V"),
            index = 12, require = 0)
    private int rclient$hideMojangLogo(int argb) {
        return argb & 0x00FFFFFF;
    }
    *///?}
}
