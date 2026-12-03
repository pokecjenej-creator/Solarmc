package dev.rclient.mixin;

import dev.rclient.gui.solar.BadgeButton;
import dev.rclient.gui.solar.ChatScreens;
import dev.rclient.gui.solar.ClubsScreens;
import dev.rclient.gui.solar.Icon;
import dev.rclient.gui.solar.ScreenshotScreens;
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

/**
 * Solar row at the bottom of the vanilla pause menu (Esc): Wardrobe and News, with Friends, the screenshots folder,
 * What's new and Rewards as icon buttons on either side. The menu itself stays vanilla.
 */
@Mixin(PauseScreen.class)
public abstract class PauseScreenButtonsMixin extends Screen {
    protected PauseScreenButtonsMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("TAIL"))
    private void rclient$solarButtons(CallbackInfo ci) {
        if (!((PauseScreen) (Object) this).showsPauseMenu()) return;
        Screen self = this;
        int x = width / 2 - 102, y = height - 28;
        addRenderableWidget(SolarButton.iconOnly(x - 48, y, 20, Icon.FRIENDS, "Friends", () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(SolarScreens.friends(self));
        }));
        addRenderableWidget(SolarButton.iconOnly(x - 24, y, 20, Icon.SCREENSHOTS, "Screenshots", () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(ScreenshotScreens.screenshots(self));
        }));
        addRenderableWidget(new BadgeButton(x + 256, y, 20, Icon.CHAT, "Solar Chat", dev.rclient.solar.Chat::unread, () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(ChatScreens.chat(self));
        }));
        addRenderableWidget(SolarButton.iconOnly(x + 280, y, 20, Icon.CLUBS, "Clubs", () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(ClubsScreens.clubs(self));
        }));
        addRenderableWidget(new SolarButton(x, y, 100, 20, Icon.WARDROBE, Component.literal("Wardrobe"), () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(SolarScreens.wardrobe(self));
        }));
        addRenderableWidget(new SolarButton(x + 104, y, 100, 20, Icon.NEWS, Component.literal("News"), () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(SolarScreens.news(self));
        }));
        addRenderableWidget(SolarButton.iconOnly(x + 208, y, 20, Icon.CHANGELOG, "What's new", () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(SolarScreens.changelog(self));
        }));
        addRenderableWidget(SolarButton.iconOnly(x + 232, y, 20, Icon.COIN, "Rewards", () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(SolarScreens.rewards(self));
        }));
        addRenderableWidget(SolarButton.iconOnly(x - 72, y, 20, Icon.FOLDER, "Clips", () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(SolarScreens.clips(self));
        }));
    }
}
