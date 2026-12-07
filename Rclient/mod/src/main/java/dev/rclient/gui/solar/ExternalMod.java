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
 */
public record ExternalMod(String id, String name, Option enabled, List<Option> options, Runnable save) {

    /**
     * TOGGLE Boolean, SLIDER Double, CYCLE index, COLOR ARGB, BUTTON runs press; KEYBIND: get = key name, set = GLFW key
     * code (-1 unbinds); TEXT: String; NUMBER: Double without a range (typed in); RANGE: double[]{from, to};
     * LIST: the entries joined by ", " (set the same way); INFO: a note, get = its text.
     */
    public enum Kind { TOGGLE, SLIDER, CYCLE, COLOR, BUTTON, KEYBIND, TEXT, NUMBER, RANGE, LIST, INFO }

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
        boolean text = type == String.class || CharSequence.class.isAssignableFrom(type);
        boolean range = type == float[].class || type == double[].class || type == int[].class;
        boolean list = java.util.Collection.class.isAssignableFrom(type);
        if (visualizer == null) {
            // OneConfig shows no control for these either; only plain values it would still save are offered
            if (bool) return Kind.TOGGLE;
            if (choice) return Kind.CYCLE;
            if (number && hasBounds) return Kind.SLIDER;
            return null;
        }
        return switch (visualizer) {
            case "SwitchVisualizer", "CheckboxVisualizer" -> bool ? Kind.TOGGLE : null;
            case "SliderVisualizer", "InheritableSliderVisualizer" -> number && hasBounds ? Kind.SLIDER : null;
            case "NumberVisualizer" -> !number ? null : hasBounds ? Kind.SLIDER : Kind.NUMBER;
            case "DropdownVisualizer", "RadioVisualizer" -> choice ? Kind.CYCLE : null;
            case "ColorVisualizer" -> Kind.COLOR;
            case "ButtonVisualizer" -> Kind.BUTTON;
            case "KeybindVisualizer" -> Kind.KEYBIND;
            case "TextVisualizer", "StringListVisualizer" -> text ? Kind.TEXT : list ? Kind.LIST : null;
            case "InfoVisualizer" -> Kind.INFO;
            case "RangeSliderVisualizer" -> range && hasBounds ? Kind.RANGE : null;
            case "ItemListVisualizer" -> list ? Kind.LIST : null;
            // a mod's own visualizer (PolyHitbox's entity cards, ...): the value's type decides
            default -> bool ? Kind.TOGGLE : choice ? Kind.CYCLE : number && hasBounds ? Kind.SLIDER : number ? Kind.NUMBER
                    : text ? Kind.TEXT : range && hasBounds ? Kind.RANGE : list ? Kind.LIST : null;
        };
    }

    /**
     * One card per mod: OneConfig 1.11 also mirrors YACL and Cloth mods, so a mod can come from both lists. A mod read
     * straight from its own config (an add-on with real options) wins over OneConfig's copy; an add-on that only opens
     * its own screen loses to OneConfig's options. Sorted by name.
     */
    public static List<ExternalMod> merge(List<ExternalMod> oneConfig, List<ExternalMod> addons) {
        java.util.Map<String, ExternalMod> byName = new java.util.LinkedHashMap<>();
        for (ExternalMod m : oneConfig) byName.putIfAbsent(m.name().toLowerCase(java.util.Locale.ROOT), m);
        for (ExternalMod m : addons) {
            String key = m.name().toLowerCase(java.util.Locale.ROOT);
            if (!byName.containsKey(key) || !m.onlyOpensOwnScreen()) byName.put(key, m);
        }
        List<ExternalMod> out = new java.util.ArrayList<>(byName.values());
        out.sort(java.util.Comparator.comparing(m -> m.name().toLowerCase(java.util.Locale.ROOT)));
        return out;
    }

    /** True for an add-on whose settings Solar can't read: its only control opens the mod's own screen. */
    public boolean onlyOpensOwnScreen() {
        return options.stream().noneMatch(o -> o.kind() != Kind.INFO && o.kind() != Kind.BUTTON)
                && options.stream().filter(o -> o.kind() == Kind.BUTTON).count() == 1 && enabled == null;
    }

    /**
     * The heading an option goes under: its category, and the group (sub-tree) it sits in when that says more
     * ("Hitboxes - Player"), so options with the same name in different groups can be told apart.
     */
    public static String section(String category, String group) {
        String c = category == null ? "" : category.trim(), g = group == null ? "" : group.trim();
        if (g.isEmpty() || g.equalsIgnoreCase(c)) return c;
        if (c.isEmpty()) return g;
        return c + " - " + g;
    }

    /** An option id shown when the mod gives no title: "messagesToBlock_receiving" -> "Messages to block receiving". */
    public static String humanize(String id) {
        if (id == null || id.isBlank()) return "";
        String s = id.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replace('_', ' ').replace('-', ' ').replaceAll("\\s+", " ").trim();
        s = s.toLowerCase(java.util.Locale.ROOT);
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Orange of the "risky" tag and warning on mods some servers forbid. */
    public static final int WARNING_COLOR = 0xFFFF8A3D;

    /**
     * A warning for a mod some servers don't allow (Freelook: looking around without turning), or null. Solar keeps
     * such mods' settings but says so on their card and page.
     */
    public static String warning(String name) {
        if (name == null) return null;
        String n = name.toLowerCase(java.util.Locale.ROOT).replace(" ", "");
        if (n.equals("freelook") || n.startsWith("freelook(")) {
            return "Disputed mod: some servers (e.g. Hypixel) don't allow Freelook. Use it at your own risk.";
        }
        return null;
    }

    /** "a, b , ,c" as its entries ["a", "b", "c"]. */
    public static List<String> splitList(String s) {
        if (s == null) return List.of();
        return java.util.Arrays.stream(s.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList();
    }

    /** A typed number, or null when it isn't one ("1,5" reads as 1.5). */
    public static Double parseNumber(String s) {
        if (s == null) return null;
        try {
            double d = Double.parseDouble(s.trim().replace(',', '.'));
            return Double.isFinite(d) ? d : null;
        } catch (NumberFormatException e) {
            return null;
        }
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
