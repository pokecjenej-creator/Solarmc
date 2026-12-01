package dev.rclient.mods;

/** The Zoom mod's numbers (plain math, unit-tested). */
public final class ZoomMath {
    /** Total zoom the scroll wheel may reach. */
    public static final float MIN = 1.25f, MAX = 30f;
    /** One wheel notch zooms in or out by this factor. */
    public static final float STEP = 1.25f;
    /** Smooth zoom speed: higher is faster (about 95% of the way in 0.15 s). */
    private static final float SPEED = 20f;

    private ZoomMath() {}

    /** New scroll multiplier after a wheel move (up = zoom in), keeping level * multiplier within MIN..MAX. */
    public static float scroll(float level, float mul, double wheel) {
        if (wheel == 0 || level <= 0) return mul;
        float next = wheel > 0 ? mul * STEP : mul / STEP;
        float total = Math.max(MIN, Math.min(MAX, level * next));
        return total / level;
    }

    /** Moves {@code current} towards {@code target} for a frame of {@code dt} seconds (frame-rate independent). */
    public static float approach(float current, float target, float dt) {
        if (dt <= 0) return current;
        float k = 1f - (float) Math.exp(-SPEED * Math.min(dt, 0.5f));
        float next = current + (target - current) * k;
        return Math.abs(target - next) < 0.001f ? target : next;
    }
}
