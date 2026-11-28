package dev.rclient.mods;

import java.util.List;

/** Defaults applied only when solar-mods.json doesn't exist yet. */
public final class FirstRun {
    private FirstRun() {}

    /** With PolyCrosshair installed, Solar's Crosshair starts off so two crosshairs never draw. */
    public static void apply(List<? extends SolarMod> mods, boolean polyCrosshairLoaded) {
        if (!polyCrosshairLoaded) return;
        for (SolarMod m : mods) if (m.id.equals("crosshair")) m.setEnabled(false);
    }
}
