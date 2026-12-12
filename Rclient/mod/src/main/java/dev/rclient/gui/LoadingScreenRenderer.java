package dev.rclient.gui;

import dev.rclient.compat.Gfx;
import dev.rclient.RClient;
import dev.rclient.util.Branding;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Solar Client's launch animation, drawn over the vanilla loading overlay: the Solar sun rises over a horizon,
 * breathes with a soft bloom while light rays turn behind it, energy rings pulse out, sparks orbit it and embers
 * drift up; the title appears letter by letter and a shimmering bar shows the progress. Everything is driven by
 * the clock (not frames), so it is equally smooth at any frame rate, and it starts over for every new load.
 */
public final class LoadingScreenRenderer {
    public static final ResourceLocation LOGO = Gfx.id("rclient", "textures/logo.png");
    private static final String[] TIPS = {
            "Right Shift opens Solar Settings: all your mods in one place",
            "Edit HUD Layout: drag Solar widgets anywhere on screen",
            "Equip your Solar cosmetics in the launcher Wardrobe",
            "Play more to unlock new Solar Client capes",
            "Performance mods come with the Solar Client launcher"
    };
    private static final float TIP_SECONDS = 3.5f;
    private static final int EMBERS = 46;
    private static final int RAYS = 14;

    /** Shown progress, eased towards the real one. */
    private static float smooth;
    private static long startNanos, lastNanos;

    private LoadingScreenRenderer() {}

