package dev.rclient.mixin;

import dev.rclient.RClient;
import dev.rclient.util.Branding;
import dev.rclient.util.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Yellow Solar Client branding on the main menu. */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    protected TitleScreenMixin(Component title) { super(title); }

    @Inject(method = "render", at = @At("TAIL"))
    private void rclient$render(GuiGraphics ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        ctx.fillGradient(0, height - 34, width, height, 0x00000000, 0x66FFC400);
        ctx.fill(6, 6, 8, 34, Theme.YELLOW);
        ctx.fill(8, 6, 40 + font.width(Branding.playerName()) + 10, 34, 0xAA000000);
        Branding.drawHead(ctx, 12, 10, 20);
        ctx.drawString(font, RClient.NAME + " " + RClient.VERSION, 38, 10, Theme.wave(0), true);
        ctx.drawString(font, Branding.playerName(), 38, 22, Theme.TEXT_DIM, false);
        String hint = "Right Shift in-game: SolarConfig";
        ctx.drawString(font, hint, width - font.width(hint) - 4, 4, Theme.YELLOW, true);
    }
}
