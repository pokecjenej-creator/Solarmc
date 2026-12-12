package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.Setting;
import dev.rclient.mods.SolarMods;
import dev.rclient.mods.SurvivalInfo;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

/** A friendly note to rest your eyes after a long time playing. */
public final class BreakReminder extends TextHudMod {
    public final Setting.Int minutes = add(new Setting.Int("minutes", "Every (minutes)", 60, 15, 240));

    public BreakReminder() { super("breakreminder", "Break Time", Category.MECHANIC, true, false); }

    @Override public String description() { return "Reminds you to take a short break now and then."; }

    @Override public String glyph() { return "ZZZ"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP, 0, 24, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview) return List.of("Time for a short break? You've played " + minutes.get() + " min.");
        long played = SolarMods.SESSION_TIME.played(System.currentTimeMillis());
        if (!SurvivalInfo.breakDue(played, minutes.get())) return List.of();
        return List.of("Time for a short break? You've played " + played / 60_000 + " min.");
    }
}
