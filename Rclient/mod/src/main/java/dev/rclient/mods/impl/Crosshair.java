package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.CrosshairShape;
import dev.rclient.mods.Setting;
import dev.rclient.mods.SolarMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.HitResult;

/**
 * Custom crosshair drawn in place of the vanilla one, only where vanilla would draw one (first person, not on the
 * debug screen; in spectator mode only when looking at an entity).
 */
public final class Crosshair extends SolarMod {
    public final Setting.Choice<CrosshairShape.Style> style = add(new Setting.Choice<>("style", "Style", CrosshairShape.Style.PLUS_GAP));
    public final Setting.Int size = add(new Setting.Int("size", "Size", 4, 1, 20));
    public final Setting.Int gap = add(new Setting.Int("gap", "Gap", 2, 0, 10));
    public final Setting.Int thickness = add(new Setting.Int("thickness", "Thickness", 1, 1, 5));
    public final Setting.Color color = add(new Setting.Color("color", "Color", 0xFFFFFFFF));
    public final Setting.Bool outline = add(new Setting.Bool("outline", "Outline", true));
    public final Setting.Color outlineColor = add(new Setting.Color("outlineColor", "Outline color", 0xFF000000));
    public final Setting.Bool centreDot = add(new Setting.Bool("centerDot", "Center dot", false));
    public final Setting.Bool hideThirdPerson = add(new Setting.Bool("hideThirdPerson", "Hide in third person", true));

    public Crosshair() { super("crosshair", "Crosshair", Category.PVP, false, true); }

    @Override public String description() { return "Your own crosshair: style, size, gap, color and outline."; }

    @Override public String glyph() { return "+"; }

    /** True when the Solar crosshair is drawn instead of the vanilla one (the debug screen keeps vanilla's axes). */
    public boolean replacesVanilla() {
        return enabled() && !Minecraft.getInstance().getDebugOverlay().showDebugScreen();
    }

    /** Draws at the screen centre if vanilla would show a crosshair now. */
    public void drawAtCentre(GuiGraphics ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null) return;
        if (hideThirdPerson.get() && !mc.options.getCameraType().isFirstPerson()) return;
        if (mc.gameMode.getPlayerMode() == GameType.SPECTATOR
                && (mc.hitResult == null || mc.hitResult.getType() != HitResult.Type.ENTITY)) return;
        drawAt(ctx, (ctx.guiWidth() - 1) / 2, (ctx.guiHeight() - 1) / 2);
    }

    /** Draws the crosshair centred on cx, cy (also used by the options preview). */
    public void drawAt(GuiGraphics ctx, int cx, int cy) {
        var rects = CrosshairShape.rects(style.get(), size.get(), gap.get(), thickness.get(), centreDot.get());
        if (outline.get()) {
            for (int[] r : rects) ctx.fill(cx + r[0] - 1, cy + r[1] - 1, cx + r[2] + 1, cy + r[3] + 1, outlineColor.get());
        }
        for (int[] r : rects) ctx.fill(cx + r[0], cy + r[1], cx + r[2], cy + r[3], color.get());
    }
}
