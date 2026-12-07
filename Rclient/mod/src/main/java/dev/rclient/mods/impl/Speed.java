package dev.rclient.mods.impl;

import dev.rclient.mods.HudFormat;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.Setting;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** How fast you move across the ground. */
public final class Speed extends TextHudMod {
    public enum Unit { METERS_PER_SECOND, KILOMETERS_PER_HOUR }

    public final Setting.Choice<Unit> unit = add(new Setting.Choice<>("unit", "Unit", Unit.METERS_PER_SECOND));

    public Speed() { super("speed", "Speed", dev.rclient.mods.Category.HUD, true, false); }

    @Override public String glyph() { return "M/S"; }

    @Override public String description() { return "How fast you are moving."; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_RIGHT, 4, 60, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        boolean kmh = unit.get() == Unit.KILOMETERS_PER_HOUR;
        if (preview) return List.of(HudFormat.speed(0.2806, 0, kmh));
        Vec3 d = mc.player.getDeltaMovement();
        return List.of(HudFormat.speed(d.x, d.z, kmh));
    }
}
