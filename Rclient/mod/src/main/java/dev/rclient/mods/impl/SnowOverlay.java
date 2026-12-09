package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudExtras;
import dev.rclient.mods.Setting;
import dev.rclient.mods.SolarMod;
import net.minecraft.client.gui.GuiGraphics;

import java.time.LocalDate;

/** Soft snowflakes drifting down over your screen. Just for fun, drawn under the HUD widgets. */
public final class SnowOverlay extends SolarMod {
    public final Setting.Int amount = add(new Setting.Int("amount", "Snowflakes", 60, 10, 200));
    public final Setting.Int opacity = add(new Setting.Int("opacity", "Opacity (%)", 55, 10, 100));
    public final Setting.Bool decemberOnly = add(new Setting.Bool("decemberOnly", "Only in December", false));

    public SnowOverlay() { super("snow", "Snow Overlay", Category.HUD, true, false); }

    @Override public String description() { return "Snowflakes drifting down over your screen."; }

    @Override public String glyph() { return "SNOW"; }

    public void draw(GuiGraphics ctx) {
        if (decemberOnly.get() && LocalDate.now().getMonthValue() != 12) return;
        int w = ctx.guiWidth(), h = ctx.guiHeight();
        long t = System.currentTimeMillis();
        int alpha = Math.round(opacity.get() * 2.55f);
        for (int i = 0; i < amount.get(); i++) {
            float[] p = HudExtras.flake(i, t, w, h);
            int size = i % 5 == 0 ? 2 : 1;
            int a = i % 3 == 0 ? alpha : alpha * 3 / 4;
            int x = Math.round(p[0]), y = Math.round(p[1]);
            ctx.fill(x, y, x + size, y + size, a << 24 | 0xF4FAFF);
        }
    }
}
