package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudExtras;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.Setting;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.List;

/** How far away your last hit landed (eye to the target's hit box). Display only: fed by ComboAttackMixin. */
public final class ReachDisplay extends TextHudMod {
    private static volatile double last = -1;
    private static volatile long lastAt;

    public final Setting.Int hideAfter = add(new Setting.Int("hideAfter", "Hide after (seconds, 0 = never)", 5, 0, 60));

    public ReachDisplay() { super("reach", "Reach Display", Category.PVP, true, false); }

    @Override public String description() { return "How far away your last hit landed, in blocks."; }

    @Override public String glyph() { return "3.0"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP, 0, 44, 1f); }

    /** Your attack on an entity (called before the attack is sent; nothing is changed). */
    public static void hit(Player player, Entity target) {
        AABB b = target.getBoundingBox();
        var eye = player.getEyePosition();
        last = HudExtras.reach(eye.x, eye.y, eye.z, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
        lastAt = System.currentTimeMillis();
    }

    private boolean fresh() {
        int s = hideAfter.get();
        return last >= 0 && (s == 0 || System.currentTimeMillis() - lastAt < s * 1000L);
    }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        if (preview) return List.of(HudExtras.reachText(2.87));
        return List.of(fresh() ? HudExtras.reachText(last) : "No hits");
    }

    @Override public int width() { return previewing || fresh() ? super.width() : 0; }

    @Override public int height() { return previewing || fresh() ? super.height() : 0; }

    @Override
    public void draw(GuiGraphics ctx, boolean preview) {
        if (preview || fresh()) super.draw(ctx, preview);
    }
}
