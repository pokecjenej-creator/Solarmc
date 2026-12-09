package dev.rclient.mixin.oneconfig;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * EvergreenHUD (bundled Polyfrost mod) has its own now-playing card in OneConfig's look, which showed next to Solar's
 * Music Player: the same song twice, one of them not Solar. Solar's Music Player is the one; EvergreenHUD's card never
 * shows. Optional: without EvergreenHUD, or an EvergreenHUD without the card, nothing happens.
 */
@Pseudo
@Mixin(targets = "org.polyfrost.evergreenhud.client.hud.media.MediaHud", remap = false)
public abstract class EvergreenMediaHudMixin {
    @Inject(method = "shouldShow", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void rclient$solarMusicInstead(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }

    @Inject(method = "showByDefault", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void rclient$offByDefault(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}
