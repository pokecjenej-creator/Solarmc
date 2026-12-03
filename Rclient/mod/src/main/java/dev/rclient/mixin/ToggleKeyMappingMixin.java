package dev.rclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.rclient.mods.SolarMods;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.ToggleKeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Toggle Sprint / Toggle Sneak: the vanilla sprint and sneak keys are ToggleKeyMappings that toggle when the vanilla
 * "Sprint: Toggle" / "Sneak: Toggle" option is on. This makes them toggle when the Solar option is on too, so the
 * game's own toggle logic does the rest.
 */
@Mixin(ToggleKeyMapping.class)
public abstract class ToggleKeyMappingMixin {
    @ModifyExpressionValue(method = "*", at = @At(value = "INVOKE", target = "Ljava/util/function/BooleanSupplier;getAsBoolean()Z"))
    private boolean rclient$solarToggle(boolean vanilla) {
        return vanilla || SolarMods.TOGGLE_SPRINT.wantsToggle((KeyMapping) (Object) this);
    }
}
