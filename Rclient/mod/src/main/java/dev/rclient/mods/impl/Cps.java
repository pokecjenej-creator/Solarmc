package dev.rclient.mods.impl;

import dev.rclient.mods.ClickCounter;
import dev.rclient.mods.Category;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.Setting;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

/** Mouse clicks per second (only counted; input is never changed). */
public final class Cps extends TextHudMod {
    public final Setting.Bool right = add(new Setting.Bool("right", "Show right clicks", true));

    public Cps() { super("cps", "CPS", Category.PVP, false); }

    @Override public String glyph() { return "CPS"; }

    @Override public String description() { return "Your clicks per second."; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP, 0, 18, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        long now = System.currentTimeMillis();
        int l = preview ? 9 : ClickCounter.LEFT.cps(now), r = preview ? 4 : ClickCounter.RIGHT.cps(now);
        return List.of(right.get() ? l + " | " + r + " CPS" : l + " CPS");
    }
}
