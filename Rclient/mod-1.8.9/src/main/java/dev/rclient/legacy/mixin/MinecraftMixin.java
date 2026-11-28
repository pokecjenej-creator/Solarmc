package dev.rclient.legacy.mixin;

import dev.rclient.legacy.Branding;
import dev.rclient.legacy.CapeLookup;
import dev.rclient.legacy.SelfTest;
import dev.rclient.oneconfig.Rconfig;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    /** The game window says "Solar Client 1.8.9" instead of "Minecraft 1.8.9". */
    @ModifyArg(method = "initDisplay", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;setTitle(Ljava/lang/String;)V", remap = false))
    private String rclient$title(String title) {
        return Branding.WINDOW_TITLE;
    }

    /** Applies the SolarConfig skin once OneConfig's themes are loaded (it retries about once a second). */
    @Inject(method = "tick", at = @At("TAIL"))
    private void rclient$tick(CallbackInfo ci) {
        Rconfig.tick();
        CapeLookup.tick((Minecraft) (Object) this);
        SelfTest.tick((Minecraft) (Object) this);
    }
}
