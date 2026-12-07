package dev.rclient.mods.impl;

import dev.rclient.mods.HudPosition;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

/** Players in the tab list. */
public final class PlayerCount extends TextHudMod {
    public PlayerCount() { super("playercount", "Player Count", dev.rclient.mods.Category.HUD, true, false); }

    @Override public String glyph() { return "PC"; }

    @Override public String description() { return "How many players the tab list shows."; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_LEFT, 4, 74, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview || mc.getConnection() == null) return List.of("Players: 24");
        return List.of("Players: " + mc.getConnection().getOnlinePlayers().size());
    }
}
