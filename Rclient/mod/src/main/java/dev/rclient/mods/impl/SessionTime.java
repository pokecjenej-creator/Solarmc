package dev.rclient.mods.impl;

import dev.rclient.mods.HudFormat;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

/** How long you have been in this world or on this server. */
public final class SessionTime extends TextHudMod {
    private long joined;

    public SessionTime() { super("sessiontime", "Session Time", dev.rclient.mods.Category.HUD, true, false); }

    @Override public String glyph() { return "ST"; }

    @Override public String description() { return "Time since you joined the world or server."; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_RIGHT, 4, 74, 1f); }

    /** Called when you join a world or server. */
    public void joined(long now) { joined = now; }

    /** Milliseconds since you joined, 0 outside a world. */
    public long played(long now) { return joined == 0 ? 0 : now - joined; }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview || joined == 0) return List.of("Session: " + HudFormat.duration(preview ? 1_547_000 : 0));
        return List.of("Session: " + HudFormat.duration(System.currentTimeMillis() - joined));
    }
}
