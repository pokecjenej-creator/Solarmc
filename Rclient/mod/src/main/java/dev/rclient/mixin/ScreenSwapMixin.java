package dev.rclient.mixin;

import dev.rclient.mods.MenuKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Right Shift opens the Solar Mods menu instead of OneConfig's (see MenuKey.swap). setScreen moved to Gui in 26.2. */
//? if >=26.2 {
/*@Mixin(net.minecraft.client.gui.Gui.class)
*///?} else {
@Mixin(Minecraft.class)
//?}
public abstract class ScreenSwapMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void rclient$solarMenu(Screen next, CallbackInfo ci) {
        if (MenuKey.swap(Minecraft.getInstance(), next)) ci.cancel();
    }
}
