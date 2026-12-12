package dev.rclient.gui.solar;

import dev.rclient.RClient;
import dev.rclient.compat.Gfx;
import dev.rclient.gui.WinterLook;
import dev.rclient.solar.Winter;
import dev.rclient.solar.Changelog;
import dev.rclient.util.Branding;
import dev.rclient.util.Theme;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.function.Supplier;

/**
 * Solar Client main menu (replaces Minecraft's title screen, see mixin/TitleScreenSwapMixin): SolarMC logo, a panel
 * of icon buttons (play, Wardrobe, Friends, News, What's new, Mods, Options, Quit), the account card (opens Accounts), quick
 * links (website, Discord, screenshots) and a "What's new" card. If it ever fails, {@link #failed} switches back to
 * the vanilla title screen for the rest of the session.
 */
public class SolarTitleScreen extends Screen {
    public static final String WEBSITE = SolarUi.WEBSITE;
    private static final ResourceLocation LOGO = Gfx.id("rclient", "icon.png");
    private static final int BTN_W = 210, BTN_H = 20, GAP = 4, LOGO_SIZE = 52;

    /** Set when this screen throws; the vanilla title screen is used from then on. */
    public static volatile boolean failed;

    private int panelTop, panelBottom;

    /** The intro (sun drops in, rays, buttons fly in one after another) plays the first time this session. */
    private static boolean introPlayed;
    private static long introStart;
    private static final long INTRO_MS = 1800;
    private static final int RAYS = 12;

    public SolarTitleScreen() {
        super(Component.literal("SolarMC"));
    }

    private int buttonsTop() {
        return Math.max(height / 2 - 30, LOGO_SIZE + 34);
    }

    @Override
    protected void init() {
        try {
            int x = (width - BTN_W) / 2, half = (BTN_W - GAP) / 2;
            int y = buttonsTop();
            panelTop = y - 8;
            add(x, y, BTN_W, Icon.SINGLEPLAYER, "Singleplayer", () -> new SelectWorldScreen(this));
            y += BTN_H + GAP;
            add(x, y, BTN_W, Icon.MULTIPLAYER, "Multiplayer", () -> new JoinMultiplayerScreen(this));
            y += BTN_H + GAP;
            // "Wardrobe" is the longest label, so its button is a little wider
            int wardW = 76, friendsW = (BTN_W - 2 * GAP - wardW) / 2;
            add(x, y, wardW, Icon.WARDROBE, "Wardrobe", () -> SolarScreens.wardrobe(this));
            add(x + wardW + GAP, y, friendsW, Icon.FRIENDS, "Friends", () -> SolarScreens.friends(this));
            add(x + wardW + friendsW + 2 * GAP, y, BTN_W - wardW - friendsW - 2 * GAP, Icon.NEWS, "News", () -> SolarScreens.news(this));
            y += BTN_H + GAP;
            boolean modMenu = FabricLoader.getInstance().isModLoaded("modmenu");
            add(x, y, half, Icon.CHANGELOG, "What's new", () -> SolarScreens.changelog(this));
            add(x + half + GAP, y, half, Icon.COIN, "Rewards", () -> SolarScreens.rewards(this));
            y += BTN_H + GAP;
            add(x, y, half, Icon.OPTIONS, "Options", this::options);
            addRenderableWidget(new SolarButton(x + half + GAP, y, half, BTN_H, Icon.QUIT, Component.literal("Quit Game"),
                    () -> Minecraft.getInstance().stop()));
            panelBottom = y + BTN_H + 8;

            // quick links, top right
            int s = 20, qx = width - 4 - s;
            addRenderableWidget(SolarButton.iconOnly(qx, 4, s, Icon.SCREENSHOTS, "Screenshots", () -> { Minecraft mc = Minecraft.getInstance(); mc.setScreen(ScreenshotScreens.screenshots(this)); }));
            qx -= s + GAP;
            addRenderableWidget(SolarButton.iconOnly(qx, 4, s, Icon.FOLDER, "Clips", () -> { Minecraft mc = Minecraft.getInstance(); mc.setScreen(SolarScreens.clips(this)); }));
            qx -= s + GAP;
            addRenderableWidget(SolarButton.iconOnly(qx, 4, s, Icon.DISCORD, "Discord", () -> SolarUi.openLink(this, SolarUi.DISCORD)));
            qx -= s + GAP;
            addRenderableWidget(SolarButton.iconOnly(qx, 4, s, Icon.WEBSITE, "Website", () -> SolarUi.openLink(this, SolarUi.WEBSITE)));
            // social: chat (red unread count), clubs and leaderboard, in a second row under the quick links
            int sx = width - 4 - s;
            addRenderableWidget(new BadgeButton(sx, 4 + s + GAP, s, Icon.CHAT, "Solar Chat", dev.rclient.solar.Chat::unread,
                    () -> { Minecraft mc = Minecraft.getInstance(); mc.setScreen(ChatScreens.chat(this)); }));
            sx -= s + GAP;
            addRenderableWidget(SolarButton.iconOnly(sx, 4 + s + GAP, s, Icon.CLUBS, "Clubs",
                    () -> { Minecraft mc = Minecraft.getInstance(); mc.setScreen(ClubsScreens.clubs(this)); }));
            sx -= s + GAP;
            addRenderableWidget(SolarButton.iconOnly(sx, 4 + s + GAP, s, Icon.TROPHY, "Leaderboard",
                    () -> { Minecraft mc = Minecraft.getInstance(); mc.setScreen(SocialScreens.leaderboard(this)); }));
            if (Winter.season()) {
                sx -= s + GAP;
                addRenderableWidget(SolarButton.iconOnly(sx, 4 + s + GAP, s, Icon.GIFT, "Advent calendar",
                        () -> { Minecraft mc = Minecraft.getInstance(); mc.setScreen(SolarScreens.advent(this)); }));
            }
            if (modMenu) {
                qx -= s + GAP;
                addRenderableWidget(SolarButton.iconOnly(qx, 4, s, Icon.MODS, "Mods", () -> {
                    Minecraft mc = Minecraft.getInstance();
                    mc.setScreen(modMenu());
                }));
            }

            addRenderableWidget(new AccountCard(this));

            // "What's new" card, right side, only when there is room next to the logo
            List<Changelog.Release> log = Changelog.bundled();
            int cardW = 130;
            if (!log.isEmpty() && width >= BTN_W + 2 * cardW + 40) {
                addRenderableWidget(new NewsCard(width - 4 - cardW, 4 + 2 * (20 + GAP), cardW, log.get(0), () -> { Minecraft mc = Minecraft.getInstance(); mc.setScreen(SolarScreens.changelog(this)); }));
            }
            if (!introPlayed) scheduleReveals();
        } catch (Throwable t) {
            fail(t);
        }
    }

