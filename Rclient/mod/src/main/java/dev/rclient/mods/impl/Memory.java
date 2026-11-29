package dev.rclient.mods.impl;

import dev.rclient.mods.HudFormat;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

/** Java memory used by the game. */
public final class Memory extends TextHudMod {
    public Memory() { super("memory", "Memory Usage", false); }

    @Override public String glyph() { return "MB"; }

    @Override public String description() { return "Memory the game is using."; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_RIGHT, 4, 46, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        Runtime r = Runtime.getRuntime();
        return List.of(HudFormat.memory(r.totalMemory() - r.freeMemory(), r.maxMemory()));
    }
}
