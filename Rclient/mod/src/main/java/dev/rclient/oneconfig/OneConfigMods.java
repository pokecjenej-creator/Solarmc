package dev.rclient.oneconfig;

import dev.rclient.RClient;
import dev.rclient.gui.solar.ExternalMod;
import dev.rclient.gui.solar.ExternalMod.Kind;
import org.polyfrost.oneconfig.api.config.v1.ConfigManager;
import org.polyfrost.oneconfig.api.config.v1.Node;
import org.polyfrost.oneconfig.api.config.v1.Property;
import org.polyfrost.oneconfig.api.config.v1.Tree;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Polyfrost mods' settings (OneConfig's config trees) as {@link ExternalMod}s, so Solar Settings shows them next
 * to the Solar mods: one card per mod, its options as Solar controls. Changes go straight into OneConfig's tree and are
 * saved through OneConfig, so OneConfig's own menu shows the same values. Options the panel can't show (key binds,
 * text, lists) stay in OneConfig: the mod gets a "More in OneConfig" button for them.
 * Only call when {@link Rconfig#present()}: this class needs OneConfig's classes.
 */
public final class OneConfigMods {
    private OneConfigMods() {}

    /** Every OneConfig mod with at least one option the panel can show, by name. Never throws. */
    public static List<ExternalMod> list() {
        List<ExternalMod> out = new ArrayList<>();
        try {
            for (Tree tree : ConfigManager.active().trees()) {
                String id = tree.getID();
                if (id == null || id.startsWith("solar_")) continue; // Solar's own cards: already on the panel
                try {
                    ExternalMod m = mod(tree);
                    if (m != null) out.add(m);
                } catch (Throwable t) {
                    RClient.LOG.debug("Solar Settings skipped OneConfig mod {}", id, t);
                }
            }
        } catch (Throwable t) {
            RClient.LOG.warn("Solar Settings couldn't read OneConfig's mods", t);
        }
        out.sort(Comparator.comparing(m -> m.name().toLowerCase(Locale.ROOT)));
        return out;
    }

    private static ExternalMod mod(Tree tree) {
        if (Boolean.TRUE.equals(tree.getMetadata("hidden"))) return null;
        String id = tree.getID();
        String name = ExternalMod.cardName(text(tree.getTitle(), id.replaceFirst("\\.json$", "")));
        if (name == null) return null;
        Runnable save = () -> {
            try {
                ConfigManager.active().save(tree);
            } catch (Throwable t) {
                RClient.LOG.warn("Couldn't save OneConfig mod {}", id, t);
            }
        };
        List<ExternalMod.Option> options = new ArrayList<>();
        boolean[] leftOut = {false};
        ExternalMod.Option[] enabled = {null};
        collect(tree, "", options, leftOut, enabled, save);
        if (options.isEmpty() && enabled[0] == null) return null;
        Runnable more = leftOut[0] ? () -> openInOneConfig(id) : null;
        return new ExternalMod(id, name, enabled[0], options, save, more);
    }

    /** Walks a tree (and its groups, in OneConfig's order) adding an option per property the panel can show. */
    private static void collect(Tree tree, String group, List<ExternalMod.Option> out, boolean[] leftOut,
                                ExternalMod.Option[] enabled, Runnable save) {
        List<Node> nodes = new ArrayList<>(tree.map.values());
        nodes.sort(Comparator.comparingInt(n -> n.getMetadata("index") instanceof Number i ? i.intValue() : Integer.MAX_VALUE));
        for (Node node : nodes) {
            if (Boolean.TRUE.equals(node.getMetadata("hidden"))) continue;
            if (node instanceof Tree child) {
                collect(child, text(child.getTitle(), group), out, leftOut, enabled, save);
                continue;
            }
            if (!(node instanceof Property<?> p)) continue;
            ExternalMod.Option o = option(p, group, save);
            if (o == null) {
                // headers and notes (Void without a button) aren't settings; anything else is a real option left out
                if (p.type != Void.class && p.type != void.class) leftOut[0] = true;
                continue;
            }
            if (enabled[0] == null && o.kind() == Kind.TOGGLE && group.isEmpty() && "enabled".equalsIgnoreCase(p.getID())) {
                enabled[0] = o;
            } else {
                out.add(o);
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ExternalMod.Option option(Property<?> p, String group, Runnable save) {
        Object vis = p.getMetadata("visualizer");
        String visName = vis == null ? null : (vis instanceof Class<?> c ? c : vis.getClass()).getSimpleName();
        List<String> names = choiceNames(p);
        Number min = p.getMetadata("min") instanceof Number n ? n : null;
        Number max = p.getMetadata("max") instanceof Number n ? n : null;
        Class<?> type = p.type == null ? Object.class : p.type;
        Kind kind = ExternalMod.kindOf(visName, type, names != null, min != null && max != null);
        if (kind == null) return null;
        String section = p.getMetadata("subcategory") instanceof String s && !s.isBlank() ? s
                : p.getMetadata("category") instanceof String s && !s.isBlank() ? s : group;
        String label = text(p.getTitle(), p.getID());
        Property raw = p;
        return switch (kind) {
            case TOGGLE -> new ExternalMod.Option(kind, label, section, () -> p.get(), v -> set(raw, v, save),
                    0, 0, 0, false, List.of(), null, p::canDisplay);
            case SLIDER -> {
                boolean whole = type == Integer.class || type == int.class || type == Long.class || type == long.class
                        || type == Short.class || type == short.class || type == Byte.class || type == byte.class;
                double step = p.getMetadata("step") instanceof Number s && s.doubleValue() > 0 ? s.doubleValue() : whole ? 1 : 0;
                yield new ExternalMod.Option(kind, label, section, () -> p.get(), v -> set(raw, number(type, (Double) v), save),
                        min.doubleValue(), max.doubleValue(), step, whole, List.of(), null, p::canDisplay);
            }
            case CYCLE -> {
                if (type.isEnum()) {
                    Object[] all = type.getEnumConstants();
                    List<String> labels = names != null && names.size() == all.length ? names
                            : Arrays.stream(all).map(SolarConfigCards::label).toList();
                    yield new ExternalMod.Option(kind, label, section, () -> p.get() instanceof Enum<?> e ? e.ordinal() : 0,
                            v -> set(raw, all[(Integer) v], save), 0, 0, 0, true, labels, null, p::canDisplay);
                }
                yield new ExternalMod.Option(kind, label, section, () -> p.get(), v -> set(raw, number(type, ((Integer) v).doubleValue()), save),
                        0, 0, 0, true, names, null, p::canDisplay);
            }
            case COLOR -> new ExternalMod.Option(kind, label, section, () -> argb(p.get()), v -> setColor(raw, (Integer) v, save),
                    0, 0, 0, false, List.of(), null, p::canDisplay);
            case BUTTON -> {
                Object run = p.getMetadata("runnable");
                if (!(run instanceof Runnable r)) yield null;
                String text = p.getMetadata("text") instanceof String t && !t.isBlank() ? t : "Run";
                yield new ExternalMod.Option(kind, label, section, () -> text, v -> {}, 0, 0, 0, false, List.of(), () -> {
                    r.run();
                    save.run();
                }, p::canDisplay);
            }
        };
    }

    /** A dropdown's option names ("options", else "optionLabels"/"labels"), or null. */
    private static List<String> choiceNames(Property<?> p) {
        for (String key : new String[]{"options", "optionLabels", "labels"}) {
            Object o = p.getMetadata(key);
            if (o instanceof List<?> l && !l.isEmpty()) return l.stream().map(String::valueOf).toList();
            if (o instanceof String[] a && a.length > 0) return List.of(a);
            if (o instanceof Map<?, ?> m && !m.isEmpty()) return m.values().stream().map(String::valueOf).toList();
        }
        return null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void set(Property p, Object v, Runnable save) {
        p.setAs(v);
        p.revaluateDisplay();
        save.run();
    }

    private static Object number(Class<?> type, double v) {
        if (type == Integer.class || type == int.class) return (int) Math.round(v);
        if (type == Long.class || type == long.class) return Math.round(v);
        if (type == Short.class || type == short.class) return (short) Math.round(v);
        if (type == Byte.class || type == byte.class) return (byte) Math.round(v);
        if (type == Float.class || type == float.class) return (float) v;
        return v;
    }

    /** A PolyColor's ARGB (read by name, OneConfig's colour class lives in polycompose). */
    private static int argb(Object color) {
        try {
            return (int) color.getClass().getMethod("getArgb").invoke(color);
        } catch (Throwable t) {
            return 0xFFFFFFFF;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setColor(Property p, int argb, Runnable save) {
        try {
            Object color = p.get();
            color.getClass().getMethod("setArgb", int.class).invoke(color, argb);
            p.setAs(color);
            p.revaluateDisplay();
            save.run();
        } catch (Throwable t) {
            RClient.LOG.debug("Couldn't set a OneConfig colour", t);
        }
    }

    private static String text(Object title, String fallback) {
        String s = title == null ? null : String.valueOf(Node.strv(title));
        return s == null || s.isBlank() || "null".equals(s) ? fallback : s;
    }

    /** OneConfig's page for one mod (for the options Solar Settings can't show). */
    private static void openInOneConfig(String id) {
        try {
            Class.forName("org.polyfrost.oneconfig.api.ui.v1.OneConfigUI").getMethod("open", String.class).invoke(null, id);
        } catch (Throwable t) {
            RClient.LOG.warn("Couldn't open OneConfig for {}", id, t);
        }
    }
}
