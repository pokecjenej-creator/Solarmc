package dev.rclient.mods;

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

    private static final List<SolarMod> ALL = List.of(
            new Coordinates(), CROSSHAIR, new Fps(), new Cps(), new Ping(), new Clock(), new Direction(), new Memory(),
            new Keystrokes(), new ArmorStatus(), new PotionEffects(), ZOOM, TOGGLE_SPRINT, WAYPOINTS);

    private static final Map<String, HudPosition> POSITIONS = new HashMap<>();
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
        dev.rclient.oneconfig.SolarConfigCards.register(saved()); // every mod as a card in SolarConfig (Right Shift)
        registerHud();
        ZOOM.registerKey(); // C (unbound when another zoom mod is installed)
        WAYPOINTS.registerKeys(); // N: add a waypoint, M: waypoint list
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            TOGGLE_SPRINT.tick(mc);
            dev.rclient.oneconfig.SolarConfigCards.tick(mc.screen);
            WAYPOINTS.tick(mc);
        });
    }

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
        try {
            WAYPOINTS.drawMarkers(ctx);
        } catch (RuntimeException e) {
            RClient.LOG.warn("Solar waypoints failed, turning them off: {}", e.toString());
            WAYPOINTS.setEnabled(false);
        }
        for (HudMod m : hudMods()) {
            if (!m.enabled()) continue;
            drawWidget(ctx, m, false, sw, sh);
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
        try {
            int[] b = box(m, sw, sh, preview);
            float s = position(m).scale * GLOBAL.hudScale.get();
            Gfx.push(ctx);
            Gfx.translate(ctx, b[0], b[1]);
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

        GlobalSettings() { super("_global", "Solar HUD", Category.HUD, false, true); }
    }
}
