package dev.rclient.mixin.oneconfig;

import dev.rclient.compat.Gfx;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The small button OneConfig puts next to Options in the pause menu showed OneConfig's logo. It shows the Solar sun
 * ({@code assets/rclient/textures/gui/sprites/pause_menu.png}). Optional, like the other OneConfig mixins.
 */
@Pseudo
@Mixin(targets = "org.polyfrost.oneconfig.internal.compat.PauseMenuButton", remap = false)
public abstract class PauseMenuButtonMixin {
    @Shadow(remap = false) @Final @Mutable private static ResourceLocation sprite;

    @Inject(method = "<clinit>", at = @At("RETURN"), require = 0)
    private static void rclient$solarSprite(CallbackInfo ci) {
        sprite = Gfx.id("rclient", "pause_menu");
    }
}
