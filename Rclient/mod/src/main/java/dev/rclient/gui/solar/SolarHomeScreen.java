package dev.rclient.gui.solar;

import dev.rclient.compat.Gfx;
import dev.rclient.gui.WinterLook;
import dev.rclient.mods.HudMod;
import dev.rclient.mods.SolarMods;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * What Right Shift opens (see {@link RightShift}): the game blurred, every Solar HUD widget draggable like in the HUD
 * editor, and the Solar logo with a "Solar Settings" button in the middle. {@code oneConfig} is OneConfig's menu that
 * Right Shift asked for; Solar Settings opens it as "More mods".
 */
public class SolarHomeScreen extends HudEditorScreen {
    private static final ResourceLocation LOGO = Gfx.id("rclient", "icon.png");
    private static final int LOGO_SIZE = 56, BTN_W = 120, BTN_H = 20;

    private final Screen oneConfig;

    public SolarHomeScreen(Screen oneConfig) {
        this(null, oneConfig);
    }

    /** {@code parent}: where Done goes back to (null = the game). */
    public SolarHomeScreen(Screen parent, Screen oneConfig) {
        super(parent, Component.literal("Solar"));
        this.oneConfig = oneConfig;
    }

    private int logoTop() {
        return height / 2 - LOGO_SIZE / 2 - 18;
    }

    @Override
    protected void addButtons() {
        addRenderableWidget(new SolarButton(width / 2 - BTN_W / 2, logoTop() + LOGO_SIZE + 10, BTN_W, BTN_H,
                Component.literal("Solar Settings"), () -> show(new SolarSettingsScreen(this, oneConfig))));
        int bw = 100, y = height - 28;
        addRenderableWidget(new SolarButton(width / 2 - bw - 2, y, bw, 18, Component.literal("Reset positions"), () -> {
            SolarMods.resetPositions();
            for (HudMod m : SolarMods.hudMods()) SolarMods.setPosition(m, m.defaultPosition());
        }));
        addRenderableWidget(new SolarButton(width / 2 + 2, y, bw, 18, Component.literal("Done"), this::onClose));
    }

    @Override
    protected boolean blurGame() {
        return true;
    }

    @Override
    protected void drawBackdrop(GuiGraphics ctx, int mouseX, int mouseY) {
        int lx = width / 2 - LOGO_SIZE / 2, ly = logoTop();
        // soft gold glow behind the sun
        for (int r = LOGO_SIZE; r > 0; r -= 6) {
            int a = (int) (26 * (1 - r / (float) LOGO_SIZE));
            ctx.fill(width / 2 - r, ly + LOGO_SIZE / 2 - r / 2, width / 2 + r, ly + LOGO_SIZE / 2 + r / 2, (a << 24) | 0xFFC400);
        }
        Gfx.blit(ctx, LOGO, lx, ly, 0, 0, LOGO_SIZE, LOGO_SIZE, 512, 512, 512, 512, 0xFFFFFFFF);
        if (WinterLook.on()) WinterLook.hatOnLogo(ctx, lx, ly, LOGO_SIZE, 1f);
    }

    @Override
    public void onClose() {
        SolarMods.save();
        show(null);
    }

    /** Through a local named mc so the 26.2+ rewrite (mc.setScreen -> mc.gui.setScreen) applies. */
    private static void show(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(screen);
    }
}
