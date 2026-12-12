package dev.rclient.mods;

import dev.rclient.gui.Motion;

import dev.rclient.RClient;
import dev.rclient.compat.Gfx;
import dev.rclient.mods.impl.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The built-in Solar mods: their cards in SolarConfig (see {@code SolarConfigCards}), their saved state (config/solar-mods.json) and the
 * HUD hook that draws the enabled widgets.
 */
public final class SolarMods {
    private SolarMods() {}

    public static final GlobalSettings GLOBAL = new GlobalSettings();
    public static final Crosshair CROSSHAIR = new Crosshair();
    public static final Zoom ZOOM = new Zoom();
    public static final ToggleSprint TOGGLE_SPRINT = new ToggleSprint();
    public static final WaypointsMod WAYPOINTS = new WaypointsMod();
    public static final ChatTweaks CHAT = new ChatTweaks();
    public static final ItemCounter ITEM_COUNTER = new ItemCounter();
    public static final MusicPlayer MUSIC = new MusicPlayer();
    public static final Stopwatch STOPWATCH = new Stopwatch();
    public static final SessionTime SESSION_TIME = new SessionTime();
    public static final SnowOverlay SNOW = new SnowOverlay();
    public static final DeathPoint DEATH_POINT = new DeathPoint();

    private static final List<SolarMod> ALL = List.of(
            new Coordinates(), CROSSHAIR, new Fps(), new Cps(), new Ping(), new Clock(), new Direction(), new Memory(),
            new Keystrokes(), new ArmorStatus(), new PotionEffects(), ZOOM, TOGGLE_SPRINT, WAYPOINTS,
            new PerformancePresets(), CHAT, ITEM_COUNTER, new ComboCounter(), new ResourcePackDisplay(),
            MUSIC, new Speed(), new ServerAddress(), new PlayerCount(), SESSION_TIME, new DayCounter(), STOPWATCH,
            // 1.0.45
            new ReachDisplay(), new BiomeDisplay(), new DateDisplay(), new ChristmasCountdown(), new ChunkPosition(), new WorldTime(), SNOW,
            new MoonPhase(), new DayNightTimer(), new LowDurability(), DEATH_POINT, new BreakReminder());

    private static final Map<String, HudPosition> POSITIONS = new HashMap<>();
    /** A HUD layout per server (see HudProfiles). */
    private static HudProfiles profiles = new HudProfiles();
    /** True while the HUD editor is open: it draws the widgets itself. */
    public static boolean editing;

    /** Mods shown as cards (the global settings are not a card). */
    public static List<SolarMod> all() { return ALL; }

    public static List<HudMod> hudMods() {
        return ALL.stream().filter(m -> m instanceof HudMod).map(m -> (HudMod) m).toList();
    }

    public static HudPosition position(HudMod m) {
        return POSITIONS.getOrDefault(m.id, m.defaultPosition());
    }

    public static void setPosition(HudMod m, HudPosition p) {
        POSITIONS.put(m.id, p);
    }

    public static void resetPositions() { POSITIONS.clear(); }

