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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Paints the Rclient yellow/black loading screen over the vanilla Mojang splash. */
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
        if (fadeOutStart > -1L) alpha = 1f - Math.min(1f, (now - fadeOutStart) / 1000f);
        else if (fadeIn && fadeInStart > -1L) alpha = Math.min(1f, (now - fadeInStart) / 500f);
        if (alpha <= 0f) return;
        // On the very first boot the text shader is not loaded yet, so only draw shapes + logo.
        LoadingScreenRenderer.render(ctx, reload.getActualProgress(), alpha, fadeIn || rclient$firstLoadDone);
        if (fadeOutStart > -1L) rclient$firstLoadDone = true;
    }

    private static boolean rclient$firstLoadDone;
}
