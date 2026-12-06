package dev.rclient.oneconfig;

import dev.rclient.gui.solar.HudEditorScreen;
import dev.rclient.mods.HudMod;
import dev.rclient.mods.Setting;
import dev.rclient.mods.SolarMod;
import dev.rclient.mods.SolarMods;
import kotlin.Unit;
import net.minecraft.client.Minecraft;
import org.polyfrost.compose.render.PolyColor;
import org.polyfrost.oneconfig.api.config.v1.Config;
import org.polyfrost.oneconfig.api.config.v1.Properties;
import org.polyfrost.oneconfig.api.config.v1.Property;
import org.polyfrost.oneconfig.api.config.v1.Tree;
import org.polyfrost.oneconfig.api.config.v1.TreeBuilders;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One built-in Solar mod as a SolarConfig card: the card's switch turns the mod on or off, and its page has the mod's
 * options. config/solar-mods.json stays the saved copy (it also has the HUD positions): every change made here is
 * written there at once, and when the card loads it takes the values from there. Only loaded when OneConfig is
 * installed (see {@link SolarConfigCards#register}).
 */
final class SolarModCard extends Config {
    /** The mod being built: OneConfig may build the card while the constructor is still running. */
    private static SolarMod building;
    private static Method switchBuilder;
    /** True while the cards are being updated from the mods (their callbacks must not write back). */
    private static boolean syncing;
    private static final Map<String, SolarModCard> CARDS = new LinkedHashMap<>();

    private final SolarMod mod;

    static void create(SolarMod m) {
        building = m;
        try {
            CARDS.put(SolarConfigCards.configId(m.id), new SolarModCard(m));
        } finally {
            building = null;
        }
    }

    private SolarModCard(SolarMod m) {
        super(SolarConfigCards.configId(m.id), Rconfig.CARD_ICON, SolarConfigCards.title(m.name),
                category(SolarConfigCards.category(m.category)));
        this.mod = m;
    }

    private static Config.Category category(String name) {
        return switch (name) {
            case "HUD" -> Config.Category.HUD;
            case "COMBAT" -> Config.Category.COMBAT;
            default -> Config.Category.QOL;
        };
    }

    private SolarMod mod() { return mod != null ? mod : building; }

    @Override
    protected Tree makeTree() {
        SolarMod m = mod();
        Tree t = Tree.tree(SolarConfigCards.configId(m.id));
        if (m != SolarMods.GLOBAL && m.hasSwitch()) {
            // the card's own switch (OneConfig's master toggle)
            Property<Boolean> on = Properties.simple("enabled", "Enabled", m.description(), m.enabled(), Boolean.class);
            on.addMetadata("hidden", true);
            on.addMetadata("masterToggle", true);
            on.addCallback(v -> { if (syncing) return false; m.setEnabled(Boolean.TRUE.equals(v)); SolarMods.save(); return false; });
            t.put(on);
        }
        for (Setting<?> s : m.settings()) add(t, s);
        for (SolarMod.Action a : m.actions()) {
            TreeBuilders.button(t, a.id(), a.title(), a.button(), a.description(), () -> {
                a.run().run();
                return Unit.INSTANCE;
            });
        }
        if (m instanceof HudMod || m == SolarMods.GLOBAL) {
            TreeBuilders.button(t, "hudLayout", "HUD layout", "Edit",
                    "Move and resize the Solar HUD widgets on your screen.", () -> {
                        openHudEditor();
                        return Unit.INSTANCE;
                    });
        }
        return t;
    }

    /** Shows the values from solar-mods.json, whatever OneConfig had saved for the card. */
    @Override
    protected void onInitialized(Tree tree) {
        show(mod(), tree);
    }

    /** Updates every card from its mod (after a mod was changed somewhere else, e.g. the HUD editor). */
    static void refreshAll() {
        for (SolarModCard c : CARDS.values()) {
            Tree t = c.getTree();
            if (t != null) show(c.mod, t);
        }
    }

    private static void show(SolarMod m, Tree tree) {
        if (syncing) return;
        syncing = true;
        try {
            showValues(m, tree);
        } finally {
            syncing = false;
        }
    }

    private static void showValues(SolarMod m, Tree tree) {
        if (m != SolarMods.GLOBAL && m.hasSwitch()) set(tree, "enabled", m.enabled());
        for (Setting<?> s : m.settings()) {
            Object v = s.get();
            if (s instanceof Setting.Int) v = ((Integer) v).floatValue();
            else if (s instanceof Setting.Color) v = new PolyColor((Integer) v);
            set(tree, s.id(), v);
        }
    }

    private static void set(Tree tree, String id, Object v) {
        Property<?> p = tree.getProp(id);
        if (p != null) p.setAs(v);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void add(Tree t, Setting<?> s) {
        String id = s.id(), title = s.label();
        if (s instanceof Setting.Bool b) {
            Property<Boolean> p = switchProperty(t, id, title, b.get());
            p.addCallback(v -> { if (syncing) return false; b.set(Boolean.TRUE.equals(v)); SolarMods.save(); return false; });
        } else if (s instanceof Setting.Int i) {
            Property<Float> p = TreeBuilders.slider(t, id, title, i.get(), i.min, i.max, 1f);
            p.addCallback(v -> { if (syncing) return false; i.set(SolarConfigCards.toInt(v == null ? Float.NaN : v, i.min, i.max)); SolarMods.save(); return false; });
        } else if (s instanceof Setting.Float f) {
            float step = (f.max - f.min) > 20 ? 1f : 0.1f;
            Property<Float> p = TreeBuilders.slider(t, id, title, f.get(), f.min, f.max, step);
            p.addCallback(v -> { if (syncing) return false; f.set(v); SolarMods.save(); return false; });
        } else if (s instanceof Setting.Color c) {
            Property<PolyColor> p = TreeBuilders.color(t, id, title, new PolyColor(c.get()), true);
            p.addCallback(v -> { if (syncing) return false; if (v != null) { c.set(v.getArgb()); SolarMods.save(); } return false; });
        } else if (s instanceof Setting.Choice ch) {
            Map labels = new LinkedHashMap<>();
            for (Object e : ch.values()) labels.put(e, SolarConfigCards.label(e));
            Property p = TreeBuilders.dropdown(t, id, title, (Enum) ch.get(), labels);
            p.addCallback(v -> { if (syncing) return false; ch.set((Enum) v); SolarMods.save(); return false; });
        }
    }

    /** TreeBuilders.switch (a Java keyword, so it is called by name). */
    @SuppressWarnings("unchecked")
    private static Property<Boolean> switchProperty(Tree t, String id, String title, boolean def) {
        try {
            if (switchBuilder == null) {
                switchBuilder = TreeBuilders.class.getMethod("switch", Tree.class, String.class, String.class, boolean.class);
            }
            return (Property<Boolean>) switchBuilder.invoke(null, t, id, title, def);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("OneConfig switch builder missing", e);
        }
    }

    private static void openHudEditor() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.setScreen(new HudEditorScreen(mc.screen)));
    }
}
