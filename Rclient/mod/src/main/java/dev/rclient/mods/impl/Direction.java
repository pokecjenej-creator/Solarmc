package dev.rclient.mods.impl;

import dev.rclient.mods.HudFormat;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.Setting;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

/** The direction you are facing. */
public final class Direction extends TextHudMod {
    public final Setting.Bool degrees = add(new Setting.Bool("degrees", "Show degrees", true));

    public Direction() { super("direction", "Direction HUD", false); }

    @Override public String description() { return "Compass direction you are facing."; }

    @Override public String glyph() { return "N"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP, 0, 4, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        float yaw = preview ? 180f : mc.player.getYRot();
        String s = HudFormat.compassShort(yaw);
        return List.of(degrees.get() ? s + " " + HudFormat.degrees(yaw) + "°" : s);
    }
}
