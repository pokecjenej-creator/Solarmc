package dev.rclient.legacy.mixin;

import dev.rclient.legacy.Branding;
import dev.rclient.oneconfig.Rconfig;
import net.ornithemc.osl.localization.api.L10n;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * OneConfig on 1.8.9 reads all its texts through Ornithe's L10n (OSL localization), not Minecraft's I18n, so every text
 * that says "OneConfig" (menu, keybinds, notifications) reads "SolarConfig" through this hook.
 */
@Mixin(value = L10n.class, remap = false)
public abstract class L10nMixin {
    @Inject(method = {"get(Ljava/lang/String;)Ljava/lang/String;",
            "get(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;",
            "getOrDefault"}, at = @At("RETURN"), cancellable = true)
    private static void rclient$solarConfig(CallbackInfoReturnable<String> cir) {
        String v = cir.getReturnValue();
        String renamed = Branding.solarConfig(v, Rconfig.present());
        if (renamed != v) cir.setReturnValue(renamed);
    }
}
