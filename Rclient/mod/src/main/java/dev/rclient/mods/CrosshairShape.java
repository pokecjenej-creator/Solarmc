package dev.rclient.mods;

import java.util.ArrayList;
import java.util.List;

/** Crosshair geometry: rectangles {x0, y0, x1, y1} (end exclusive) around the centre pixel 0,0. */
public final class CrosshairShape {
    public enum Style { PLUS_GAP, CROSS, DOT, CIRCLE, T, SQUARE }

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
        }
        if (centreDot && style != Style.DOT && style != Style.CROSS) r.add(new int[] {-h, -h, -h + t, -h + t});
        return r;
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
