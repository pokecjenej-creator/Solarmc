package dev.rclient.mixin;

import dev.rclient.cosmetic.SolarBadge;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tab list: Solar badge before the names of Solar Client players and their tags (from admins) after it. */
@Mixin(PlayerTabOverlay.class)
public abstract class TabListBadgeMixin {
    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void rclient$badge(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
        //? if >=1.21.9 {
        /*var uuid = info.getProfile().id();
        *///?} else {
        var uuid = info.getProfile().getId();
        //?}
        cir.setReturnValue(SolarBadge.decorateTab(uuid, cir.getReturnValue()));
    }
}
