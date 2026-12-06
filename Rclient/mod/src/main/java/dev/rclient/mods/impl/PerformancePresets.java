package dev.rclient.mods.impl;

import dev.rclient.RClient;
import dev.rclient.compat.Toasts;
import dev.rclient.mods.Category;
import dev.rclient.mods.PerformancePreset;
import dev.rclient.mods.SolarMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;

import java.util.Locale;

/**
 * Performance presets: "Max FPS", "Balanced" and "Quality" buttons that set the vanilla video options once. Nothing is
 * kept or enforced afterwards, so every option stays yours to change in Options > Video Settings.
 */
public final class PerformancePresets extends SolarMod {
    public PerformancePresets() {
        super("performance", "Performance Presets", Category.MECHANIC, true, true);
        for (PerformancePreset p : PerformancePreset.ALL) {
            addAction(new Action(p.name().toLowerCase(Locale.ROOT).replace(' ', '_'), p.name(), "Apply", p.summary(), () -> apply(p)));
        }
    }

    @Override public String description() { return "One-click video settings. You can still change any setting by hand."; }

    @Override public String glyph() { return "FPS"; }

    @Override public boolean hasSwitch() { return false; }

    /** Sets the vanilla video options of a preset (on the client thread) and saves options.txt. */
    public static void apply(PerformancePreset p) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            try {
                set(mc.options, p);
                mc.options.save();
                Toasts.show("Performance preset: " + p.name(), p.summary());
            } catch (RuntimeException e) {
                RClient.LOG.warn("Couldn't apply the {} preset: {}", p.name(), e.toString());
            }
        });
    }

    private static void set(Options o, PerformancePreset p) {
        //? if >=1.21.11 {
        /*// the vanilla graphics preset would also change mipmaps (a resource reload): mark it Custom and set the parts
        setEnum(o.graphicsPreset(), "CUSTOM");
        o.cutoutLeaves().set(p.fancy());
        if (!p.fancy()) o.improvedTransparency().set(false);
        o.weatherRadius().set(PerformancePreset.clamp(p.weatherRadius(), 3, 10));
        o.cloudRange().set(PerformancePreset.clamp(p.cloudRange(), 2, 128));
        *///?} else {
        // Fabulous stays Fabulous on Quality; the other presets go Fast
        if (!p.fancy() || !"FABULOUS".equals(o.graphicsMode().get().name())) setEnum(o.graphicsMode(), p.fancy() ? "FANCY" : "FAST");
        //?}
        o.renderDistance().set(PerformancePreset.clamp(p.renderDistance(), 2, 16));
        o.simulationDistance().set(PerformancePreset.clamp(p.simulationDistance(), 5, 16));
        setEnum(o.cloudStatus(), p.clouds());
        setEnum(o.particles(), p.particles());
        o.entityShadows().set(p.entityShadows());
        o.ambientOcclusion().set(p.smoothLighting());
        o.biomeBlendRadius().set(PerformancePreset.clamp(p.biomeBlend(), 0, 7));
        o.entityDistanceScaling().set(p.entityDistance());
    }

    /** Sets an enum option by constant name, without naming its class (some moved package between versions). */
    private static <E extends Enum<E>> void setEnum(OptionInstance<E> option, String name) {
        E current = option.get();
        for (E e : current.getDeclaringClass().getEnumConstants()) {
            if (e.name().equals(name)) {
                option.set(e);
                return;
            }
        }
    }
}
