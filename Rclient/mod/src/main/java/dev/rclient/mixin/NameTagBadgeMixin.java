package dev.rclient.mixin;

import dev.rclient.cosmetic.SolarBadge;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Name tags: Solar badge before the name of Solar Client players and their Solar club tag after it. Only for client-side player entities, so the
 * integrated server (singleplayer/LAN host) never sees the badge in chat or death messages.
 */
@Mixin(Player.class)
public abstract class NameTagBadgeMixin {
    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
    private void rclient$badge(CallbackInfoReturnable<Component> cir) {
        if (!((Object) this instanceof AbstractClientPlayer)) return;
        cir.setReturnValue(SolarBadge.decorateNameTag(((Entity) (Object) this).getUUID(), cir.getReturnValue()));
    }
}
