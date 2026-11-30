package dev.rclient.mods;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Text formatting for the HUD mods (no Minecraft classes, unit-tested). Yaw is Minecraft's: 0 = south, 90 = west. */
public final class HudFormat {
    private static final String[] COMPASS = {"South", "South West", "West", "North West", "North", "North East", "East", "South East"};
    private static final String[] COMPASS_SHORT = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
    private static final String[] AXIS = {"+Z", "-X", "-Z", "+X"};
    private static final DateTimeFormatter H12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter H24 = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);

    private HudFormat() {}

    public static String compass(float yaw) { return COMPASS[Math.floorMod(Math.round(yaw / 45f), 8)]; }

    public static String compassShort(float yaw) { return COMPASS_SHORT[Math.floorMod(Math.round(yaw / 45f), 8)]; }

    /** The axis the player is looking along, like F3's "Towards negative Z". */
    public static String axis(float yaw) { return AXIS[Math.floorMod(Math.round(yaw / 90f), 4)]; }

    public static int degrees(float yaw) { return Math.floorMod(Math.round(yaw), 360); }

    /** "x / y / z": block coordinates (rounded down, like F3) with 0 decimals, otherwise exact. */
    public static String coords(double x, double y, double z, int decimals) {
        if (decimals <= 0) return (int) Math.floor(x) + " / " + (int) Math.floor(y) + " / " + (int) Math.floor(z);
        String f = "%." + decimals + "f";
        return String.format(Locale.ROOT, f + " / " + f + " / " + f, x, y, z);
    }

    public static String memory(long used, long max) {
        long pct = max <= 0 ? 0 : used * 100 / max;
        return "Mem: " + (used >> 20) + "/" + (max >> 20) + " MB (" + pct + "%)";
    }

    public static String clock(LocalTime t, boolean twelveHour) { return (twelveHour ? H12 : H24).format(t); }
}