    /**
     * Buttons fly in one after another once the intro starts: the menu first, top to bottom, then the cards and corner
     * buttons. Until then (the loading screen is still fading out over this one) they wait out of sight.
     */
    private void scheduleReveals() {
        long base = introStart == 0 ? Long.MAX_VALUE / 4 : introStart;
        List<SolarButton> buttons = new java.util.ArrayList<>();
        for (var child : children()) if (child instanceof SolarButton b) buttons.add(b);
        buttons.sort(java.util.Comparator.comparingInt((SolarButton b) -> isCorner(b) ? 1 : 0)
                .thenComparingInt(SolarButton::getY).thenComparingInt(SolarButton::getX));
        for (int i = 0; i < buttons.size(); i++) buttons.get(i).revealAt(base + 420 + i * 45L);
    }

    /** Starts the intro when nothing covers this screen any more. */
    private void startIntroWhenVisible() {
        if (introPlayed || introStart != 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() != null || mc.screen != this) return;
        introStart = System.currentTimeMillis();
        scheduleReveals();
    }

    private boolean isCorner(SolarButton b) {
        return b.getY() < panelTop - 8;
    }

    /** 0..1 progress of the intro between {@code from} and {@code to} ms after it starts (1 once it has played). */
    private static float intro(long from, long to) {
        if (introPlayed) return 1f;
        if (introStart == 0) return 0f;
        float p = (System.currentTimeMillis() - introStart - from) / (float) (to - from);
        return Math.max(0f, Math.min(1f, p));
    }

    private static float easeOutBack(float p) {
        float c = 1.6f;
        return 1 + (c + 1) * (float) Math.pow(p - 1, 3) + c * (float) Math.pow(p - 1, 2);
    }

    private static float easeOutCubic(float p) {
        return 1 - (1 - p) * (1 - p) * (1 - p);
    }

