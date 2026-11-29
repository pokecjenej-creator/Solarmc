package dev.rclient.lite.mixin;

import dev.rclient.cosmetic.CapeService;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Players wearing a Solar cape show it (the cape layer draws whatever texture this returns). */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {
    @Inject(method = "getCloakTextureLocation", at = @At("HEAD"), cancellable = true)
    private void rclient$solarCape(CallbackInfoReturnable<ResourceLocation> cir) {
        String cape = CapeService.capeFor(((AbstractClientPlayer) (Object) this).getUUID());
        if (cape != null) cir.setReturnValue(new ResourceLocation("rclient", CapeService.texturePath(cape, System.currentTimeMillis())));
    }
}
