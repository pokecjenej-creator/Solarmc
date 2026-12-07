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
 * saved through OneConfig, so OneConfig's own menu shows the same values. Every kind of option OneConfig shows has a
 * Solar control (switches, sliders, pickers, colours, buttons, key binds, text, numbers, ranges, lists, notes);
 * whatever still can't be shown is listed in {@link #LEFT_OUT} and left alone.
 * Only call when {@link Rconfig#present()}: this class needs OneConfig's classes.
 */
public final class OneConfigMods {
    private OneConfigMods() {}

    /** Options the last {@link #list()} couldn't show ("tree / option (visualizer, type)"), for the game test's log. */
    public static final List<String> LEFT_OUT = new ArrayList<>();

    /** Every OneConfig mod with at least one option the panel can show, by name. Never throws. */
    public static List<ExternalMod> list() {
        List<ExternalMod> out = new ArrayList<>();
        LEFT_OUT.clear();
        try {
            for (Tree tree : ConfigManager.active().trees()) {
                String id = tree.getID();
                if (id == null || id.startsWith("solar_")) continue; // Solar's own cards: already on the panel
                if (id.startsWith("cloth-config") || id.startsWith("yet_another_config_lib")) continue; // libraries' demo configs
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
        ExternalMod.Option[] enabled = {null};
        collect(tree, "", options, enabled, save);
        if (options.stream().allMatch(o -> o.kind() == Kind.INFO) && enabled[0] == null) return null;
        return new ExternalMod(id, name, enabled[0], options, save);
    }

    /** Walks a tree (and its groups, in OneConfig's order) adding an option per property the panel can show. */
    private static void collect(Tree tree, String group, List<ExternalMod.Option> out,
                                ExternalMod.Option[] enabled, Runnable save) {
        List<Node> nodes = new ArrayList<>(tree.map.values());
        nodes.sort(Comparator.comparingInt(n -> n.getMetadata("index") instanceof Number i ? i.intValue() : Integer.MAX_VALUE));
        for (Node node : nodes) {
            if (Boolean.TRUE.equals(node.getMetadata("hidden"))) continue;
            if (node instanceof Tree child) {
                collect(child, text(child.getTitle(), group), out, enabled, save);
                continue;
            }
            if (!(node instanceof Property<?> p)) continue;
            ExternalMod.Option o = option(p, group, save);
            if (o == null) {
                // headers (Void without a button) and values OneConfig shows no control for aren't settings
                Object vis = p.getMetadata("visualizer");
                if (vis != null && p.type != Void.class && p.type != void.class) {
                    LEFT_OUT.add(tree.getID() + " / " + p.getID() + " (" + (vis == null ? "-" : (vis instanceof Class<?> c ? c : vis.getClass()).getSimpleName())
                            + ", " + (p.type == null ? "?" : p.type.getSimpleName()) + ")");
                }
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
        String section = ExternalMod.section(p.getMetadata("subcategory") instanceof String s && !s.isBlank() ? s
                : p.getMetadata("category") instanceof String s && !s.isBlank() ? s : "", group);
        String label = text(p.getTitle(), ExternalMod.humanize(p.getID()));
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
            case KEYBIND -> new ExternalMod.Option(kind, label, section, () -> keyName(p.get()), v -> setKey(raw, (Integer) v, save),
                    0, 0, 0, false, List.of(), null, p::canDisplay);
            case TEXT -> new ExternalMod.Option(kind, label, section, () -> p.get() == null ? "" : String.valueOf(p.get()),
                    v -> set(raw, String.valueOf(v), save), 0, 0, 0, false, List.of(), null, p::canDisplay);
            case NUMBER -> new ExternalMod.Option(kind, label, section, () -> p.get(), v -> set(raw, number(type, (Double) v), save),
                    0, 0, 0, !(type == Float.class || type == float.class || type == Double.class || type == double.class),
                    List.of(), null, p::canDisplay);
            case RANGE -> new ExternalMod.Option(kind, label, section, () -> range(p.get()), v -> set(raw, range(type, (double[]) v), save),
                    min.doubleValue(), max.doubleValue(), p.getMetadata("step") instanceof Number st ? st.doubleValue() : 0,
                    type == int[].class, List.of(), null, p::canDisplay);
            case LIST -> {
                boolean items = "ItemListVisualizer".equals(visName);
                yield new ExternalMod.Option(kind, label, section, () -> listText(p.get()),
                        v -> set(raw, listValue(ExternalMod.splitList((String) v), items), save), 0, 0, 0, false, List.of(), null, p::canDisplay);
            }
            case INFO -> new ExternalMod.Option(kind, label, section,
                    () -> p.get() instanceof String t && !t.isBlank() ? t : label, v -> {}, 0, 0, 0, false, List.of(), null, p::canDisplay);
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

    /** A OneConfig key bind's name ("K", "Ctrl + K", "None"), read by name (OneConfigKeybind lives in OneConfig's ui). */
    private static String keyName(Object kb) {
        if (kb == null) return "None";
        try {
            if (!(boolean) kb.getClass().getMethod("isBound").invoke(kb)) return "None";
            String n = String.valueOf(kb.getClass().getMethod("displayName").invoke(kb));
            return n.isBlank() ? "None" : n;
        } catch (Throwable t) {
            return "?";
        }
    }

    /** Binds the key bind to one keyboard key (GLFW code), or unbinds it for -1. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setKey(Property p, int key, Runnable save) {
        try {
            Object kb = p.get();
            Object next = kb.getClass().getMethod("copyWith", int[].class, int[].class, byte.class)
                    .invoke(kb, key < 0 ? new int[0] : new int[] {key}, new int[0], (byte) 0);
            p.setAs(next);
            p.revaluateDisplay();
            save.run();
        } catch (Throwable t) {
            RClient.LOG.warn("Couldn't change a OneConfig key bind", t);
        }
    }

    private static double[] range(Object v) {
        if (v instanceof float[] f && f.length >= 2) return new double[] {f[0], f[1]};
        if (v instanceof double[] d && d.length >= 2) return new double[] {d[0], d[1]};
        if (v instanceof int[] i && i.length >= 2) return new double[] {i[0], i[1]};
        return new double[] {0, 0};
    }

    private static Object range(Class<?> type, double[] v) {
        if (type == float[].class) return new float[] {(float) v[0], (float) v[1]};
        if (type == int[].class) return new int[] {(int) Math.round(v[0]), (int) Math.round(v[1])};
        return new double[] {v[0], v[1]};
    }

    /** A list's entries joined by ", " (items by their id: "minecraft:stone"). */
    private static String listText(Object v) {
        if (!(v instanceof java.util.Collection<?> c)) return "";
        List<String> out = new ArrayList<>();
        for (Object o : c) {
            if (o instanceof net.minecraft.world.item.Item item) {
                out.add(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString());
            } else if (o instanceof net.minecraft.world.item.ItemStack stack) {
                out.add(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            } else {
                out.add(String.valueOf(o));
            }
        }
        return String.join(", ", out);
    }

    /** Typed entries back as a list: item ids become Items (unknown ids are dropped), anything else stays text. */
    private static List<Object> listValue(List<String> entries, boolean items) {
        List<Object> out = new ArrayList<>();
        for (String e : entries) {
            if (!items) {
                out.add(e);
                continue;
            }
            net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(e.contains(":") ? e : "minecraft:" + e);
            if (id == null) continue;
            net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).ifPresent(out::add);
        }
        return out;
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
}
