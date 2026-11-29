package dev.rclient.mods.impl;

import dev.rclient.mods.HudFormat;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.Setting;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.time.LocalTime;
import java.util.List;

/** Your computer's time. */
public final class Clock extends TextHudMod {
    public enum Format { H24, H12 }

    public final Setting.Choice<Format> format = add(new Setting.Choice<>("format", "Format", Format.H24));

    public Clock() { super("clock", "Clock", false); }

    @Override public String glyph() { return "12:00"; }

    @Override public String description() { return "Real-world time from your computer."; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_RIGHT, 4, 32, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        return List.of(HudFormat.clock(LocalTime.now(), format.get() == Format.H12));
    }
}
