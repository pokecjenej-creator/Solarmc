package dev.rclient.mods.impl;

import dev.rclient.mods.HudPosition;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

/** The address of the server you are on (Singleplayer in your own worlds). */
public final class ServerAddress extends TextHudMod {
    public ServerAddress() { super("serveraddress", "Server Address", dev.rclient.mods.Category.HUD, true, false); }

    @Override public String glyph() { return "IP"; }

    @Override public String description() { return "The server you are playing on."; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_LEFT, 4, 60, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview) return List.of("play.solarmc.fun");
        if (mc.hasSingleplayerServer() || mc.getCurrentServer() == null) return List.of("Singleplayer");
        return List.of(mc.getCurrentServer().ip);
    }
}
