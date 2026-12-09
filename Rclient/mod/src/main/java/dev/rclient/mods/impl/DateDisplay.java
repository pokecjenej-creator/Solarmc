package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudExtras;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.time.LocalDate;
import java.util.List;

/** Today's date from your computer. */
public final class DateDisplay extends TextHudMod {
    public DateDisplay() { super("calendar", "Calendar", Category.HUD, true, false); }

    @Override public String description() { return "Today's date, from your computer."; }

    @Override public String glyph() { return "DATE"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_RIGHT, 4, 44, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        return List.of(HudExtras.calendar(LocalDate.now()));
    }
}
