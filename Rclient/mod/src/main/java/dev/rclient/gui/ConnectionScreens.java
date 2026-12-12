package dev.rclient.gui;

import dev.rclient.RClient;
import dev.rclient.compat.Gfx;
import dev.rclient.compat.Textures;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Solar Client's own look for the screens between menus and the game: connecting to a server, loading the world,
 * saving and leaving it, and being disconnected. A drifting star field, the Solar logo breathing in a gold glow
 * with dots circling it, the server's name and what is happening. The vanilla screens still do all the work (their
 * buttons are kept); only their drawing is replaced (see {@code ConnectionScreenMixin}).
 */
public final class ConnectionScreens {
    private ConnectionScreens() {}

    /** What the screen is about. */
    public enum Kind { CONNECTING, LOADING, MESSAGE, DISCONNECTED }

    private static final int STARS = 90;
    private static final long FADE_MS = 250;
    private static ResourceLocation glow, redGlow;
    private static boolean glowFailed;
    private static Screen lastScreen;
    private static long shownAt, lastDrawAt;
    private static boolean fadeIn;
    /** The server being joined: its name in your list (or its address) — set when the connection starts. */
    private static String server;

    /** Remembers which server is being joined, for "Joining ...". */
    public static void connecting(String name, String host) {
        server = name == null || name.isBlank() || name.equals("Minecraft Server") ? host : name;
    }

