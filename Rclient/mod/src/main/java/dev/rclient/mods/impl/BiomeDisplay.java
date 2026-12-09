package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudExtras;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

/** The biome you are standing in. */
public final class BiomeDisplay extends TextHudMod {
    public BiomeDisplay() { super("biome", "Biome", Category.HUD, true, false); }

    @Override public String description() { return "The biome you are standing in."; }

    @Override public String glyph() { return "BIO"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_LEFT, 4, 100, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview) return List.of("Cherry Grove");
        return List.of(HudExtras.biomeName(mc.level.getBiome(mc.player.blockPosition()).getRegisteredName()));
    }
}
