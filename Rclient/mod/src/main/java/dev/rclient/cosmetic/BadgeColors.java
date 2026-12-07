package dev.rclient.cosmetic;

import java.util.Locale;

/**
 * Colour of the Solar badge before a player's name, by the role the server sends in lookup's "badges" (servers from
 * 1.0.39): staff purple, content creator pink, beta tester red, Solar+ blue, everyone else grey.
 */
public final class BadgeColors {
    private BadgeColors() {}

    public static final int GREY = 0x9A9A9A;

    public static int rgb(String badge) {
        if (badge == null) return GREY;
        return switch (badge.trim().toLowerCase(Locale.ROOT)) {
            case "staff" -> 0xB03CE0;
            case "creator" -> 0xE83CE0;
            case "beta" -> 0xFF3A1A;
            case "plus" -> 0x00E5FF;
            default -> GREY;
        };
    }
}