    /** The name to show for the server being joined, or null in singleplayer. */
    public static String server() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isLocalServer()) return null;
        return server;
    }

    /**
     * Draws one of the vanilla connection screens the Solar way. Returns false (vanilla draws it) when the Solar look
     * is turned off in SolarConfig or the screen is not one of them.
     */
    public static boolean draw(Screen s, GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        if (!dev.rclient.mods.SolarMods.GLOBAL.connectionScreens.get()) return false;
        Component empty = Component.empty();
        String srv = server();
        if (s instanceof net.minecraft.client.gui.screens.ConnectScreen) {
            Component status = ((dev.rclient.mixin.ConnectScreenAccessor) s).rclient$status();
            render(s, ctx, Kind.CONNECTING, joining(srv), status == null ? empty : status, null, mouseX, mouseY, delta);
        } else if (s instanceof net.minecraft.client.gui.screens.DisconnectedScreen) {
            var details = ((dev.rclient.mixin.DisconnectedScreenAccessor) s).rclient$details();
            render(s, ctx, Kind.DISCONNECTED, s.getTitle(), empty, details == null ? null : details.reason(), mouseX, mouseY, delta);
        } else if (s instanceof net.minecraft.client.gui.screens.ProgressScreen) {
            var p = (dev.rclient.mixin.ProgressScreenAccessor) s;
            Component header = p.rclient$header(), stage = p.rclient$stage();
            render(s, ctx, Kind.LOADING, header == null || header.getString().isEmpty() ? Component.literal("Loading") : header,
                    stage == null ? empty : stage, null, mouseX, mouseY, delta);
        } else if (s instanceof net.minecraft.client.gui.screens.GenericMessageScreen) {
            render(s, ctx, Kind.MESSAGE, s.getTitle(), empty, null, mouseX, mouseY, delta);
        } else {
            // the world loading screens (singleplayer world, or the terrain of a server you are joining)
            if (srv != null) render(s, ctx, Kind.LOADING, joining(srv), Component.literal("Loading terrain"), null, mouseX, mouseY, delta);
            else render(s, ctx, Kind.LOADING, Component.literal("Loading world"), Component.literal("Preparing your world"), null, mouseX, mouseY, delta);
        }
        return true;
    }

    private static Component joining(String server) {
        return Component.literal(server == null ? "Joining server" : "Joining " + server);
    }

    /**
     * Draws the whole screen: background, logo, texts, then the screen's own buttons.
     * @param status line under the title ("" for none)
     * @param detail longer text in a panel (the disconnect reason), or null
     */
    public static void render(Screen s, GuiGraphics ctx, Kind kind, Component title, Component status, Component detail,
                              int mouseX, int mouseY, float delta) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int w = s.width, h = s.height;
        long now = System.currentTimeMillis();
        if (s != lastScreen) {
            // fade in when coming from a normal screen; from one of ours (connect -> loading) it just continues
            fadeIn = now - lastDrawAt > 300;
            lastScreen = s;
            shownAt = now;
        }
        lastDrawAt = now;
        float a = fadeIn ? Math.min(1f, (now - shownAt) / (float) FADE_MS) : 1f;
        boolean bad = kind == Kind.DISCONNECTED;

        Gfx.push(ctx);
        Gfx.liftZ(ctx, 500);
        ctx.fillGradient(0, 0, w, h, 0xFF07060A, bad ? 0xFF1A0A06 : 0xFF1A1405);
        stars(ctx, w, h, now);
        if (WinterLook.on()) WinterLook.snow(ctx, w, h, now);

        // where the buttons start: everything else is laid out above them
        int buttonsTop = h;
        for (GuiEventListener c : s.children()) if (c instanceof AbstractButton b) buttonsTop = Math.min(buttonsTop, b.getY());
        int area = buttonsTop - 10;

        List<FormattedCharSequence> lines = detail == null ? List.of() : font.split(detail, Math.min(320, w - 60));
        if (lines.size() > 9) lines = lines.subList(0, 9);
        int logo = Math.max(28, Math.min(64, area / 4));
        int textH = 14 + (status.getString().isEmpty() ? 0 : 12) + (bad ? 0 : 14) + (lines.isEmpty() ? 0 : 12 + lines.size() * 10);
        // the dots circle out to about 0.75 logo from the centre: keep the text below them
        int reach = bad ? logo / 2 : Math.round(logo * 0.75f);
        int blockH = 2 * reach + 12 + textH;
        int top = Math.max(6, (area - blockH) / 2);
        int cx = w / 2, cy = top + reach;

        // logo in its glow, breathing
        float breathe = (float) Math.sin(now / 700.0);
        ResourceLocation g = glow(bad);
        if (g != null) {
            int gs = (int) (logo * (2.6f + 0.25f * breathe));
            Gfx.blit(ctx, g, cx - gs / 2, cy - gs / 2, 0, 0, gs, gs, 128, 128, 128, 128, Theme.withAlpha(0xFFFFFF, a * (bad ? 0.7f : 0.9f)));
        }
        int ls = Math.round(logo * (1f + 0.03f * breathe));
        Gfx.blit(ctx, LoadingScreenRenderer.LOGO, cx - ls / 2, cy - ls / 2, 0, 0, ls, ls, 512, 512, 512, 512,
                Theme.withAlpha(bad ? 0xB0B0B0 : 0xFFFFFF, a));
        if (WinterLook.on()) WinterLook.hatOnLogo(ctx, cx - ls / 2, cy - ls / 2, ls, a);
        if (!bad) orbit(ctx, cx, cy, logo * 0.6f, now, a);

        // title, status, progress
        int y = cy + reach + 12;
        Gfx.push(ctx);
        Gfx.translate(ctx, cx, y);
        Gfx.scale(ctx, 1.5f);
        String t = fit(font, title.getString(), (int) ((w - 40) / 1.5f));
        ctx.drawString(font, t, -font.width(t) / 2, 0, Theme.withAlpha(bad ? 0xFFB4A0 : 0xFFF3C4, a), true);
        Gfx.pop(ctx);
        y += 18;
        String st = status.getString();
        if (!st.isEmpty()) {
            if (!bad && !st.endsWith(".") && !st.endsWith("!")) st += "...".substring(0, (int) (now / 400 % 4));
            st = fit(font, st, w - 40);
            ctx.drawString(font, st, cx - font.width(st) / 2, y, Theme.withAlpha(0x9A9070, a), false);
            y += 12;
        }
        if (!bad) {
            bar(ctx, cx, y + 2, Math.min(180, w - 80), now, a);
            y += 14;
        }
        if (!lines.isEmpty()) {
            int lw = 0;
            for (FormattedCharSequence l : lines) lw = Math.max(lw, font.width(l));
            int px = cx - lw / 2 - 10, py = y + 2, pw = lw + 20, ph = lines.size() * 10 + 10;
            ctx.fill(px, py, px + pw, py + ph, Theme.withAlpha(0x000000, a * 0.55f));
            ctx.fill(px, py, px + 2, py + ph, Theme.withAlpha(bad ? 0xFF6A4A : 0xFFC400, a));
            for (int i = 0; i < lines.size(); i++) {
                FormattedCharSequence l = lines.get(i);
                ctx.drawString(font, l, cx - font.width(l) / 2, py + 6 + i * 10, Theme.withAlpha(0xFFF2F2F2, a), false);
            }
        }

        Gfx.pop(ctx);

        // the screen's own buttons (Cancel, Back to server list, ...)
        for (GuiEventListener c : s.children()) {
            if (c instanceof AbstractButton b) {
                //? if >=26.1 {
                /*b.extractRenderState(ctx, mouseX, mouseY, delta);
                *///?} else {
                b.render(ctx, mouseX, mouseY, delta);
                //?}
            }
        }
    }

    /** A slow star field drifting up; each star twinkles. Deterministic, so it looks the same frame to frame. */
    private static void stars(GuiGraphics ctx, int w, int h, long now) {
        for (int i = 0; i < STARS; i++) {
            long seed = i * 0x9E3779B97F4A7C15L;
            float fx = frac(seed), fy = frac(seed >>> 13), speed = 2f + 10f * frac(seed >>> 27);
            float tw = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(now / (500.0 + 900 * frac(seed >>> 41)) + i));
            int x = (int) (fx * w);
            int y = (int) (((fy * (h + 10) - now / 1000.0 * speed) % (h + 10) + h + 10) % (h + 10)) - 5;
            int size = frac(seed >>> 7) > 0.85f ? 2 : 1;
            int col = frac(seed >>> 19) > 0.7f ? 0xFFD54A : 0xFFF3C4;
            ctx.fill(x, y, x + size, y + size, Theme.withAlpha(col, tw * (size == 2 ? 0.9f : 0.6f)));
        }
    }

    private static float frac(long v) {
        return ((v ^ (v >>> 31)) & 0xFFFF) / 65535f;
    }

    /** Three gold dots circling the logo at different speeds, each with a fading trail. */
    private static void orbit(GuiGraphics ctx, int cx, int cy, float r, long now, float a) {
        for (int d = 0; d < 3; d++) {
            double speed = 1.6 + d * 0.55, phase = d * 2.1;
            float rr = r * (1f + d * 0.12f);
            for (int k = 7; k >= 0; k--) {
                double ang = now / 1000.0 * speed + phase - k * 0.09;
                int x = cx + (int) Math.round(Math.cos(ang) * rr), y = cy + (int) Math.round(Math.sin(ang) * rr * 0.92);
                int s = k == 0 ? 3 : k < 3 ? 2 : 1;
                ctx.fill(x - s / 2, y - s / 2, x - s / 2 + s, y - s / 2 + s, Theme.withAlpha(k == 0 ? 0xFFE066 : 0xFFC400, a * (1f - k / 8f)));
            }
        }
    }

    /** A thin bar with a gold light sliding back and forth (no real progress is known). */
    private static void bar(GuiGraphics ctx, int cx, int y, int bw, long now, float a) {
        int x0 = cx - bw / 2;
        ctx.fill(x0, y, x0 + bw, y + 2, Theme.withAlpha(0x2A2516, a));
        double p = (Math.sin(now / 520.0) + 1) / 2; // 0..1
        int seg = bw / 3, sx = x0 + (int) Math.round(p * (bw - seg));
        ctx.fillGradient(sx, y, sx + seg, y + 2, Theme.withAlpha(0xFFE066, a), Theme.withAlpha(0xFFC400, a));
    }

    private static String fit(Font font, String s, int max) {
        if (font.width(s) <= max) return s;
        while (!s.isEmpty() && font.width(s + "...") > max) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    /** Soft round glow (gold, or red-orange after a disconnect), drawn once with Java2D. */
    private static ResourceLocation glow(boolean bad) {
        if (glowFailed) return null;
        ResourceLocation cached = bad ? redGlow : glow;
        if (cached != null) return cached;
        try {
            BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            Color core = bad ? new Color(255, 110, 60, 120) : new Color(255, 196, 0, 140);
            Color edge = bad ? new Color(255, 110, 60, 0) : new Color(255, 196, 0, 0);
            g.setPaint(new RadialGradientPaint(64f, 64f, 64f, new float[] {0f, 1f}, new Color[] {core, edge}));
            g.fillRect(0, 0, 128, 128);
            g.dispose();
            ResourceLocation id = Textures.register(img, bad ? "connection_glow_red" : "connection_glow");
            if (bad) redGlow = id; else glow = id;
            return id;
        } catch (Exception | LinkageError e) {
            glowFailed = true;
            RClient.LOG.warn("Solar connection screen glow could not be made: {}", e.toString());
            return null;
        }
    }
}
