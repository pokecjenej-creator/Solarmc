package dev.rclient.addons;

import dev.rclient.RClient;
import dev.rclient.gui.solar.ExternalMod;
import dev.rclient.gui.solar.ExternalMod.Kind;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The other mods of a OneClient bundle (not OneConfig ones: those are OneConfigMods) as {@link ExternalMod}s for Solar
 * Settings. A mod whose settings screen is made with YetAnotherConfigLib (Zoomify, Block Highlight, Mount Opacity,
 * ...) gets every option as a Solar control, read and written through YACL's own Option API and saved with the mod's
 * save function. Any other mod with a settings screen (ModMenu's) gets a card whose button opens that screen.
 * All through reflection: neither ModMenu nor YACL is needed at compile time, and nothing here throws.
 */
public final class AddonMods {
    private AddonMods() {}

    /** Mods never shown as add-ons: the game, libraries, and what Solar Settings already covers. */
    private static final Set<String> SKIP = Set.of("minecraft", "java", "fabricloader", "rclient", "modmenu", "oneconfig",
            "polycompose", "yet_another_config_lib_v3", "cloth-config", "cloth-config2", "fabric-language-kotlin");

    /** Every mod with its own settings screen that OneConfig doesn't hold, by name. Never throws. */
    public static List<ExternalMod> list() {
        List<ExternalMod> out = new ArrayList<>();
        Class<?> modMenu;
        try {
            modMenu = Class.forName("com.terraformersmc.modmenu.ModMenu");
        } catch (Throwable t) {
            return out; // no ModMenu: no way to find the mods' settings screens
        }
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            String id = mod.getMetadata().getId();
            if (SKIP.contains(id) || id.startsWith("fabric") || usesOneConfig(mod)) continue;
            if (mod.getContainingMod().isPresent()) continue; // nested library
            try {
                if (!(boolean) modMenu.getMethod("hasConfigScreen", String.class).invoke(null, id)) continue;
                ExternalMod m = mod(modMenu, id, mod.getMetadata().getName());
                if (m != null) out.add(m);
            } catch (Throwable t) {
                RClient.LOG.debug("Solar Settings skipped add-on {}", id, t);
            }
        }
        out.sort(Comparator.comparing(m -> m.name().toLowerCase(Locale.ROOT)));
        return out;
    }

    private static boolean usesOneConfig(ModContainer mod) {
        for (ModDependency d : mod.getMetadata().getDependencies()) {
            String id = d.getModId();
            if (d.getKind() == ModDependency.Kind.DEPENDS && (id.startsWith("oneconfig") || id.equals("polycompose"))) return true;
        }
        return false;
    }

    private static Screen screen(Class<?> modMenu, String id, Screen parent) throws Exception {
        for (Method m : modMenu.getMethods()) {
            if (m.getName().equals("getConfigScreen") && m.getParameterCount() == 2) return (Screen) m.invoke(null, id, parent);
        }
        return null;
    }

    private static ExternalMod mod(Class<?> modMenu, String id, String name) throws Exception {
        Screen s = screen(modMenu, id, null);
        if (s == null) return null;
        Object yacl = yaclConfig(s);
        if (yacl != null) {
            Runnable save = () -> {
                try {
                    ((Runnable) yacl.getClass().getMethod("saveFunction").invoke(yacl)).run();
                } catch (Throwable t) {
                    RClient.LOG.warn("Couldn't save {}", id, t);
                }
            };
            List<ExternalMod.Option> options = yaclOptions(yacl, save);
            if (!options.isEmpty()) return new ExternalMod("addon:" + id, name, null, options, save);
        }
        // no YACL: the mod draws its own settings screen
        ExternalMod.Option open = new ExternalMod.Option(Kind.BUTTON, "Settings", "", () -> "Open", v -> {}, 0, 0, 0, false,
                List.of(), () -> {
            try {
                Minecraft mc = Minecraft.getInstance();
                Screen next = screen(modMenu, id, mc.screen);
                if (next != null) mc.setScreen(next);
            } catch (Throwable t) {
                RClient.LOG.warn("Couldn't open the settings of {}", id, t);
            }
        }, () -> true);
        ExternalMod.Option note = new ExternalMod.Option(Kind.INFO, "", "",
                () -> name + " has its own settings screen.", v -> {}, 0, 0, 0, false, List.of(), null, () -> true);
        return new ExternalMod("addon:" + id, name, null, List.of(note, open), () -> {});
    }

    /** The YetAnotherConfigLib config behind a YACL screen (its public "config" field), or null. */
    private static Object yaclConfig(Screen s) {
        for (Class<?> c = s.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            if (!c.getName().startsWith("dev.isxander.yacl3.")) continue;
            try {
                Field f = c.getField("config");
                return f.get(s);
            } catch (Throwable ignored) {
                // not the screen class with the config
            }
        }
        return null;
    }

    private static List<ExternalMod.Option> yaclOptions(Object config, Runnable save) throws Exception {
        List<ExternalMod.Option> out = new ArrayList<>();
        for (Object cat : (Collection<?>) call(config, "categories")) {
            String catName = text(call(cat, "name"));
            for (Object group : (Collection<?>) call(cat, "groups")) {
                boolean root = Boolean.TRUE.equals(call(group, "isRoot"));
                String section = root ? catName : catName + " - " + text(call(group, "name"));
                Object opts = call(group, "options");
                if (!(opts instanceof Collection<?> list)) continue;
                for (Object o : list) {
                    ExternalMod.Option opt = yaclOption(o, section, save);
                    if (opt != null) out.add(opt);
                }
            }
        }
        return out;
    }

    /** One YACL option as a Solar option, by the type of its value and its controller's range. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ExternalMod.Option yaclOption(Object o, String section, Runnable save) {
        try {
            String cls = o.getClass().getName();
            String label = text(call(o, "name"));
            if (cls.contains("LabelOption")) {
                return new ExternalMod.Option(Kind.INFO, label, section, () -> label, v -> {}, 0, 0, 0, false, List.of(), null, () -> true);
            }
            if (cls.contains("ButtonOption") || cls.contains("ListOption")) return null; // needs YACL's own screen
            Object value = call(o, "pendingValue");
            if (value == null) return null;
            Object controller = call(o, "controller");
            java.util.function.BooleanSupplier shown = () -> {
                try {
                    return Boolean.TRUE.equals(call(o, "available"));
                } catch (Throwable t) {
                    return true;
                }
            };
            java.util.function.Consumer<Object> set = v -> {
                try {
                    Method req = null;
                    for (Method m : o.getClass().getMethods()) if (m.getName().equals("requestSet") && m.getParameterCount() == 1) req = m;
                    if (req == null) return;
                    req.setAccessible(true);
                    req.invoke(o, v);
                    call(o, "applyValue");
                    save.run();
                } catch (Throwable t) {
                    RClient.LOG.debug("Couldn't set a YACL option", t);
                }
            };
            if (value instanceof Boolean) {
                return new ExternalMod.Option(Kind.TOGGLE, label, section, () -> get(o), set, 0, 0, 0, false, List.of(), null, shown);
            }
            if (value instanceof Enum<?> e) {
                Object[] all = e.getDeclaringClass().getEnumConstants();
                List<String> names = java.util.Arrays.stream(all).map(dev.rclient.oneconfig.SolarConfigCards::label).toList();
                return new ExternalMod.Option(Kind.CYCLE, label, section, () -> get(o) instanceof Enum<?> c ? c.ordinal() : 0,
                        v -> set.accept(all[(Integer) v]), 0, 0, 0, true, names, null, shown);
            }
            if (value instanceof Number n) {
                Class<?> type = n.getClass();
                boolean whole = type == Integer.class || type == Long.class || type == Short.class || type == Byte.class;
                Number min = num(controller, "min"), max = num(controller, "max"), step = num(controller, "step");
                if (step == null) step = num(controller, "interval");
                java.util.function.Function<Double, Object> conv = d -> type == Integer.class ? (Object) (int) Math.round(d)
                        : type == Long.class ? (Object) Math.round(d) : type == Float.class ? (Object) (float) (double) d
                        : type == Short.class ? (Object) (short) Math.round(d) : type == Byte.class ? (Object) (byte) Math.round(d) : d;
                if (min != null && max != null && max.doubleValue() > min.doubleValue()) {
                    return new ExternalMod.Option(Kind.SLIDER, label, section, () -> get(o), v -> set.accept(conv.apply((Double) v)),
                            min.doubleValue(), max.doubleValue(), step == null ? (whole ? 1 : 0) : step.doubleValue(), whole,
                            List.of(), null, shown);
                }
                return new ExternalMod.Option(Kind.NUMBER, label, section, () -> get(o), v -> set.accept(conv.apply((Double) v)),
                        0, 0, 0, whole, List.of(), null, shown);
            }
            if (value instanceof java.awt.Color) {
                return new ExternalMod.Option(Kind.COLOR, label, section, () -> get(o) instanceof java.awt.Color c ? c.getRGB() : 0xFFFFFFFF,
                        v -> set.accept(new java.awt.Color((Integer) v, true)), 0, 0, 0, false, List.of(), null, shown);
            }
            if (value instanceof String) {
                return new ExternalMod.Option(Kind.TEXT, label, section, () -> String.valueOf(get(o)), v -> set.accept(String.valueOf(v)),
                        0, 0, 0, false, List.of(), null, shown);
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object get(Object option) {
        try {
            return call(option, "pendingValue");
        } catch (Throwable t) {
            return null;
        }
    }

    private static Number num(Object o, String method) {
        try {
            return call(o, method) instanceof Number n ? n : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object call(Object o, String method) throws Exception {
        Method m = o.getClass().getMethod(method);
        m.setAccessible(true);
        return m.invoke(o);
    }

    private static String text(Object component) {
        if (component instanceof net.minecraft.network.chat.Component c) return c.getString();
        return component == null ? "" : String.valueOf(component);
    }
}
