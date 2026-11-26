package dev.rclient.util;

/** Rclient palette: yellow to black. */
public final class Theme {
    public static final int YELLOW = 0xFFFFC400;
    public static final int YELLOW_LIGHT = 0xFFFFE066;
    public static final int YELLOW_DARK = 0xFFB38600;
    public static final int BLACK = 0xFF0A0A0A;
    public static final int PANEL = 0xF0121212;
    public static final int PANEL_LIGHT = 0xF01C1C1C;
    public static final int TEXT = 0xFFF2F2F2;
    public static final int TEXT_DIM = 0xFF9A9A9A;

    private Theme() {}

    public static int withAlpha(int color, float alpha) {
        int a = Math.max(0, Math.min(255, (int) (alpha * 255)));
        return (a << 24) | (color & 0xFFFFFF);
    }

    /** Animated yellow gradient color, offset lets list rows shimmer. */
    public static int wave(long offset) {
        double t = (System.currentTimeMillis() + offset) / 900.0;
        float f = (float) (Math.sin(t) * 0.5 + 0.5);
        return lerp(YELLOW, YELLOW_LIGHT, f);
    }

    public static int lerp(int a, int b, float f) {
        int aa = a >>> 24, ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int ba = b >>> 24, br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return ((int) (aa + (ba - aa) * f) << 24) | ((int) (ar + (br - ar) * f) << 16)
                | ((int) (ag + (bg - ag) * f) << 8) | (int) (ab + (bb - ab) * f);
    }
}