    // ---------- easing ----------
    private static float clamp01(float v) { return v < 0 ? 0 : Math.min(1, v); }
    private static float easeOutCubic(float x) { x = clamp01(x); float k = 1 - x; return 1 - k * k * k; }
    private static float easeOutBack(float x) {
        x = clamp01(x);
        float c1 = 1.70158f, c3 = c1 + 1, k = x - 1;
        return 1 + c3 * k * k * k + c1 * k * k;
    }
    /** 0..1 of an animation that starts at `from` seconds and lasts `len`. */
    private static float phase(float t, float from, float len) { return clamp01((t - from) / len); }
    /** A stable pseudo-random number 0..1 for particle `i`, stream `k`. */
    private static float rand(int i, int k) {
        int h = i * 374761393 + k * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    public static void render(GuiGraphics ctx, float progress, float alpha, boolean textReady) {
        Minecraft mc = Minecraft.getInstance();
        int w = ctx.guiWidth(), h = ctx.guiHeight();

        long now = System.nanoTime();
        // a new load (nothing drawn for a while) plays the intro again
        if (startNanos == 0 || now - lastNanos > 1_000_000_000L) { startNanos = now; smooth = 0; }
        float dt = startNanos == now ? 0 : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        float t = (now - startNanos) / 1e9f;
        smooth += (progress - smooth) * (1 - (float) Math.exp(-dt * 5));
        if (progress >= 1f) smooth = Math.max(smooth, 0.995f);
        float shown = clamp01(smooth);
        // leaving: the overlay fades out after loading; the sun swells into it
        boolean leaving = progress >= 1f && alpha < 1f;
        float exit = leaving ? 1 - alpha : 0;

        Gfx.push(ctx);
        Gfx.liftZ(ctx, 1000);

        // ---- sky: deep black to warm amber, and a sunrise glow that climbs with the progress
        ctx.fillGradient(0, 0, w, h, Theme.withAlpha(0x050505, alpha), Theme.withAlpha(0x1C1400, alpha));
        int glowTop = (int) (h * (0.95f - 0.45f * easeOutCubic(shown)));
        ctx.fillGradient(0, glowTop, w, h, Theme.withAlpha(0xFF9A00, 0), Theme.withAlpha(0xFF9A00, alpha * 0.22f));

        int size = Math.min(110, h / 4);
        float cx = w / 2f, cy = h / 2f - size * 0.35f;
        float intro = easeOutCubic(phase(t, 0.15f, 1.1f));
        float breathe = 1 + 0.025f * (float) Math.sin(t * 2.2f);
        float sunScale = breathe * (1 + exit * 0.35f);
        // the sun's disc sits a bit below the middle of the logo
        float sunX = cx, sunY = cy + size * 0.08f;

        // ---- light rays turning behind the sun
        float rays = alpha * intro;
        if (rays > 0) {
            int len = (int) (Math.max(w, h) * 0.75f);
            for (int i = 0; i < RAYS; i++) {
                Gfx.push(ctx);
                Gfx.translate(ctx, sunX, sunY);
                Gfx.rotate(ctx, t * 7f + i * (360f / RAYS));
                float pulse = 0.5f + 0.5f * (float) Math.sin(t * 1.3f + i * 1.7f);
                int rw = 3 + (i % 3) * 2;
                ctx.fillGradient(-rw / 2, -len, rw / 2 + 1, -size / 3,
                        Theme.withAlpha(0xFFC400, 0), Theme.withAlpha(0xFFC400, rays * (0.035f + 0.045f * pulse)));
                Gfx.pop(ctx);
            }
        }

        // ---- energy rings: rotated squares that expand from the sun and fade
        for (int i = 0; i < 3; i++) {
            float p = ((t - 0.9f) / 2.4f + i / 3f) % 1f;
            if (t < 0.9f || p < 0) continue;
            float r = size * (0.45f + p * 1.6f);
            int a = (int) (Math.max(0, 1 - p) * 255 * 0.35f * alpha);
            if (a <= 0) continue;
            Gfx.push(ctx);
            Gfx.translate(ctx, sunX, sunY);
            Gfx.rotate(ctx, 45 + t * 12);
            Gfx.outline(ctx, (int) -r, (int) -r, (int) (2 * r), (int) (2 * r), a << 24 | 0xFFC400);
            Gfx.pop(ctx);
        }

        // ---- embers drifting up
        for (int i = 0; i < EMBERS; i++) {
            float speed = 0.04f + rand(i, 1) * 0.09f;
            float life = (t * speed + rand(i, 2)) % 1f;
            float x = rand(i, 3) * w + (float) Math.sin(t * (0.6f + rand(i, 4)) + i) * 10;
            float y = h + 6 - life * (h + 12);
            float fade = Math.min(1, life * 6) * Math.min(1, (1 - life) * 3);
            float s = 1 + rand(i, 5) * 2.2f;
            int color = rand(i, 6) < 0.5f ? 0xFFC400 : 0xFF7A00;
            Gfx.push(ctx);
            Gfx.translate(ctx, x, y);
            Gfx.rotate(ctx, t * 40 * (rand(i, 7) - 0.5f) + i * 20);
            ctx.fill((int) (-s / 2), (int) (-s / 2), (int) Math.ceil(s / 2), (int) Math.ceil(s / 2),
                    Theme.withAlpha(color, alpha * fade * (0.35f + 0.5f * rand(i, 8))));
            Gfx.pop(ctx);
        }

        // ---- the sun rises over the horizon (clipped at its waterline), with a bloom behind it
        int horizon = (int) (cy + size / 2f);
        float rise = (1 - intro) * size * 1.05f;
        ctx.enableScissor(0, 0, w, horizon + 1);
        float[] bloom = {1.55f, 1.3f, 1.12f};
        float[] bloomA = {0.05f, 0.08f, 0.13f};
        for (int i = 0; i < bloom.length; i++) {
            drawLogo(ctx, cx, cy + rise, size * sunScale * (bloom[i] + 0.04f * (float) Math.sin(t * 2.2f + i)),
                    alpha * bloomA[i] * intro);
        }
        drawLogo(ctx, cx, cy + rise, size * sunScale, alpha);
        ctx.disableScissor();
        // the horizon line: a glowing streak that widens as the sun comes up
        int half = (int) (w * 0.42f * easeOutCubic(phase(t, 0.0f, 1.3f)));
        fillHorizontalFade(ctx, (int) cx - half, horizon, (int) cx + half, horizon + 1, Theme.withAlpha(0xFFE066, alpha * 0.9f));

        // ---- sparks orbiting the sun, each with a fading trail
        float orbit = alpha * easeOutCubic(phase(t, 0.8f, 0.8f));
        if (orbit > 0) {
            for (int i = 0; i < 3; i++) {
                for (int k = 0; k < 10; k++) {
                    double a = t * 1.6f + i * (Math.PI * 2 / 3) - k * 0.07;
                    float ox = sunX + (float) Math.cos(a) * size * 0.95f;
                    float oy = sunY + (float) Math.sin(a) * size * 0.32f;
                    float s = 2.4f - k * 0.2f;
                    Gfx.push(ctx);
                    Gfx.translate(ctx, ox, oy);
                    ctx.fill((int) (-s / 2), (int) (-s / 2), (int) Math.ceil(s / 2), (int) Math.ceil(s / 2),
                            Theme.withAlpha(k == 0 ? 0xFFF3C4 : 0xFFC400, orbit * (1 - k / 10f) * 0.9f));
                    Gfx.pop(ctx);
                }
            }
        }

        // ---- progress bar with a moving shimmer and a glowing head
        int bw = Math.min(240, w - 60), bx = w / 2 - bw / 2, by = horizon + 46;
        float barIn = easeOutCubic(phase(t, 0.5f, 0.6f)) * alpha;
        ctx.fill(bx, by, bx + bw, by + 3, Theme.withAlpha(0x2A2410, barIn));
        int fillW = (int) (bw * shown);
        if (fillW > 0) {
            ctx.fillGradient(bx, by, bx + fillW, by + 3, Theme.withAlpha(Theme.YELLOW_LIGHT, barIn), Theme.withAlpha(Theme.YELLOW_DARK, barIn));
            int band = 36, sx = bx + (int) ((t * 140) % (fillW + band)) - band;
            int s0 = Math.max(bx, sx), s1 = Math.min(bx + fillW, sx + band);
            if (s1 > s0) fillHorizontalFade(ctx, s0, by, s1, by + 3, Theme.withAlpha(0xFFFFFF, barIn * 0.55f));
            int head = bx + fillW;
            ctx.fill(head - 2, by - 2, head + 2, by + 5, Theme.withAlpha(0xFFF3C4, barIn * (0.7f + 0.3f * (float) Math.sin(t * 8))));
            ctx.fill(head - 4, by - 1, head + 4, by + 4, Theme.withAlpha(0xFFC400, barIn * 0.25f));
        }

        // ---- top and bottom vignette
        ctx.fillGradient(0, 0, w, h / 6, Theme.withAlpha(0x000000, alpha * 0.6f), Theme.withAlpha(0x000000, 0));
        ctx.fillGradient(0, h - h / 6, w, h, Theme.withAlpha(0x000000, 0), Theme.withAlpha(0x000000, alpha * 0.5f));

        // the first boot draws before fonts exist: shapes and the logo only
        if (!textReady) { Gfx.pop(ctx); return; }
        Font font = mc.font;

        // ---- title, letter by letter
        String title = RClient.NAME.toUpperCase();
        float scale = 2f;
        float x = cx - font.width(title) * scale / 2f;
        int ty = horizon + 12;
        for (int i = 0; i < title.length(); i++) {
            String ch = String.valueOf(title.charAt(i));
            float p = easeOutBack(phase(t, 0.55f + i * 0.045f, 0.45f));
            float a = clamp01(phase(t, 0.55f + i * 0.045f, 0.3f)) * alpha;
            if (a > 0.01f) {
                Gfx.push(ctx);
                Gfx.translate(ctx, x, ty + (1 - p) * 10);
                Gfx.scale(ctx, scale);
                ctx.drawString(font, ch, 0, 0, Theme.withAlpha(Theme.wave(i * 90L), a), true);
                Gfx.pop(ctx);
            }
            x += font.width(ch) * scale;
        }

        // ---- percent, and a tip that fades between messages
        String pct = (int) (shown * 100) + "%";
        ctx.drawString(font, pct, w / 2 - font.width(pct) / 2, by + 9, Theme.withAlpha(Theme.TEXT, barIn), false);
        float tipClock = Math.max(0, t - 1.2f) / TIP_SECONDS;
        String tip = TIPS[(int) tipClock % TIPS.length];
        float inTip = tipClock % 1f;
        float tipA = Math.min(1, Math.min(inTip, 1 - inTip) * 6) * clamp01((t - 1.2f) * 2) * alpha;
        if (tipA > 0.02f) {
            ctx.drawString(font, tip, w / 2 - font.width(tip) / 2, by + 24 + (int) ((1 - Math.min(1, inTip * 6)) * 4),
                    Theme.withAlpha(Theme.TEXT_DIM, tipA), false);
        }

        // ---- player card in the top-left corner, sliding in from the left
        float card = easeOutCubic(phase(t, 0.9f, 0.6f));
        if (card > 0) {
            String name = Branding.playerName();
            int hs = 24, cw = hs + 16 + Math.max(font.width(name), font.width("v" + RClient.VERSION)) + 8;
            Gfx.push(ctx);
            Gfx.translate(ctx, (card - 1) * (cw + 12), 0);
            int top = 8;
            ctx.fill(8, top, 8 + cw, top + hs + 8, Theme.withAlpha(0x000000, alpha * 0.55f * card));
            ctx.fill(8, top, 10, top + hs + 8, Theme.withAlpha(Theme.YELLOW, alpha * card));
            if (alpha > 0.95f && card > 0.95f) Branding.drawHead(ctx, 14, top + 4, hs);
            ctx.drawString(font, name, 14 + hs + 6, top + 6, Theme.withAlpha(Theme.YELLOW, alpha * card), true);
            ctx.drawString(font, "v" + RClient.VERSION, 14 + hs + 6, top + 17, Theme.withAlpha(Theme.TEXT_DIM, alpha * card), false);
            Gfx.pop(ctx);
        }
        Gfx.pop(ctx);
    }

    /** The Solar sun, `size` wide, centred on (x, y). */
    private static void drawLogo(GuiGraphics ctx, float x, float y, float size, float alpha) {
        if (alpha <= 0.003f || size <= 0) return;
        Gfx.push(ctx);
        Gfx.translate(ctx, x, y);
        Gfx.scale(ctx, size / 512f);
        Gfx.blit(ctx, LOGO, -256, -256, 0, 0, 512, 512, 512, 512, 512, 512, Theme.withAlpha(0xFFFFFF, alpha));
        Gfx.pop(ctx);
    }

    /** A strip that fades in from the left and out to the right (a highlight), in `argb`. */
    private static void fillHorizontalFade(GuiGraphics ctx, int x0, int y0, int x1, int y1, int argb) {
        int mid = (x0 + x1) / 2, steps = Math.max(1, (x1 - x0) / 2);
        int a = argb >>> 24, rgb = argb & 0xFFFFFF;
        for (int i = 0; i < steps; i++) {
            int sx = x0 + (x1 - x0) * i / steps, ex = x0 + (x1 - x0) * (i + 1) / steps;
            float c = (sx + ex) / 2f;
            float k = 1 - Math.abs(c - mid) / Math.max(1f, (x1 - x0) / 2f);
            ctx.fill(sx, y0, ex, y1, ((int) (a * k)) << 24 | rgb);
        }
    }
}
