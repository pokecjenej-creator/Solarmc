package dev.rclient.mixin;

import dev.rclient.cosmetic.CapeManager;
import dev.rclient.cosmetic.CapeSkins;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Rclient capes: players with an equipped Rclient cape get it as their cape/elytra texture; vanilla draws it. */
@Mixin(AbstractClientPlayer.class)
public abstract class PlayerSkinMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void rclient$cape(CallbackInfoReturnable<PlayerSkin> cir) {
        if (cir.getReturnValue() == null) return;
        String cape = CapeManager.capeFor(((Entity) (Object) this).getUUID());
        if (cape != null) cir.setReturnValue(CapeSkins.withCape(cir.getReturnValue(), cape));
    }
}
