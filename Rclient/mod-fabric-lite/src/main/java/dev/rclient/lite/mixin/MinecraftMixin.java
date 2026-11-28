package dev.rclient.lite.mixin;

import dev.rclient.cosmetic.CapeService;
import dev.rclient.lite.Branding;
import dev.rclient.lite.SelfTest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    /** The game window says "Solar Client 1.20.1" instead of "Minecraft* 1.20.1". */
    @Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
    private void rclient$title(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Branding.windowTitle(cir.getReturnValue()));
    }

    /** Reports the players around you to the shared cape lookup. */
    @Inject(method = "tick", at = @At("TAIL"))
    private void rclient$tick(CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.level == null || mc.player == null) {
            CapeService.tick(null, List.of());
        } else {
            List<UUID> around = new ArrayList<>();
            for (AbstractClientPlayer p : mc.level.players()) around.add(p.getUUID());
            CapeService.tick(mc.player.getUUID(), around);
        }
        SelfTest.tick(mc);
    }
}
