package dev.rclient.mixin;

import dev.rclient.mods.impl.ComboCounter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Combo counter: the server's damage events (who got hurt, by whom). Only read; nothing is changed or sent. */
@Mixin(ClientPacketListener.class)
public abstract class ComboMixin {
    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void rclient$damage(ClientboundDamageEventPacket p, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        ComboCounter.TRACKER.damaged(p.entityId(), p.sourceCauseId(), p.sourceDirectId(), mc.player.getId(), System.currentTimeMillis());
    }
}