    private void add(int x, int y, int w, Icon icon, String label, Supplier<Screen> next) {
        addRenderableWidget(new SolarButton(x, y, w, BTN_H, icon, Component.literal(label), () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(next.get());
        }));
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
            startIntroWhenVisible();
            super.render(ctx, mouseX, mouseY, delta);
            drawBranding(ctx);
        } catch (Throwable t) {
            fail(t);
        }
    }

    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        if (WinterLook.on()) WinterLook.snow(ctx, width, height, System.currentTimeMillis());
        drawPanel(ctx);
    }

    private void drawPanel(GuiGraphics ctx) {
        if (!introPlayed && introStart != 0 && System.currentTimeMillis() - introStart > INTRO_MS) introPlayed = true;
        // the panel opens from its middle before the buttons fly in
        float open = easeOutCubic(intro(250, 650));
        if (open <= 0) return;
        int x = (width - BTN_W) / 2 - 10, full = panelBottom - panelTop;
        int hgt = Math.max(2, Math.round(full * open));
        SolarUi.panel(ctx, x, panelTop + (full - hgt) / 2, BTN_W + 20, hgt);
    }

    private void drawBranding(GuiGraphics ctx) {
        long now = System.currentTimeMillis();
        int bob = (int) Math.round(Math.sin(now / 900.0) * 1.5);
        int top = buttonsTop() - LOGO_SIZE - 26 + bob;
        String title = "SolarMC";
        float scale = 3f;
        int titleW = (int) (font.width(title) * scale);
        int total = LOGO_SIZE + 8 + titleW;
        int lx = (width - total) / 2;

        // the sun drops in with a little overshoot, light rays turn behind it
        float drop = intro(0, 650);
        float sun = drop <= 0 ? 0 : easeOutBack(drop);
        float cx = lx + LOGO_SIZE / 2f, cy = top + LOGO_SIZE * 0.58f - (1 - sun) * 46f;
        drawRays(ctx, cx, cy, now, easeOutCubic(intro(200, 1000)));
        if (drop > 0) {
            float s = 0.4f + 0.6f * sun;
            Gfx.push(ctx);
            Gfx.translate(ctx, cx, cy);
            Gfx.scale(ctx, s);
            Gfx.translate(ctx, -LOGO_SIZE / 2f, -LOGO_SIZE * 0.58f);
            Gfx.blit(ctx, LOGO, 0, 0, 0, 0, LOGO_SIZE, LOGO_SIZE, 512, 512, 512, 512,
                    Theme.withAlpha(0xFFFFFF, Math.min(1f, drop * 2.5f)));
            if (WinterLook.on() && drop >= 1) WinterLook.hatOnLogo(ctx, 0, 0, LOGO_SIZE, 1f);
            Gfx.pop(ctx);
        }

        // the name pops in letter by letter
        float letters = intro(350, 950);
        if (letters > 0) {
            float tx = lx + LOGO_SIZE + 8, ty = top + (LOGO_SIZE - 8 * scale) / 2f;
            int n = title.length();
            float x = 0;
            for (int i = 0; i < n; i++) {
                String ch = title.substring(i, i + 1);
                float lp = Math.max(0f, Math.min(1f, letters * (n + 3) / 4f - i / 4f));
                float cw = font.width(ch);
                if (lp > 0.04f) {
                    float ls = easeOutBack(lp);
                    Gfx.push(ctx);
                    Gfx.translate(ctx, tx + (x + cw / 2f) * scale, ty + 4 * scale + (1 - lp) * 10f);
                    Gfx.scale(ctx, scale * ls);
                    ctx.drawString(font, ch, -Math.round(cw / 2f), -4, Theme.wave(i * 120L), true);
                    Gfx.pop(ctx);
                }
                x += cw;
            }
        }
        if (intro(800, 1200) > 0.1f) {
            String tagline = "Faster Minecraft. Nothing that gets you banned.";
            int a = Math.round(intro(800, 1200) * 255);
            ctx.drawString(font, tagline, (width - font.width(tagline)) / 2, top + LOGO_SIZE + 6 - bob,
                    a << 24 | (Theme.TEXT_DIM & 0xFFFFFF), false);
        }

        String left = RClient.NAME + " " + RClient.VERSION;
        ctx.drawString(font, left, 4, height - 12, Theme.TEXT_DIM, false);
        String right = "Copyright Mojang AB. Do not distribute!";
        ctx.drawString(font, right, width - font.width(right) - 4, height - 12, Theme.TEXT_DIM, false);
    }

    /** Soft light rays turning slowly behind the sun: dots along each ray, fading outwards (no pose rotation). */
    private static void drawRays(GuiGraphics ctx, float cx, float cy, long now, float alpha) {
        if (alpha <= 0) return;
        float t = (now % 3_600_000L) / 1000f; // an hour's loop: epoch seconds are too big for a float
        for (int i = 0; i < RAYS; i++) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(t * 1.3f + i * 1.7f);
            double ang = Math.toRadians(t * 6f + i * (360f / RAYS));
            float dx = (float) Math.cos(ang), dy = (float) Math.sin(ang);
            int len = 44 + (i % 3) * 14, size = 2 + (i % 2);
            for (int r = 12; r < len; r += 2) {
                float fall = 1 - (r - 12f) / (len - 12f);
                int a = Math.round(255 * alpha * (0.10f + 0.12f * pulse) * fall);
                if (a <= 2) continue;
                int px = Math.round(cx + dx * r), py = Math.round(cy + dy * r);
                ctx.fill(px - size / 2, py - size / 2, px - size / 2 + size, py - size / 2 + size, a << 24 | 0xFFC400);
            }
        }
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

    /** Top-left card with the player's head and name; opens Accounts. */
    private static final class AccountCard extends SolarButton {
        AccountCard(Screen parent) {
            super(4, 4, width(), 30, null, Component.literal("Accounts"), () -> {
                Minecraft mc = Minecraft.getInstance();
                mc.setScreen(SolarScreens.accounts(parent));
            });
            setTooltip(Tooltip.create(Component.literal("Switch account")));
        }

        private static int width() {
            Font font = Minecraft.getInstance().font;
            return 32 + Math.max(font.width(Branding.playerName()), font.width("Switch account")) + 22;
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            Font font = Minecraft.getInstance().font;
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            float k = hover();
            ctx.fill(x, y, x + w, y + h, fade(Theme.lerp(0xAA000000, 0xCC241E14, k)));
            ctx.fill(x, y, x + 2, y + h, fade(Theme.YELLOW));
            if (k > 0.02f) Gfx.outline(ctx, x, y, w, h, fade(Theme.withAlpha(Theme.YELLOW, k)));
            if (!textVisible()) return;
            Branding.drawHead(ctx, x + 6, y + 5, 20);
            ctx.drawString(font, Branding.playerName(), x + 32, y + 5, fade(Theme.TEXT), true);
            ctx.drawString(font, "Switch account", x + 32, y + 17, fade(Theme.lerp(Theme.TEXT_DIM, Theme.YELLOW_LIGHT, k)), false);
            Icon.ACCOUNTS.draw(ctx, x + w - 19, y + 7, fade(Theme.lerp(0xFF6A6A6A, Theme.YELLOW, k)));
        }
    }

    /** Small card with the newest changelog entry; opens What's new. */
    private static final class NewsCard extends SolarButton {
        private final Changelog.Release release;

        NewsCard(int x, int y, int w, Changelog.Release release, Runnable onPress) {
            super(x, y, w, 56, null, Component.literal("What's new in " + release.version()), onPress);
            this.release = release;
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            Font font = Minecraft.getInstance().font;
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            float k = hover();
            ctx.fill(x, y, x + w, y + h, fade(Theme.lerp(0x99000000, 0xCC241E14, k)));
            ctx.fill(x, y, x + w, y + 1, fade(Theme.YELLOW));
            if (k > 0.02f) Gfx.outline(ctx, x, y, w, h, fade(Theme.withAlpha(Theme.YELLOW, k)));
            if (!textVisible()) return;
            Icon.CHANGELOG.draw(ctx, x + 4, y + 4, fade(Theme.YELLOW));
            ctx.drawString(font, "What's new · " + release.version(), x + 24, y + 8, fade(Theme.YELLOW), true);
            List<String> entries = release.allEntries();
            int ly = y + 24;
            if (!entries.isEmpty()) {
                var lines = font.split(Component.literal(entries.get(0)), w - 10);
                for (int i = 0; i < Math.min(2, lines.size()); i++, ly += 10) {
                    ctx.drawString(font, lines.get(i), x + 5, ly, fade(Theme.TEXT), false);
                }
            }
            String more = entries.size() > 1 ? "+" + (entries.size() - 1) + " more · click to read" : "Click to read";
            ctx.drawString(font, more, x + 5, y + h - 11, fade(Theme.lerp(Theme.TEXT_DIM, Theme.YELLOW_LIGHT, k)), false);
        }
    }
}
