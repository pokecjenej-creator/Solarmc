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

/**
 * Rclient capes: players with an equipped Rclient cape get it as their cape/elytra texture; vanilla draws it.
 * Players wearing wings or a backpack (back slot) show no cape at all.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class PlayerSkinMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void rclient$cape(CallbackInfoReturnable<PlayerSkin> cir) {
        if (cir.getReturnValue() == null) return;
        java.util.UUID uuid = ((Entity) (Object) this).getUUID();
        String back = CapeManager.backFor(uuid);
        // only when this mod can draw the back item (a newer one from the server would leave the back empty)
        if (back != null && dev.rclient.cosmetic.data.DataModels.has(back)) {
            cir.setReturnValue(CapeSkins.withoutCape(cir.getReturnValue()));
            return;
        }
        String cape = CapeManager.capeFor(uuid);
        if (cape != null) cir.setReturnValue(CapeSkins.withCape(cir.getReturnValue(), cape));
    }
}
