package dev.rclient.mixin.oneconfig;

import dev.rclient.oneconfig.Rconfig;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mod Menu (the Mods button in the pause menu) showed SolarConfig with OneConfig's own icon, which looks like
 * OneClient's. It shows the Solar Client icon instead. Optional: without Mod Menu, or if Mod Menu changes, nothing
 * happens.
 */
@Pseudo
@Mixin(targets = "com.terraformersmc.modmenu.util.mod.fabric.FabricIconHandler", remap = false)
public abstract class ModMenuIconMixin {
    @Shadow(remap = false)
    public abstract DynamicTexture createIcon(ModContainer mod, String path);

    @Inject(method = "createIcon", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void rclient$solarConfigIcon(ModContainer mod, String path, CallbackInfoReturnable<DynamicTexture> cir) {
        if (!Rconfig.usesSolarIcon(mod.getMetadata().getId())) return;
        FabricLoader.getInstance().getModContainer("rclient")
                .ifPresent(solar -> cir.setReturnValue(createIcon(solar, Rconfig.MOD_ICON)));
    }
}
