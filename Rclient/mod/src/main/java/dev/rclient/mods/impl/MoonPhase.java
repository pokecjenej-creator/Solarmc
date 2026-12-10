package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.SurvivalInfo;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

/** Tonight's moon: full, crescent, new... */
public final class MoonPhase extends TextHudMod {
    public MoonPhase() { super("moonphase", "Moon Phase", Category.HUD, true, false); }

    @Override public String description() { return "Which moon is in the sky tonight."; }

    @Override public String glyph() { return "MOON"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_RIGHT, 4, 92, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview) return List.of(SurvivalInfo.moonPhase(0));
        //? if >=26.1 {
        /*return List.of(SurvivalInfo.moonPhase(mc.level.getOverworldClockTime()));
        *///?} else {
        return List.of(SurvivalInfo.moonPhase(mc.level.getDayTime()));
        //?}
    }
}
