package dev.rclient.mods.impl;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rclient.compat.Keys;
import dev.rclient.mods.Category;
import dev.rclient.mods.FirstRun;
import dev.rclient.mods.Setting;
import dev.rclient.mods.SolarMod;
import dev.rclient.mods.ZoomMath;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Hold the zoom key (C, change it in Controls under Solar Client) to zoom in. The field of view is divided by the zoom
 * in ZoomFovMixin; ZoomMouseMixin takes the scroll wheel and lowers the mouse speed while zoomed.
 */
public final class Zoom extends SolarMod {
    public final Setting.Float level = add(new Setting.Float("level", "Zoom level", 4f, 2f, 10f));
    public final Setting.Bool scroll = add(new Setting.Bool("scroll", "Scroll to change zoom", true));
    public final Setting.Bool smooth = add(new Setting.Bool("smooth", "Smooth zoom", true));
    public final Setting.Bool lowerSensitivity = add(new Setting.Bool("lowerSensitivity", "Slower mouse while zoomed", true));

    private KeyMapping key;
    private float scrollMul = 1f, current = 1f;
    private long lastNanos;

    public Zoom() { super("zoom", "Zoom", Category.MECHANIC, true, true); }

    @Override public String description() { return "Hold " + Keys.name(key) + " to zoom in."; }

    @Override public String glyph() { return "Z"; }

    /** Default C; unbound when another zoom mod (Zoomify, Ok Zoomer, ...) is installed, so the keys never clash. */
    public void registerKey() {
        boolean other = FirstRun.anyLoaded(FirstRun.ZOOM_MODS, FabricLoader.getInstance()::isModLoaded);
        key = Keys.register("key.rclient.zoom", other ? Keys.UNBOUND : InputConstants.KEY_C);
    }

    /** The zoom key is held in game with the mod on. */
    public boolean held() {
        Minecraft mc = Minecraft.getInstance();
        return enabled() && mc.player != null && mc.screen == null && Keys.held(key);
    }

    /** Field of view after zooming; called once per frame with the world's field of view. */
    public float apply(float fov) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0f : (now - lastNanos) / 1e9f;
        lastNanos = now;
        boolean h = held();
        if (!h) scrollMul = 1f;
        float target = h ? Math.max(1f, Math.min(ZoomMath.MAX, level.get() * scrollMul)) : 1f;
        current = smooth.get() ? ZoomMath.approach(current, target, dt) : target;
        if (!enabled()) current = 1f;
        return current <= 1.0001f ? fov : fov / current;
    }

    /** Mouse turn speed multiplier (below 1 while zoomed with the option on). */
    public double sensitivity() {
        return enabled() && lowerSensitivity.get() && current > 1.0001f ? 1.0 / current : 1.0;
    }

    /** Scroll wheel while zooming: changes the zoom and returns true (the hotbar doesn't move). */
    public boolean onScroll(double wheel) {
        if (!scroll.get() || !held()) return false;
        scrollMul = ZoomMath.scroll(level.get(), scrollMul, wheel);
        return true;
    }
}
