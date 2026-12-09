package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudExtras;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

/** The chunk you are in and your spot inside it (handy for farms and chunk borders). */
public final class ChunkPosition extends TextHudMod {
    public ChunkPosition() { super("chunk", "Chunk Position", Category.HUD, true, false); }

    @Override public String description() { return "The chunk you are in and where you are inside it."; }

    @Override public String glyph() { return "CHK"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_LEFT, 4, 112, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview) return List.of(HudExtras.chunk(195, -55));
        var p = mc.player.blockPosition();
        return List.of(HudExtras.chunk(p.getX(), p.getZ()));
    }
}
