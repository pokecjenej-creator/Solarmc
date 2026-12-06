package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.ComboTracker;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.Setting;
import dev.rclient.mods.TextHudMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/** Combo counter: melee hits you landed in a row (see {@link ComboTracker}). Display only. */
public final class ComboCounter extends TextHudMod {
    /** Fed by ComboMixin (your attacks and the server's damage events). */
    public static final ComboTracker TRACKER = new ComboTracker();

    public final Setting.Bool hideWhenNone = add(new Setting.Bool("hideWhenNone", "Hide with no combo", false));

    public ComboCounter() { super("combo", "Combo Counter", Category.PVP, true, false); }

    @Override public String description() { return "How many hits you landed in a row."; }

    @Override public String glyph() { return "CMB"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.TOP, 0, 32, 1f); }

    @Override
    protected List<String> lines(Minecraft mc, boolean preview) {
        int n = preview ? 3 : TRACKER.combo(System.currentTimeMillis());
        return List.of(n == 0 ? "No combo" : n + " Combo");
    }

    @Override public int width() { return showing() ? super.width() : 0; }

    @Override public int height() { return showing() ? super.height() : 0; }

    @Override
    public void draw(GuiGraphics ctx, boolean preview) {
        if (preview || showing()) super.draw(ctx, preview);
    }

    private boolean showing() {
        return previewing || !hideWhenNone.get() || TRACKER.combo(System.currentTimeMillis()) > 0;
    }
}
