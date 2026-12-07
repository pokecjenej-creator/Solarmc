package dev.rclient.mods.impl;

import dev.rclient.mods.HudFormat;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

/** The in-game day you are on. */
public final class DayCounter extends TextHudMod {
    public DayCounter() { super("daycounter", "Day Counter", dev.rclient.mods.Category.HUD, true, false); }

    @Override public String glyph() { return "DAY"; }

    @Override public String description() { return "Which Minecraft day it is in this world."; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_LEFT, 4, 88, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview) return List.of(HudFormat.day(24000L * 11 + 6000));
        //? if >=26.1 {
        /*return List.of(HudFormat.day(mc.level.getOverworldClockTime()));
        *///?} else {
        return List.of(HudFormat.day(mc.level.getDayTime()));
        //?}
    }
}
