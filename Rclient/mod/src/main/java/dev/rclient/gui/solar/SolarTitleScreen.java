package dev.rclient.gui.solar;

import dev.rclient.RClient;
import dev.rclient.compat.Gfx;
import dev.rclient.util.Branding;
import dev.rclient.util.Theme;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.net.URI;
import java.util.function.Supplier;

/**
 * Solar Client main menu (replaces Minecraft's title screen, see mixin/TitleScreenSwapMixin): SolarMC logo, themed
 * buttons for play, Wardrobe, News, Accounts, website, Mods (with Mod Menu), Options and Quit, and an account card.
 * If it ever fails, {@link #failed} switches back to the vanilla title screen for the rest of the session.
 */
public class SolarTitleScreen extends Screen {
    public static final String WEBSITE = "https://solarmc.fun";
    private static final ResourceLocation LOGO = Gfx.id("rclient", "icon.png");

    /** Set when this screen throws; the vanilla title screen is used from then on. */
    public static volatile boolean failed;

    public SolarTitleScreen() {
        super(Component.literal("SolarMC"));
    }

    @Override
    protected void init() {
        try {
            int w = 200, h = 20, gap = 4;
            int x = (width - w) / 2;
            int y = Math.max(height / 2 - 34, 96);
            add(x, y, w, h, "Singleplayer", () -> new SelectWorldScreen(this));
            y += h + gap;
            add(x, y, w, h, "Multiplayer", () -> new JoinMultiplayerScreen(this));
            y += h + gap;
            int half = (w - gap) / 2;
            add(x, y, half, h, "Wardrobe", () -> SolarScreens.wardrobe(this));
            add(x + half + gap, y, half, h, "News", () -> SolarScreens.news(this));
            y += h + gap;
            add(x, y, half, h, "Accounts", () -> SolarScreens.accounts(this));
            addRenderableWidget(new SolarButton(x + half + gap, y, half, h, Component.literal("Website"),
                    () -> ConfirmLinkScreen.confirmLinkNow(this, URI.create(WEBSITE))));
            y += h + gap;
            if (FabricLoader.getInstance().isModLoaded("modmenu")) {
                add(x, y, w, h, "Mods", this::modMenu);
                y += h + gap;
            }
            add(x, y, half, h, "Options", this::options);
            addRenderableWidget(new SolarButton(x + half + gap, y, half, h, Component.literal("Quit Game"),
                    () -> Minecraft.getInstance().stop()));
        } catch (Throwable t) {
            fail(t);
        }
    }

    private void add(int x, int y, int w, int h, String label, Supplier<Screen> next) {
        addRenderableWidget(new SolarButton(x, y, w, h, Component.literal(label), () -> { Minecraft mc = Minecraft.getInstance(); mc.setScreen(next.get()); }));
    }

    private Screen options() {
        //? if >=26.1 && <26.3 {
        /*return new OptionsScreen(this, Minecraft.getInstance().options, false);
        *///?} else {
        return new OptionsScreen(this, Minecraft.getInstance().options);
        //?}
    }

    private Screen modMenu() {
        try {
            return (Screen) Class.forName("com.terraformersmc.modmenu.gui.ModsScreen").getConstructor(Screen.class).newInstance(this);
        } catch (Throwable t) {
            RClient.LOG.warn("Mod Menu screen unavailable: {}", t.toString());
            return this;
        }
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        try {
            super.render(ctx, mouseX, mouseY, delta);
            drawBranding(ctx);
        } catch (Throwable t) {
            fail(t);
        }
    }

    private void drawBranding(GuiGraphics ctx) {
        int logo = 56;
        int top = Math.max(height / 2 - 34, 96) - logo - 30;
        String title = "SolarMC";
        float scale = 3f;
        int titleW = (int) (font.width(title) * scale);
        int total = logo + 8 + titleW;
        int lx = (width - total) / 2;
        Gfx.blit(ctx, LOGO, lx, top, 0, 0, logo, logo, 512, 512, 512, 512, 0xFFFFFFFF);
        Gfx.push(ctx);
        Gfx.translate(ctx, lx + logo + 8, top + (logo - 8 * scale) / 2f);
        Gfx.scale(ctx, scale);
        ctx.drawString(font, title, 0, 0, Theme.YELLOW, true);
        Gfx.pop(ctx);
        String tagline = "Solar Client";
        ctx.drawString(font, tagline, (width - font.width(tagline)) / 2, top + logo + 6, Theme.TEXT_DIM, false);

        // account card, top left
        String name = Branding.playerName();
        String version = RClient.NAME + " " + RClient.VERSION;
        int cardW = 32 + Math.max(font.width(name), font.width(version)) + 8;
        int cy = 4;
        ctx.fill(4, cy, 4 + cardW, cy + 30, 0xAA000000);
        ctx.fill(4, cy, 6, cy + 30, Theme.YELLOW);
        Branding.drawHead(ctx, 10, cy + 5, 20);
        ctx.drawString(font, name, 36, cy + 5, Theme.TEXT, true);
        ctx.drawString(font, version, 36, cy + 17, Theme.TEXT_DIM, false);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private void fail(Throwable t) {
        if (failed) return;
        failed = true;
        RClient.LOG.error("Solar title screen failed, using the vanilla title screen", t);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.setScreen(new TitleScreen()));
    }
}
