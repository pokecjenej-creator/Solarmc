package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudExtras;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.Setting;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

/** The time of day in your Minecraft world (sunrise 06:00, noon 12:00). */
public final class WorldTime extends TextHudMod {
    public final Setting.Bool twelveHour = add(new Setting.Bool("twelveHour", "12-hour clock", false));

    public WorldTime() { super("worldtime", "World Time", Category.HUD, true, false); }

    @Override public String description() { return "The time of day in your Minecraft world."; }

    @Override public String glyph() { return "SUN"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_RIGHT, 4, 56, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview) return List.of(HudExtras.worldTime(6000, twelveHour.get()));
        //? if >=26.1 {
        /*return List.of(HudExtras.worldTime(mc.level.getOverworldClockTime(), twelveHour.get()));
        *///?} else {
        return List.of(HudExtras.worldTime(mc.level.getDayTime(), twelveHour.get()));
        //?}
    }
}
