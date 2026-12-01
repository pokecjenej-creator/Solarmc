package dev.rclient.mods.impl;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rclient.compat.CameraView;
import dev.rclient.compat.Gfx;
import dev.rclient.compat.Keys;
import dev.rclient.gui.solar.WaypointsScreen;
import dev.rclient.mods.Category;
import dev.rclient.mods.Setting;
import dev.rclient.mods.SolarMod;
import dev.rclient.waypoint.Projection;
import dev.rclient.waypoint.Waypoint;
import dev.rclient.waypoint.Waypoints;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Waypoints: points you save yourself (N adds one where you stand, M opens the list), shown as a marker with name
 * and distance on the HUD, placed over the spot in the world. Only your own points: no map, no players, no entities.
 */
public final class WaypointsMod extends SolarMod {
    public final Setting.Bool showDistance = add(new Setting.Bool("showDistance", "Show distance", true));
    public final Setting.Int maxDistance = add(new Setting.Int("maxDistance", "Hide farther than (0 = never)", 0, 0, 5000));
    public final Setting.Float labelScale = add(new Setting.Float("labelScale", "Label size", 1f, 0.5f, 2f));

    private KeyMapping addKey, listKey;
    /** Vertical field of view of the last world frame (ZoomFovMixin), for placing markers. */
    public static volatile float lastFov = 70f;

    public WaypointsMod() { super("waypoints", "Waypoints", Category.MECHANIC, true, true); }

    @Override public String description() {
        return Keys.name(addKey) + ": add one here. " + Keys.name(listKey) + ": your waypoints.";
    }

    @Override public String glyph() { return "WP"; }

    public void registerKeys() {
        addKey = Keys.register("key.rclient.waypoint_add", InputConstants.KEY_N);
        listKey = Keys.register("key.rclient.waypoints", InputConstants.KEY_M);
    }

    public void tick(Minecraft mc) {
        Waypoints.tick(mc);
        if (addKey == null) return;
        while (addKey.consumeClick()) {
            if (!enabled() || mc.player == null || mc.screen != null) continue;
            Waypoint w = Waypoints.addHere();
            Keys.actionBar(w == null ? "Couldn't add a waypoint here" : "Added " + w.name() + " (" + w.x + ", " + w.y + ", " + w.z + ")");
        }
        while (listKey.consumeClick()) {
            if (enabled() && mc.player != null && mc.screen == null) mc.setScreen(WaypointsScreen.waypoints(null));
        }
    }

    /** Draws a marker for every shown waypoint of this dimension that's in front of the camera. */
    public void drawMarkers(GuiGraphics ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled() || mc.player == null || mc.level == null || Waypoints.list().isEmpty()) return;
        Camera cam = CameraView.camera();
        if (cam == null || !cam.isInitialized()) return;
        Vec3 c = CameraView.position(cam);
        float yaw = CameraView.yaw(cam), pitch = CameraView.pitch(cam);
        double fov = lastFov > 1f ? lastFov : 70f;
        String dim = CameraView.dimension();
        int sw = ctx.guiWidth(), sh = ctx.guiHeight();
        List<double[]> shown = new ArrayList<>(); // {screenX, screenY, distance, index}
        List<Waypoint> all = Waypoints.list();
        for (int i = 0; i < all.size(); i++) {
            Waypoint w = all.get(i);
            if (!w.visible() || !w.dimension.equals(dim)) continue;
            double d = w.distanceTo(mc.player.getX(), mc.player.getY(), mc.player.getZ());
            if (maxDistance.get() > 0 && d > maxDistance.get()) continue;
            double[] p = Projection.project(c.x, c.y, c.z, yaw, pitch, fov, w.x + 0.5, w.y + 1.0, w.z + 0.5, sw, sh);
            if (p == null || p[0] < -50 || p[0] > sw + 50 || p[1] < -50 || p[1] > sh + 50) continue;
            shown.add(new double[] {p[0], p[1], d, i});
        }
        shown.sort(Comparator.comparingDouble((double[] a) -> a[2]).reversed()); // near ones on top
        Font font = mc.font;
        float s = labelScale.get();
        for (double[] p : shown) {
            Waypoint w = all.get((int) p[3]);
            String text = showDistance.get() ? w.name() + " (" + Projection.distance(p[2]) + ")" : w.name();
            Gfx.push(ctx);
            Gfx.translate(ctx, (float) p[0], (float) p[1]);
            Gfx.scale(ctx, s);
            marker(ctx, w.color());
            int tw = font.width(text);
            ctx.fill(-tw / 2 - 2, -19, tw / 2 + 3, -8, 0x88000000);
            ctx.drawString(font, text, -tw / 2, -17, 0xFFFFFFFF, true);
            Gfx.pop(ctx);
        }
    }

    /** Small diamond with a dark edge, centred on 0,0. */
    private static void marker(GuiGraphics ctx, int color) {
        for (int y = -5; y <= 5; y++) {
            int h = 5 - Math.abs(y);
            ctx.fill(-h, y, h + 1, y + 1, 0xFF000000);
        }
        for (int y = -4; y <= 4; y++) {
            int h = 4 - Math.abs(y);
            ctx.fill(-h, y, h + 1, y + 1, color);
        }
    }
}
