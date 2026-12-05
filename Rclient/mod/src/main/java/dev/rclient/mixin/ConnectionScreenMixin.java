package dev.rclient.mixin;

import dev.rclient.gui.ConnectionScreens;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Solar look for the connecting and world loading screens (they keep working as before; see ConnectionScreens). */
//? if <1.21.9 {
@Mixin({ConnectScreen.class, LevelLoadingScreen.class, ProgressScreen.class, net.minecraft.client.gui.screens.ReceivingLevelScreen.class})
//?} else {
/*@Mixin({ConnectScreen.class, LevelLoadingScreen.class, ProgressScreen.class})
*///?}
public abstract class ConnectionScreenMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void rclient$solarLook(GuiGraphics ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (ConnectionScreens.draw((Screen) (Object) this, ctx, mouseX, mouseY, delta)) ci.cancel();
    }
}
