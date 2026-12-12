package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudExtras;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.time.LocalDate;
import java.util.List;

/** Days left until Christmas Eve. */
public final class ChristmasCountdown extends TextHudMod {
    public ChristmasCountdown() { super("christmas", "Christmas Countdown", Category.HUD, true, false); }

    @Override public String description() { return "How many days are left until Christmas."; }

    @Override public String glyph() { return "XMAS"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP, 0, 4, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        return List.of(HudExtras.christmas(LocalDate.now()));
    }
}
