package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.SurvivalInfo;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

/** How long until night falls, or until the sun comes up. */
public final class DayNightTimer extends TextHudMod {
    public DayNightTimer() { super("daynight", "Day/Night", Category.HUD, true, false); }

    @Override public String description() { return "Real time left until night, or until morning."; }

    @Override public String glyph() { return "D/N"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_RIGHT, 4, 110, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview) return List.of(SurvivalInfo.dayNight(6000));
        //? if >=26.1 {
        /*return List.of(SurvivalInfo.dayNight(mc.level.getOverworldClockTime()));
        *///?} else {
        return List.of(SurvivalInfo.dayNight(mc.level.getDayTime()));
        //?}
    }
}
