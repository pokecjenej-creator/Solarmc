package dev.rclient.mixin.oneconfig;

import dev.rclient.oneconfig.Rconfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * OneConfig's icons in its menus (the shell, the Hotwire and credits pages, theme headers) come from this reader. Its
 * own brand images, the OneConfig/OneClient logo and the Polyfrost ones, are read from Solar Client instead
 * ({@link Rconfig#brandPath}). Optional: a OneConfig that renames the class keeps its logos and nothing breaks.
 */
@Pseudo
// OneConfig 1.11 moved the reader into design-ui; 1.9 (bundled on some versions) has it in internal
@Mixin(targets = {
        "org.polyfrost.design.ui.internal.components.IconResource",
        "org.polyfrost.oneconfig.internal.ui.components.IconResource"
}, remap = false)
public abstract class BrandIconMixin {
    @ModifyVariable(method = {"bytes", "exists", "load"}, at = @At("HEAD"), argsOnly = true, require = 0)
    private String rclient$solarBrand(String path) {
        return Rconfig.brandPath(path);
    }
}
