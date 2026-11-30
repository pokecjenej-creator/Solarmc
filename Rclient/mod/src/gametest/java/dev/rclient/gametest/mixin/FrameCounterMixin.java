package dev.rclient.gametest.mixin;

import dev.rclient.gametest.FrameCounter;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts client frames (dev game test only). */
@Mixin(Minecraft.class)
public abstract class FrameCounterMixin {
    @Inject(method = "runTick", at = @At("HEAD"))
    private void rclientTest$countFrame(boolean renderLevel, CallbackInfo ci) {
        FrameCounter.frames++;
    }
}
