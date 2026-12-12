package dev.rclient.gui;

import dev.rclient.mods.SolarMods;
import dev.rclient.solar.Winter;
import dev.rclient.util.Theme;
import net.minecraft.client.gui.GuiGraphics;

/**
 * The Christmas look of the Solar menus (switch "Winter look" in SolarConfig settings): snow falling over the menu
 * and loading screen backgrounds and a Santa hat on the Solar logo. Only from 1 December to 6 January; after that it
 * is off by itself, whatever the switch says. Pure drawing with fills, so it works the same on every version.
 */
public final class WinterLook {
    private WinterLook() {}

    private static final int FLAKES = 120;
    private static long checkedAt;
    private static boolean season;

    /** True while the winter look should be drawn. */
    public static boolean on() {
        long now = System.currentTimeMillis();
        if (now - checkedAt > 60_000) {
            season = Winter.season();
            checkedAt = now;
        }
        return season && SolarMods.GLOBAL.winterLook.get();
    }

    /** Snow drifting down and swaying; deterministic per flake, so it looks the same frame to frame. */
    public static void snow(GuiGraphics ctx, int w, int h, long now) {
        double secs = now / 1000.0; // a float can't hold epoch seconds finely: the snow stood still
        for (int i = 0; i < FLAKES; i++) {
            long seed = i * 0x9E3779B97F4A7C15L + 0x51EDL;
            float r = frac(seed >>> 7);
            int size = r > 0.9f ? 3 : r > 0.6f ? 2 : 1;
            float speed = (10f + 22f * frac(seed >>> 27)) * (0.7f + 0.25f * size);
            float sway = 3f + 9f * frac(seed >>> 35);
            float y = (float) ((frac(seed >>> 13) * (h + 20) + secs * speed) % (h + 20)) - 10;
            float x = frac(seed) * w + (float) Math.sin(secs * (0.5f + frac(seed >>> 41)) + i) * sway;
            int ix = Math.round(x), iy = Math.round(y);
            int color = Theme.withAlpha(0xF4F8FF, 0.45f + 0.15f * size);
            if (size == 3) {
                ctx.fill(ix - 1, iy, ix + 2, iy + 1, color);
                ctx.fill(ix, iy - 1, ix + 1, iy + 2, color);
            } else {
                ctx.fill(ix, iy, ix + size, iy + size, color);
            }
        }
    }

    // 16 x 13 pixel Santa hat: R red, r dark red, W white fur, w fur shadow
    private static final String[] HAT = {
            "............WW..",
            "...........WWWW.",
            "..........rWWww.",
            ".........rRRWw..",
            "........rRRRR...",
            ".......rRRRRR...",
            "......rRRRRRR...",
            ".....rRRRRRRRR..",
            "....rRRRRRRRRR..",
            "...rRRRRRRRRRRR.",
            ".WWWWWWWWWWWWWW.",
            "WWwWWWWwWWWWwWWW",
            ".wwwwwwwwwwwwww.",
    };

    /** Height of the hat drawn {@code width} pixels wide. */
    public static int hatHeight(int width) {
        return Math.round(width * HAT.length / 16f);
    }

    /** A Santa hat whose top-left corner is (x, y), {@code width} pixels wide; alpha 0-1. */
    public static void santaHat(GuiGraphics ctx, int x, int y, int width, float alpha) {
        float cell = width / 16f;
        for (int row = 0; row < HAT.length; row++) {
            String line = HAT[row];
            int y0 = y + Math.round(row * cell), y1 = y + Math.round((row + 1) * cell);
            for (int col = 0; col < 16; col++) {
                int rgb = switch (line.charAt(col)) {
                    case 'R' -> 0xD8242E;
                    case 'r' -> 0x9A1420;
                    case 'W' -> 0xF6F8FC;
                    case 'w' -> 0xC8D0DC;
                    default -> -1;
                };
                if (rgb < 0) continue;
                ctx.fill(x + Math.round(col * cell), y0, x + Math.round((col + 1) * cell), y1, Theme.withAlpha(rgb, alpha));
            }
        }
    }

    /** The hat on a square logo drawn at (lx, ly) with this size: tilted onto its top, band over the upper edge. */
    public static void hatOnLogo(GuiGraphics ctx, int lx, int ly, int size, float alpha) {
        // the Solar logo's sun starts about a third down its square: the fur band sits on the top rays
        int hw = Math.round(size * 0.72f);
        santaHat(ctx, lx + Math.round(size * 0.16f), ly - hatHeight(hw) + Math.round(size * 0.40f), hw, alpha);
    }

    private static float frac(long v) {
        return ((v ^ (v >>> 31)) & 0xFFFF) / 65535f;
    }
}
