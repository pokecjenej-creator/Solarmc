package dev.rclient.gui.solar;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A mod from outside Solar (the Polyfrost mods OneConfig ships) shown in Solar Settings like a Solar mod: a card with
 * its Enabled switch, and its options in the same panel. Plain Java, so the panel never touches OneConfig's classes;
 * dev.rclient.oneconfig.OneConfigMods builds these from OneConfig's config trees.
 *
 * @param enabled  the mod's own on/off option shown on its card, or null when it has none
 * @param more     opens the mod's page in OneConfig for options the panel cannot show (key binds, text), or null
 */
public record ExternalMod(String id, String name, Option enabled, List<Option> options, Runnable save, Runnable more) {

    public enum Kind { TOGGLE, SLIDER, CYCLE, COLOR, BUTTON }

    /**
     * One option. {@code get}/{@code set} read and write the value: a Boolean for TOGGLE, a Double for SLIDER, the
     * choice's index for CYCLE (names in {@code choices}), the ARGB colour for COLOR; BUTTON runs {@code press}.
     */
    public record Option(Kind kind, String label, String section, Supplier<Object> get, Consumer<Object> set,
                         double min, double max, double step, boolean whole, List<String> choices, Runnable press,
                         BooleanSupplier shown) {
        public boolean on() { return Boolean.TRUE.equals(get.get()); }
        public double number() { return get.get() instanceof Number n ? n.doubleValue() : min; }
        public int index() { return get.get() instanceof Number n ? n.intValue() : 0; }
        public int argb() { return get.get() instanceof Number n ? n.intValue() : 0xFFFFFFFF; }
    }

    /**
     * Which control the panel uses for an option, from OneConfig's visualizer (its simple class name, e.g.
     * "SwitchVisualizer") or, without one, from the value's type. Null: the panel can't show it (key binds, text, info,
     * lists, a number without a range, an index dropdown without option names).
     */
    public static Kind kindOf(String visualizer, Class<?> type, boolean hasOptions, boolean hasBounds) {
        boolean bool = type == Boolean.class || type == boolean.class;
        boolean number = Number.class.isAssignableFrom(type) || (type.isPrimitive() && type != boolean.class && type != void.class);
        boolean choice = type.isEnum() || (number && hasOptions);
        if (visualizer == null) {
            if (bool) return Kind.TOGGLE;
            if (choice) return Kind.CYCLE;
            if (number && hasBounds) return Kind.SLIDER;
            return null;
        }
        return switch (visualizer) {
            case "SwitchVisualizer", "CheckboxVisualizer" -> bool ? Kind.TOGGLE : null;
            case "SliderVisualizer", "InheritableSliderVisualizer", "NumberVisualizer" -> number && hasBounds ? Kind.SLIDER : null;
            case "DropdownVisualizer", "RadioVisualizer" -> choice ? Kind.CYCLE : null;
            case "ColorVisualizer" -> Kind.COLOR;
            case "ButtonVisualizer" -> Kind.BUTTON;
            default -> null;
        };
    }

    /**
     * The card name for a OneConfig config title: OneConfig's own preferences read "General" (players never see the
     * name OneConfig), and its theme picker is left out (null) because Solar sets the look (Rconfig).
     */
    public static String cardName(String title) {
        if ("Themes".equalsIgnoreCase(title) || "Theme".equalsIgnoreCase(title)) return null;
        if (title.contains("OneConfig")) return "OneConfig".equals(title) ? "General" : title.replace("OneConfig", "Solar");
        return title;
    }

    /** The choice after {@code index} (the first after the last, or after an index that is out of range). */
    public static int nextIndex(int index, int count) {
        if (count <= 0) return 0;
        return index < 0 || index >= count - 1 ? 0 : index + 1;
    }
}
