package dev.rclient.oneconfig;

import dev.rclient.RClient;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * "SolarConfig": Solar Client's skin for Polyfrost's OneConfig (LGPL-3.0) menu, HUD editor and notifications. Applied at
 * runtime through OneConfig's own public theme API ({@code OneConfigTheme.custom / activate / overrideLogo}) plus its
 * accent colour setting; OneConfig's jar is never modified. The name is changed by {@code LanguageMixin}.
 * Everything here is reflective and guarded: if OneConfig is missing or its API changed, it logs one warning and
 * leaves OneConfig as it is.
 */
public final class Rconfig {
    private Rconfig() {}

    public static final String NAME = "Solar Settings";

    // Solar Client palette (yellow/black)
    private static final int BLACK = 0xFF0A0907, SIDEBAR = 0xFF110F0A, PANEL = 0xFF18150C, PANEL2 = 0xFF1E1A0E;
    private static final int ACCENT = 0xFFFFC400, TEXT = 0xFFFFF3C4, TEXT2 = 0xFF8F8664, BORDER = 0x40FFC400;
    private static final int TRACK = 0xFF2A2516;
    /** SolarConfig logo (OneConfig loads SVGs from the classpath). */
    public static final String LOGO = "/assets/rclient/brand/rconfig.svg";
    private static final String THEME_ID = "rclient";

    private static boolean applied, failed, warned;
    private static int attempts;

    /**
     * Title of a mod group in OneConfig's lists (e.g. the Keybinds page): OneConfig's own group, and any text title that
     * says "OneConfig", reads SolarConfig. Titles that are not plain text (chat components) are left alone.
     */
    public static Object groupTitle(String modId, Object title) {
        if (!(title instanceof String text)) return title;
        if ("oneconfig".equals(modId)) return NAME;
        return text.contains("OneConfig") ? text.replace("OneConfig", NAME) : text;
    }

    /** Solar Client's icon (in the rclient jar), shown for SolarConfig in Mod Menu instead of OneConfig's. */
    public static final String MOD_ICON = "assets/rclient/icon.png";
    /** Icon of the Solar mods' cards in SolarConfig (OneConfig loads it from the classpath). */
    public static final String CARD_ICON = "/" + MOD_ICON;

    private static final String BRAND = "assets/oneconfig/brand/";
    /** Solar sun as a plain vector: notifications draw an icon as a mask from its paths, so no embedded picture. */
    public static final String SOLAR_ICON_SVG = "assets/rclient/brand/solar-icon.svg";

    /**
     * Where OneConfig should read one of its own brand images (logos of OneConfig/OneClient and Polyfrost) from:
     * the square icon becomes the Solar sun, wordmarks become the Solar Settings wordmark, the Polyfrost picture the
     * Solar icon. Every other path comes back unchanged. Keeps a leading "/" when the path had one.
     */
    public static String brandPath(String path) {
        if (path == null) return null;
        int at = path.indexOf(BRAND);
        if (at < 0) return path;
        String file = path.substring(at + BRAND.length());
        String lead = path.startsWith("/") ? "/" : "";
        if (file.endsWith(".png")) return lead + MOD_ICON;
        if (file.startsWith("oneconfig-icon")) return lead + SOLAR_ICON_SVG;
        return lead + LOGO.substring(1);
    }

    /** Mods whose Mod Menu icon is replaced with Solar Client's: OneConfig, which players see as SolarConfig. */
    public static boolean usesSolarIcon(String modId) {
        return "oneconfig".equals(modId);
    }

    public static boolean present() { return FabricLoader.getInstance().isModLoaded("oneconfig"); }

    public static boolean active() { return applied; }

    /** Called every client tick; applies the skin once OneConfig's themes are loaded. */
    public static void tick() {
        if (applied || failed || !present()) return;
        if (attempts++ % 20 != 0) return; // retry about once a second
        try {
            apply();
            applied = true;
            RClient.LOG.info("SolarConfig skin applied to OneConfig");
        } catch (Throwable t) {
            if (attempts > 20 * 60) { failed = true; warn("SolarConfig skin could not be applied, giving up", t); }
        }
    }

