package dev.rclient.mixin;

import dev.rclient.RClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {
    @Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
    private void rclient$title(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(RClient.NAME + " " + RClient.VERSION + " | " + cir.getReturnValue());
    }
}
