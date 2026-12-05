package dev.rclient.oneconfig;

import dev.rclient.RClient;
import dev.rclient.mods.Category;
import dev.rclient.mods.SolarMod;

import java.util.List;

/**
 * The built-in Solar mods as cards in SolarConfig (OneConfig's mod list), one card per mod with its on/off switch and
 * options. Plain helpers here; the OneConfig side is {@link SolarModCard}, loaded only when OneConfig is installed.
 */
public final class SolarConfigCards {
    private SolarConfigCards() {}

    private static boolean registered;

    /** OneConfig config id of a Solar mod's card ("_global" is the Solar HUD card). */
    public static String configId(String modId) {
        return "solar_" + ("_global".equals(modId) ? "hud" : modId);
    }

    /** Name of the OneConfig category (Config.Category) a Solar mod's card goes in. */
    public static String category(Category c) {
        return switch (c) {
            case HUD -> "HUD";
            case PVP -> "COMBAT";
            case MECHANIC -> "QOL";
        };
    }

    /** Card title: "Solar Coordinates", so Solar's cards stand apart from other mods' (e.g. EvergreenHUD's). */
    public static String title(String name) {
        return name.startsWith("Solar ") ? name : "Solar " + name;
    }

    /** Dropdown label of a choice: "PLUS_GAP" -> "Plus gap"; enums with their own toString keep it. */
    public static String label(Object e) {
        String s = String.valueOf(e);
        if (e instanceof Enum<?> en && !s.equals(en.name())) return s;
        s = s.toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** A slider value as a whole number inside min..max (NaN becomes min). */
    public static int toInt(float v, int min, int max) {
        if (Float.isNaN(v)) return min;
        return Math.max(min, Math.min(max, Math.round(v)));
    }

    private static Object lastScreen;

    /** Shows the mods' current values on their cards. Does nothing without OneConfig; never throws. */
    public static void refresh() {
        if (!registered) return;
        try {
            SolarModCard.refreshAll();
        } catch (Throwable t) {
            RClient.LOG.warn("Couldn't update the Solar cards in SolarConfig: {}", t.toString());
        }
    }

    /** Called every client tick: when SolarConfig opens, its Solar cards are brought up to date. */
    public static void tick(Object screen) {
        if (screen == lastScreen) return;
        lastScreen = screen;
        if (screen != null && screen.getClass().getName().startsWith("org.polyfrost.")) refresh();
    }

    /** Adds every Solar mod as a SolarConfig card. Does nothing without OneConfig; never throws. */
    public static void register(List<? extends SolarMod> mods) {
        if (registered || !Rconfig.present()) return;
        registered = true;
        for (SolarMod m : mods) {
            try {
                SolarModCard.create(m);
            } catch (Throwable t) {
                RClient.LOG.warn("Couldn't add {} to SolarConfig: {}", m.name, t.toString());
            }
        }
    }
}
