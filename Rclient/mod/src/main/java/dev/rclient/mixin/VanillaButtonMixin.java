package dev.rclient.mixin;

import dev.rclient.gui.VanillaButtons;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Plain vanilla buttons in Solar style (see VanillaButtons). */
@Mixin(AbstractButton.class)
public abstract class VanillaButtonMixin {
    //? if >=26.1 {
    /*@Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    *///?} else {
    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    //?}
    private void rclient$solarStyle(GuiGraphics ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (VanillaButtons.paint((AbstractButton) (Object) this, ctx)) ci.cancel();
    }
}
