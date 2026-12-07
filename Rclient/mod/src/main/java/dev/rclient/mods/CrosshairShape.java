package dev.rclient.mods;

import java.util.ArrayList;
import java.util.List;

/** Crosshair geometry: rectangles {x0, y0, x1, y1} (end exclusive) around the centre pixel 0,0. */
public final class CrosshairShape {
    public enum Style { PLUS_GAP, CROSS, DOT, CIRCLE, T, SQUARE, X, ARROW }

    private CrosshairShape() {}

    public static List<int[]> rects(Style style, int size, int gap, int thickness, boolean centreDot) {
        int t = Math.max(1, thickness), h = t / 2, s = Math.max(1, size);
        List<int[]> r = new ArrayList<>();
        switch (style) {
            case CROSS -> {
                r.add(new int[] {-s, -h, s + 1, -h + t});
                r.add(new int[] {-h, -s, -h + t, s + 1});
            }
            case PLUS_GAP, T -> {
                r.add(new int[] {gap + 1, -h, gap + s + 1, -h + t});      // right
                r.add(new int[] {-gap - s, -h, -gap, -h + t});            // left
                r.add(new int[] {-h, gap + 1, -h + t, gap + s + 1});      // down
                if (style == Style.PLUS_GAP) r.add(new int[] {-h, -gap - s, -h + t, -gap}); // up
            }
            case DOT -> {
                int a = -s / 2;
                r.add(new int[] {a, a, a + s, a + s});
            }
            case SQUARE -> {
                r.add(new int[] {-s, -s, s + 1, -s + t});
                r.add(new int[] {-s, s + 1 - t, s + 1, s + 1});
                r.add(new int[] {-s, -s, -s + t, s + 1});
                r.add(new int[] {s + 1 - t, -s, s + 1, s + 1});
            }
            case CIRCLE -> ring(r, s, t);
            case X -> {
                for (int d = gap + 1; d <= gap + s; d++) {
                    r.add(new int[] {d - h, d - h, d - h + t, d - h + t});
                    r.add(new int[] {-d - h, d - h, -d - h + t, d - h + t});
                    r.add(new int[] {d - h, -d - h, d - h + t, -d - h + t});
                    r.add(new int[] {-d - h, -d - h, -d - h + t, -d - h + t});
                }
            }
            case ARROW -> { // a "^" under the centre, its tip gap+1 pixels below
                for (int d = 0; d <= s; d++) {
                    int y = gap + 1 + d;
                    r.add(new int[] {d - h, y - h, d - h + t, y - h + t});
                    if (d > 0) r.add(new int[] {-d - h, y - h, -d - h + t, y - h + t});
                }
            }
        }
        if (centreDot && style != Style.DOT && style != Style.CROSS) r.add(new int[] {-h, -h, -h + t, -h + t});
        return r;
    }

    /** Colour modes of the crosshair. */
    public enum ColorMode {
        STATIC("Single color"), RAINBOW("Rainbow"), TARGET("Change on target");

        private final String label;
        ColorMode(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    /** A rainbow colour cycling every 3 seconds, keeping the alpha of {@code argb}. */
    public static int rainbow(long timeMs, int argb) {
        float hue = (timeMs % 3000L) / 3000f * 6f;
        int sector = (int) hue;
        float f = hue - sector;
        int up = Math.round(255 * f), down = Math.round(255 * (1 - f));
        int r, g, b;
        switch (sector) {
            case 0 -> { r = 255; g = up; b = 0; }
            case 1 -> { r = down; g = 255; b = 0; }
            case 2 -> { r = 0; g = 255; b = up; }
            case 3 -> { r = 0; g = down; b = 255; }
            case 4 -> { r = up; g = 0; b = 255; }
            default -> { r = 255; g = 0; b = down; }
        }
        return (argb & 0xFF000000) | r << 16 | g << 8 | b;
    }

    /** Ring of radius r and thickness t, one rectangle per run of pixels in a row. */
    private static void ring(List<int[]> out, int radius, int t) {
        double half = t / 2.0;
        for (int y = -radius - t; y <= radius + t; y++) {
            int runStart = Integer.MIN_VALUE;
            for (int x = -radius - t; x <= radius + t + 1; x++) {
                double d = Math.sqrt((double) x * x + (double) y * y);
                boolean in = x <= radius + t && Math.abs(d - radius) <= half;
                if (in && runStart == Integer.MIN_VALUE) runStart = x;
                if (!in && runStart != Integer.MIN_VALUE) {
                    out.add(new int[] {runStart, y, x, y + 1});
                    runStart = Integer.MIN_VALUE;
                }
            }
        }
    }
}
