package dev.rclient.legacy.mixin;

import dev.rclient.legacy.CapeLookup;
import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Players wearing a Solar cape show it (1.8.9's cape layer draws whatever texture this returns). */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin {
    @Inject(method = "getCapeTextureLocation", at = @At("HEAD"), cancellable = true)
    private void rclient$solarCape(CallbackInfoReturnable<Identifier> cir) {
        String cape = CapeLookup.capeFor(((ClientPlayerEntity) (Object) this).getUuid());
        if (cape != null) cir.setReturnValue(new Identifier("rclient", CapeLookup.texturePath(cape, System.currentTimeMillis())));
    }
}
