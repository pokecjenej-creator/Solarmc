package dev.rclient.mixin.oneconfig;

import dev.rclient.oneconfig.Rconfig;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * OneConfig's Keybinds page groups keybinds by mod, titled with the mod's name from its metadata (not a translation), so
 * OneConfig's own group said "OneConfig". It reads "SolarConfig" with the SolarConfig logo. Shared by every Solar
 * version (1.8.9 too); optional, so a OneConfig update that renames this class only loses the rename.
 */
@Pseudo
@Mixin(targets = "org.polyfrost.oneconfig.internal.ui.keybind.KeybindGroup", remap = false)
public abstract class KeybindGroupMixin {
    @Shadow @Final @Mutable private String modId;
    @Shadow @Final @Mutable private Object modTitle;
    @Shadow @Final @Mutable private String modIcon;

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void rclient$solarConfig(CallbackInfo ci) {
        modTitle = Rconfig.groupTitle(modId, modTitle);
        if ("oneconfig".equals(modId)) modIcon = Rconfig.LOGO;
    }
}
