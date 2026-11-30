package dev.rclient.mods.impl;

import dev.rclient.mods.HudPosition;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

public final class Fps extends TextHudMod {
    public Fps() { super("fps", "FPS", false); }

    @Override public String glyph() { return "FPS"; }

    @Override public String description() { return "Frames per second."; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_RIGHT, 4, 4, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        return List.of(mc.getFps() + " FPS");
    }
}
