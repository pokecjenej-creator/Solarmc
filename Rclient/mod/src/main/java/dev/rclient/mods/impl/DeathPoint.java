package dev.rclient.mods.impl;

import dev.rclient.compat.CameraView;
import dev.rclient.mods.Category;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.SurvivalInfo;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;

import java.util.List;

/** Where you last died, so you can go back for your things. */
public final class DeathPoint extends TextHudMod {
    private String text;
    private boolean wasDead;

    public DeathPoint() { super("deathpoint", "Death Point", Category.MECHANIC, true, false); }

    @Override public String description() { return "Shows where you last died."; }

    @Override public String glyph() { return "RIP"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP_LEFT, 4, 92, 1f); }

    /** Every client tick: remembers the spot the moment you die. */
    public void tick(Minecraft mc) {
        boolean dead = mc.player != null && mc.player.isDeadOrDying();
        if (dead && !wasDead) {
            text = SurvivalInfo.deathText(mc.player.getX(), mc.player.getY(), mc.player.getZ(), CameraView.dimension());
        }
        wasDead = dead;
    }

    /** Leaving the world forgets the spot (it belongs to that world). */
    public void reset() { text = null; wasDead = false; }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview) return List.of("Death: 120 64 -340");
        return text == null ? List.of() : List.of(text);
    }
}
