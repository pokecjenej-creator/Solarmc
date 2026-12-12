package dev.rclient.mixin.oneconfig;

import dev.rclient.oneconfig.Rconfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Notification icons (the "Welcome to Solar Settings!" toast) and HUD editor icons are read by these two classes.
 * OneConfig's own logo becomes the Solar sun ({@link Rconfig#brandPath}). Optional, like {@link BrandIconMixin}.
 */
@Pseudo
@Mixin(targets = {
        "org.polyfrost.oneconfig.api.notifications.v1.SvgMask",
        "org.polyfrost.oneconfig.api.hud.v1.HudIcons"
}, remap = false)
public abstract class BrandResourceMixin {
    @ModifyVariable(method = "readResource", at = @At("HEAD"), argsOnly = true, require = 0)
    private String rclient$solarBrand(String path) {
        return Rconfig.brandPath(path);
    }
}
