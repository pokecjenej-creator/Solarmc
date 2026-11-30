package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.HudMod;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.ArrayList;
import java.util.List;

/** Your active potion effects with level and time left (a colour chip in the effect's colour). */
public final class PotionEffects extends HudMod {
    private static final int ROW = 11;
    private static final String[] ROMAN = {"", " II", " III", " IV", " V", " VI", " VII", " VIII", " IX", " X"};

    public final Setting.Bool background = add(new Setting.Bool("background", "Background", true));
    public final Setting.Color textColor = add(new Setting.Color("textColor", "Text color", 0xFFFFFFFF));

    public PotionEffects() { super("potioneffects", "Potion Effects", Category.PVP, false, false); }

    @Override public String description() { return "Active potion effects and time left."; }

    @Override public String glyph() { return "Fx"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.LEFT, 4, 0, 1f); }

    private record Row(String text, int color) {}

    private List<Row> rows(boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        List<Row> l = new ArrayList<>();
        if (preview || mc.player == null) {
            l.add(new Row("Speed II  1:30", 0xFF33EBFF));
            l.add(new Row("Strength  0:45", 0xFFFFC700));
            return l;
        }
        for (MobEffectInstance e : mc.player.getActiveEffects()) {
            MobEffect effect = e.getEffect().value();
            int amp = e.getAmplifier();
            String level = amp >= 0 && amp < ROMAN.length ? ROMAN[amp] : " " + (amp + 1);
            String time = e.isInfiniteDuration() ? "**:**" : time(e.getDuration());
            l.add(new Row(effect.getDisplayName().getString() + level + "  " + time, effect.getColor() | 0xFF000000));
        }
        return l;
    }

    private static String time(int ticks) {
        int s = ticks / 20;
        return s / 60 + ":" + String.format("%02d", s % 60);
    }


    @Override
    public int width() {
        Font font = Minecraft.getInstance().font;
        int w = 0;
        for (Row r : rows(previewing)) w = Math.max(w, font.width(r.text));
        return w + 16;
    }

    @Override
    public int height() { return Math.max(ROW, rows(previewing).size() * ROW) + 4; }

    @Override
    public void draw(GuiGraphics ctx, boolean preview) {
        Font font = Minecraft.getInstance().font;
        List<Row> rows = rows(preview);
        if (rows.isEmpty() && !preview) return;
        if (background.get()) ctx.fill(0, 0, width(), height(), 0x66000000);
        int y = 3;
        for (Row r : rows) {
            ctx.fill(3, y, 10, y + 7, r.color);
            ctx.drawString(font, r.text, 13, y, textColor.get(), true);
            y += ROW;
        }
    }
}
