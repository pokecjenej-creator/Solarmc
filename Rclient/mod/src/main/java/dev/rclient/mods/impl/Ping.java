package dev.rclient.mods.impl;

import dev.rclient.mods.HudPosition;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.List;

/** Your latency to the server, as the server reports it in the tab list. */
public final class Ping extends TextHudMod {
    public Ping() { super("ping", "Ping", false); }

    @Override public String glyph() { return "MS"; }

    @Override public String description() { return "Your ping to the server (from the tab list)."; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_RIGHT, 4, 18, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview) return List.of("42 ms");
        if (mc.getConnection() == null || mc.hasSingleplayerServer()) return List.of("- ms");
        PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return List.of(info == null ? "- ms" : info.getLatency() + " ms");
    }
}
