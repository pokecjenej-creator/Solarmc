package dev.rclient.mixin;

import dev.rclient.gui.solar.SolarButton;
import dev.rclient.gui.solar.SolarScreens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Wardrobe and News buttons at the bottom of the vanilla pause menu (Esc); the menu itself stays vanilla. */
@Mixin(PauseScreen.class)
public abstract class PauseScreenButtonsMixin extends Screen {
    protected PauseScreenButtonsMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("TAIL"))
    private void rclient$solarButtons(CallbackInfo ci) {
        if (!((PauseScreen) (Object) this).showsPauseMenu()) return;
        Screen self = this;
        int x = width / 2 - 102, y = height - 28;
        addRenderableWidget(new SolarButton(x, y, 100, 20, Component.literal("Wardrobe"), () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(SolarScreens.wardrobe(self));
        }));
        addRenderableWidget(new SolarButton(x + 104, y, 100, 20, Component.literal("News"), () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(SolarScreens.news(self));
        }));
    }
}
