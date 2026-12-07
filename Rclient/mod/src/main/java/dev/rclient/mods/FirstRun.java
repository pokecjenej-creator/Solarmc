package dev.rclient.mods;

import java.util.List;
import java.util.function.Predicate;

/** Defaults applied only when solar-mods.json doesn't exist yet. */
public final class FirstRun {
    private FirstRun() {}

    /** Other zoom mods: with one installed, Solar's Zoom starts off and its key starts unbound. */
    public static final List<String> ZOOM_MODS = List.of("zoomify", "ok_zoomer", "logical_zoom", "wi_zoom");
    /** Other toggle sprint mods: with one installed, Solar's Toggle Sprint starts off. */
    public static final List<String> SPRINT_MODS = List.of("polysprint", "togglesprint", "toggle-sprint");
    /** Other chat mods (timestamps, stacking): with one installed, Solar's Chat starts off. */
    public static final List<String> CHAT_MODS = List.of("chatpatches", "chatting");
    /** Solar HUD widgets that EvergreenHUD also has: with EvergreenHUD installed they start off, so nothing shows twice. */
    public static final List<String> EVERGREEN_DUPLICATES = List.of("coordinates", "fps", "cps", "ping", "clock",
            "direction", "memory", "keystrokes", "armorstatus", "potioneffects");

    /** With PolyCrosshair installed, Solar's Crosshair starts off so two crosshairs never draw. */
    public static void apply(List<? extends SolarMod> mods, boolean polyCrosshairLoaded) {
        apply(mods, id -> polyCrosshairLoaded && id.equals("polycrosshair"));
    }

    /** {@code loaded}: is the mod with this id installed? Mods that would clash with another installed mod start off. */
    public static void apply(List<? extends SolarMod> mods, Predicate<String> loaded) {
        for (SolarMod m : mods) {
            boolean clash = switch (m.id) {
                case "crosshair" -> loaded.test("polycrosshair");
                case "zoom" -> anyLoaded(ZOOM_MODS, loaded);
                case "togglesprint" -> anyLoaded(SPRINT_MODS, loaded);
                case "chat" -> anyLoaded(CHAT_MODS, loaded);
                default -> EVERGREEN_DUPLICATES.contains(m.id) && loaded.test("evergreenhud");
            };
            if (clash) m.setEnabled(false);
        }
    }

    public static boolean anyLoaded(List<String> ids, Predicate<String> loaded) {
        return ids.stream().anyMatch(loaded);
    }
}
