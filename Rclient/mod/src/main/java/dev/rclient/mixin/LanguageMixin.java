package dev.rclient.mixin;

import dev.rclient.oneconfig.Rconfig;
import net.minecraft.client.resources.language.ClientLanguage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every translated text that says "OneConfig" (OneConfig's own menu texts, keybind
 * names, and Mod Menu's name override) reads "SolarConfig" instead. OneConfig reads all its texts through Minecraft's
 * language system, so this one hook covers them regardless of resource pack order.
 */
@Mixin(ClientLanguage.class)
public abstract class LanguageMixin {
    @Inject(method = "getOrDefault", at = @At("RETURN"), cancellable = true)
    private void rclient$rconfig(String key, String fallback, CallbackInfoReturnable<String> cir) {
        String v = cir.getReturnValue();
        if (v == null) return;
        if (key.equals("modmenu.nameTranslation.oneconfig")) {
            cir.setReturnValue(Rconfig.present() ? Rconfig.NAME : "OneConfig");
        } else if (Rconfig.present() && v.contains("OneConfig")) {
            cir.setReturnValue(v.replace("OneConfig", Rconfig.NAME));
        }
    }
}