    private static Class<?> cls(String n) throws ClassNotFoundException {
        return Class.forName(n, true, Rconfig.class.getClassLoader());
    }

    private static void apply() throws Exception {
        Class<?> themeApi = cls("org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme");
        Class<?> uiTheme = cls("org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigUITheme");
        Class<?> function1 = cls("kotlin.jvm.functions.Function1");
        themeApi.getMethod("ensureLoaded").invoke(null);

        Object base = themeApi.getMethod("getPOLYFROSTED_DARK").invoke(null);
        Object unit = cls("kotlin.Unit").getField("INSTANCE").get(null);
        Object builderFn = Proxy.newProxyInstance(function1.getClassLoader(), new Class<?>[]{function1}, (proxy, m, args) -> {
            switch (m.getName()) {
                case "invoke" -> { build(args[0]); return unit; }
                case "hashCode" -> { return System.identityHashCode(proxy); }
                case "equals" -> { return proxy == args[0]; }
                case "toString" -> { return "SolarConfigThemeBuilder"; }
                default -> { return null; }
            }
        });
        Object theme = themeApi.getMethod("custom", uiTheme, String.class, String.class, function1)
                .invoke(null, base, THEME_ID, NAME, builderFn);
        themeApi.getMethod("activate", uiTheme).invoke(null, theme);
        themeApi.getMethod("overrideLogo", String.class).invoke(null, LOGO);

        // Accent (selection, toggles, sliders): OneConfig keeps it in ThemeConfig.accentColor (a PolyColor).
        try {
            Object accent = cls("org.polyfrost.oneconfig.internal.ThemeConfig").getField("accentColor").get(null);
            if (accent != null) accent.getClass().getMethod("setArgb", int.class).invoke(accent, ACCENT);
        } catch (Throwable t) {
            warn("SolarConfig: could not set the accent colour", t);
        }
    }

    /** Fills OneConfig's ThemeBuilder with the Rclient palette. */
    private static void build(Object builder) throws Exception {
        set(builder, "PageBackground", BLACK);
        set(builder, "SidebarBackground", SIDEBAR);
        set(builder, "ChipBackground", PANEL2);
        set(builder, "ModCardBackground", PANEL);
        set(builder, "ComponentBackground", PANEL2);
        set(builder, "PopupBackground", PANEL);
        set(builder, "BorderColor", BORDER);
        set(builder, "TextColor", TEXT);
        set(builder, "TextColorSecondary", TEXT2);
        set(builder, "AccentTextColor", BLACK);
        set(builder, "ShadowColor", 0x80000000);
        set(builder, "ControlThumbColor", TEXT);
        set(builder, "FavoriteColor", ACCENT);
        set(builder, "ControlTrackColor", TRACK);
    }

    /** Calls ThemeBuilder.set&lt;Name&gt;-xxxx(Color) with a boxed Compose colour (method names are Kotlin-mangled). */
    private static void set(Object builder, String name, int argb) throws Exception {
        Class<?> color = cls("androidx.compose.ui.graphics.Color");
        long packed = (long) cls("androidx.compose.ui.graphics.ColorKt").getMethod("Color", int.class).invoke(null, argb);
        Object boxed = color.getMethod("box-impl", long.class).invoke(null, packed);
        for (Method m : builder.getClass().getMethods()) {
            if (m.getName().startsWith("set" + name) && m.getParameterCount() == 1) {
                m.invoke(builder, boxed);
                return;
            }
        }
    }

    private static void warn(String msg, Throwable t) {
        if (warned) return;
        warned = true;
        RClient.LOG.warn("{} ({}: {})", msg, t.getClass().getSimpleName(), t.getMessage());
    }
}
