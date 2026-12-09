package dev.rclient.mixin;

import dev.rclient.mods.impl.ComboCounter;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Combo counter and reach display: note which entity you attacked and how far away (the attack itself is untouched). */
@Mixin(MultiPlayerGameMode.class)
public abstract class ComboAttackMixin {
    @Inject(method = "attack", at = @At("HEAD"))
    private void rclient$attack(Player player, Entity target, CallbackInfo ci) {
        ComboCounter.TRACKER.attacked(target.getId(), System.currentTimeMillis());
        dev.rclient.mods.impl.ReachDisplay.hit(player, target);
    }
}
