package dev.rclient.legacy.mixin;

import dev.rclient.legacy.Branding;
import dev.rclient.oneconfig.Rconfig;
import net.minecraft.client.resource.language.Locale;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Minecraft's own translations (keybind names in Controls, mod list): "OneConfig" reads "SolarConfig". */
@Mixin(Locale.class)
public abstract class LocaleMixin {
    @Inject(method = "translate", at = @At("RETURN"), cancellable = true)
    private void rclient$solarConfig(String key, Object[] args, CallbackInfoReturnable<String> cir) {
        String v = cir.getReturnValue();
        String renamed = Branding.solarConfig(v, Rconfig.present());
        if (renamed != v) cir.setReturnValue(renamed);
    }
}