    private static List<SolarMod> saved() {
        List<SolarMod> l = new java.util.ArrayList<>(ALL);
        l.add(GLOBAL);
        return l;
    }

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("solar-mods.json"); }

    public static void init() {
        load();
        loadProfiles();
        dev.rclient.oneconfig.SolarConfigCards.register(saved()); // every mod as a card in SolarConfig (Right Shift)
        registerHud();
        ZOOM.registerKey(); // C (unbound when another zoom mod is installed)
        WAYPOINTS.registerKeys(); // N: add a waypoint, M: waypoint list
        MUSIC.registerKeys(); // play/pause, next, previous (unbound)
        STOPWATCH.registerKeys(); // start/pause (unbound)
        // the HUD layout of the server you join (and back to the default one when you leave)
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) ->
                mc.execute(() -> {
                    useLayout(mc.isLocalServer() || mc.getCurrentServer() == null ? null : mc.getCurrentServer().ip);
                    SESSION_TIME.joined(System.currentTimeMillis());
                }));
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) ->
                mc.execute(() -> {
                    useLayout(null);
                    ComboCounter.TRACKER.reset();
                    DEATH_POINT.reset();
                }));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            TOGGLE_SPRINT.tick(mc);
            dev.rclient.oneconfig.SolarConfigCards.tick(mc.screen);
            WAYPOINTS.tick(mc);
            ITEM_COUNTER.tick(mc);
            MUSIC.tick(mc);
            STOPWATCH.tick();
            DEATH_POINT.tick(mc);
        });
    }

    private static Path profilesFile() { return FabricLoader.getInstance().getConfigDir().resolve("solar-hud-profiles.json"); }

    private static void loadProfiles() {
        Path f = profilesFile();
        try {
            if (Files.exists(f)) profiles = HudProfiles.parse(Files.readString(f, StandardCharsets.UTF_8));
        } catch (Exception e) {
            RClient.LOG.warn("Couldn't read {}: {}", f, e.toString());
        }
        // the game may have closed while on a server: that layout is the server's, start from the default one
        if (!HudProfiles.DEFAULT.equals(profiles.current())) useLayout(null);
    }

    /** Switches the HUD to the layout of this server address (null: singleplayer and menus). */
    public static void useLayout(String address) {
        String key = GLOBAL.hudPerServer.get() ? HudProfiles.key(address) : HudProfiles.DEFAULT;
        if (key.equals(profiles.current())) return;
        List<SolarMod> widgets = new java.util.ArrayList<>(hudMods());
        profiles.switchTo(key, POSITIONS, widgets);
        Path f = profilesFile();
        try {
            Files.createDirectories(f.getParent());
            Files.writeString(f, profiles.toJson(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            RClient.LOG.warn("Couldn't save {}: {}", f, e.toString());
        }
        save();
    }

    /** Name of the HUD layout in use: "default" or the server's domain. */
    public static String layoutName() { return profiles.current(); }

    public static void load() {
        Path f = file();
        if (!Files.exists(f)) {
            FirstRun.apply(ALL, FabricLoader.getInstance()::isModLoaded);
            return;
        }
        try {
            ModConfig.read(Files.readString(f, StandardCharsets.UTF_8), saved(), POSITIONS, null);
        } catch (Exception e) {
            RClient.LOG.warn("Couldn't read {}: {}", f, e.toString());
        }
    }

    public static void save() {
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            Files.writeString(f, ModConfig.write(saved(), POSITIONS, null), StandardCharsets.UTF_8);
        } catch (Exception e) {
            RClient.LOG.warn("Couldn't save {}: {}", f, e.toString());
        }
        dev.rclient.oneconfig.SolarConfigCards.refresh(); // the SolarConfig cards show what was saved
    }

    private static void registerHud() {
        //? if >=1.21.6 {
        /*net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(Gfx.id("rclient", "solar_hud"),
                (ctx, tick) -> drawHud(ctx));
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.replaceElement(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.CROSSHAIR, vanilla -> (ctx, tick) -> {
                    if (CROSSHAIR.replacesVanilla()) CROSSHAIR.drawAtCentre(ctx);
                    //? if >=26.1 {
                    /^else vanilla.extractRenderState(ctx, tick);
                    ^///?} else {
                    else vanilla.render(ctx, tick);
                    //?}
                });
        *///?} else {
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((ctx, tick) -> drawHud(ctx));
        // the crosshair is swapped in CrosshairMixin
        //?}
    }

    /** Draws every enabled HUD widget at its position. */
    public static void drawHud(GuiGraphics ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (editing || Gfx.hudHidden() || mc.getDebugOverlay().showDebugScreen()) return;
        int sw = ctx.guiWidth(), sh = ctx.guiHeight();
        if (SNOW.enabled()) SNOW.draw(ctx);
        try {
            WAYPOINTS.drawMarkers(ctx);
        } catch (RuntimeException e) {
            RClient.LOG.warn("Solar waypoints failed, turning them off: {}", e.toString());
            WAYPOINTS.setEnabled(false);
        }
        boolean animate = GLOBAL.hudAnimations.get();
        long now = System.currentTimeMillis();
        int index = 0;
        for (HudMod m : hudMods()) {
            if (!m.enabled()) continue;
            float p = animate ? HUD_INTRO.progress(m.id, index++, now) : 1f;
            drawWidget(ctx, m, false, sw, sh, p);
        }
    }

    /** Scaled box {x, y, w, h} of a widget on a sw x sh screen. */
    public static int[] box(HudMod m, int sw, int sh, boolean preview) {
        m.previewing(preview);
        HudPosition p = position(m);
        float s = p.scale * GLOBAL.hudScale.get();
        int w = Math.round(m.width() * s), h = Math.round(m.height() * s);
        int[] xy = p.resolve(sw, sh, w, h);
        return new int[] {xy[0], xy[1], w, h};
    }

    public static void drawWidget(GuiGraphics ctx, HudMod m, boolean preview, int sw, int sh) {
        drawWidget(ctx, m, preview, sw, sh, 1f);
    }

    /** Remembers when each widget appeared, for the slide-in (switch "Animated HUD"). */
    private static final Motion.HudIntro HUD_INTRO = new Motion.HudIntro();

    /** Draws a widget; below {@code intro} 1 it is still sliding in from its nearest screen edge. */
    private static void drawWidget(GuiGraphics ctx, HudMod m, boolean preview, int sw, int sh, float intro) {
        try {
            int[] b = box(m, sw, sh, preview);
            float s = position(m).scale * GLOBAL.hudScale.get();
            float[] d = Motion.slideFrom(b[0], b[1], b[2], b[3], sw, sh, intro);
            Gfx.push(ctx);
            Gfx.translate(ctx, b[0] + d[0], b[1] + d[1]);
            Gfx.scale(ctx, s);
            m.draw(ctx, preview);
            Gfx.pop(ctx);
        } catch (RuntimeException e) {
            RClient.LOG.warn("Solar HUD mod {} failed, turning it off: {}", m.id, e.toString());
            m.setEnabled(false);
        }
    }

    /** Settings for all HUD widgets (Settings tab), saved like a mod with the id "_global". */
    public static final class GlobalSettings extends SolarMod {
        public final Setting.Float hudScale = add(new Setting.Float("hudScale", "HUD scale", 1f, 0.5f, 2f));
        /** Solar Chat: toast new direct messages while the chat is closed (switch in the Chat screen). */
        public final Setting.Bool chatToasts = add(new Setting.Bool("chatToasts", "Message pop-ups", true));
        /** Solar look for the connecting, world loading and disconnected screens. */
        public final Setting.Bool connectionScreens = add(new Setting.Bool("connectionScreens", "Solar loading screens", true));
        /** A separate HUD layout for each server (Hypixel, PvP servers, ...). */
        public final Setting.Bool hudPerServer = add(new Setting.Bool("hudPerServer", "HUD layout per server", true));
        /** Plain vanilla buttons (Done, Cancel, ...) in Solar style. */
        public final Setting.Bool solarButtons = add(new Setting.Bool("solarButtons", "Solar buttons", true));
        /** Falling snow and a Santa hat on the logo in the Solar menus; only 1 Dec - 6 Jan (see gui/WinterLook). */
        public final Setting.Bool winterLook = add(new Setting.Bool("winterLook", "Winter look", true));
        /** One menu opening another settles in smoothly instead of cutting (see gui/ScreenTransitions). */
        public final Setting.Bool screenTransitions = add(new Setting.Bool("screenTransitions", "Screen transitions", true));
        /** HUD widgets slide in from the nearest edge, one after another, when the HUD appears (see gui/Motion). */
        public final Setting.Bool hudAnimations = add(new Setting.Bool("hudAnimations", "Animated HUD", true));
        /** New chat lines rise in instead of the chat jumping up a line (see mixin/ChatComponentMixin). */
        public final Setting.Bool smoothChat = add(new Setting.Bool("smoothChat", "Smooth chat", true));
        /** The hotbar selection frame glides to the new slot (see mixin/HotbarGlideMixin). */
        public final Setting.Bool smoothHotbar = add(new Setting.Bool("smoothHotbar", "Smooth hotbar", true));

        GlobalSettings() { super("_global", "Solar HUD", Category.HUD, false, true); }
    }
}
