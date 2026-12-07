package dev.rclient.mods;

/**
 * One-click video settings. Each preset only sets vanilla Minecraft options once, when you click it; nothing is locked,
 * so every option can be changed by hand afterwards. Values here are plain data (no Minecraft classes), applied by
 * {@code dev.rclient.mods.impl.PerformancePresets}.
 *
 * @param fancy        "Fancy" graphics (leaves and weather in fancy mode) instead of "Fast"
 * @param clouds       "OFF", "FAST" or "FANCY" (vanilla CloudStatus names)
 * @param particles    "ALL", "DECREASED" or "MINIMAL" (vanilla ParticleStatus names)
 * @param entityDistance entity render distance scale, 0.5 to 5.0 (vanilla's 50%..500%)
 */
public record PerformancePreset(String name, int renderDistance, int simulationDistance, boolean fancy, String clouds,
                                String particles, boolean entityShadows, boolean smoothLighting, int biomeBlend,
                                double entityDistance, int weatherRadius, int cloudRange) {

    public static final PerformancePreset MAX_FPS =
            new PerformancePreset("Max FPS", 6, 5, false, "OFF", "MINIMAL", false, false, 0, 0.5, 3, 2);
    public static final PerformancePreset BALANCED =
            new PerformancePreset("Balanced", 10, 8, false, "FAST", "DECREASED", false, true, 1, 1.0, 5, 8);
    public static final PerformancePreset QUALITY =
            new PerformancePreset("Quality", 16, 12, true, "FANCY", "ALL", true, true, 2, 1.5, 10, 16);

    public static final java.util.List<PerformancePreset> ALL = java.util.List.of(MAX_FPS, BALANCED, QUALITY);

    /** A value fitted into an option's range (vanilla resets an out-of-range value to the default instead). */
    public static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    /** Short summary for the button description. */
    public String summary() {
        return renderDistance + " chunks, " + (fancy ? "fancy" : "fast") + " graphics, clouds " + clouds.toLowerCase(java.util.Locale.ROOT)
                + ", particles " + particles.toLowerCase(java.util.Locale.ROOT);
    }
}
