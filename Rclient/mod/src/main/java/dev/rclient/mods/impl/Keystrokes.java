package dev.rclient.mods.impl;

import dev.rclient.mods.Category;
import dev.rclient.mods.ClickCounter;
import dev.rclient.mods.HudMod;
import dev.rclient.mods.HudPosition;
import dev.rclient.mods.Setting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Movement keys, mouse buttons and the space bar, lit while held (your own bindings' names). */
public final class Keystrokes extends HudMod {
    private static final int KEY = 22, GAP = 2, W = KEY * 3 + GAP * 2;

    public final Setting.Bool showCps = add(new Setting.Bool("showCps", "Show CPS on mouse keys", true));
    public final Setting.Bool showSpace = add(new Setting.Bool("showSpace", "Show space bar", true));
    public final Setting.Color pressedColor = add(new Setting.Color("pressedColor", "Pressed color", 0xFFFFC400));
    public final Setting.Color keyColor = add(new Setting.Color("keyColor", "Key color", 0x80000000));

    public Keystrokes() { super("keystrokes", "Keystrokes", Category.PVP, false, false); }

    @Override public String description() { return "Shows the keys and mouse buttons you are pressing."; }

    @Override public String glyph() { return "WASD"; }

    @Override public HudPosition defaultPosition() { return new HudPosition(HudPosition.Anchor.BOTTOM_RIGHT, 4, 4, 1f); }

    @Override public int width() { return W; }

    @Override public int height() { return KEY * 3 + GAP * 2 + (showSpace.get() ? GAP + 10 : 0); }

    @Override
    public void draw(GuiGraphics ctx, boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        Options o = mc.options;
        boolean live = !preview && mc.player != null;
        key(ctx, mc, KEY + GAP, 0, KEY, KEY, label(o.keyUp, "W"), live ? o.keyUp.isDown() : preview, null);
        key(ctx, mc, 0, KEY + GAP, KEY, KEY, label(o.keyLeft, "A"), live && o.keyLeft.isDown(), null);
        key(ctx, mc, KEY + GAP, KEY + GAP, KEY, KEY, label(o.keyDown, "S"), live && o.keyDown.isDown(), null);
        key(ctx, mc, (KEY + GAP) * 2, KEY + GAP, KEY, KEY, label(o.keyRight, "D"), live && o.keyRight.isDown(), null);
        int half = (W - GAP) / 2, y = (KEY + GAP) * 2;
        long now = System.currentTimeMillis();
        String lc = showCps.get() ? (preview ? 9 : ClickCounter.LEFT.cps(now)) + " CPS" : null;
        String rc = showCps.get() ? (preview ? 4 : ClickCounter.RIGHT.cps(now)) + " CPS" : null;
        key(ctx, mc, 0, y, half, KEY, "LMB", live ? o.keyAttack.isDown() : preview, lc);
        key(ctx, mc, W - half, y, half, KEY, "RMB", live && o.keyUse.isDown(), rc);
        if (showSpace.get()) {
            int sy = y + KEY + GAP;
            boolean down = live && o.keyJump.isDown();
            ctx.fill(0, sy, W, sy + 10, down ? pressedColor.get() : keyColor.get());
            ctx.fill(W / 2 - 12, sy + 4, W / 2 + 12, sy + 6, down ? 0xFF000000 : 0xFFFFFFFF);
        }
    }

    private static String label(KeyMapping k, String fallback) {
        String s = k.getTranslatedKeyMessage().getString();
        return s.isEmpty() || s.length() > 3 ? fallback : s;
    }

    private void key(GuiGraphics ctx, Minecraft mc, int x, int y, int w, int h, String text, boolean down, String sub) {
        Font font = mc.font;
        ctx.fill(x, y, x + w, y + h, down ? pressedColor.get() : keyColor.get());
        int color = down ? 0xFF000000 : 0xFFFFFFFF;
        if (sub == null) {
            ctx.drawString(font, text, x + (w - font.width(text)) / 2, y + (h - 8) / 2, color, false);
            return;
        }
        ctx.drawString(font, text, x + (w - font.width(text)) / 2, y + 3, color, false);
        Gfx2.small(ctx, font, sub, x + w / 2, y + 13, color);
    }

    /** Half-size centred text. */
    private static final class Gfx2 {
        static void small(GuiGraphics ctx, Font font, String s, int cx, int y, int color) {
            dev.rclient.compat.Gfx.push(ctx);
            dev.rclient.compat.Gfx.translate(ctx, cx, y);
            dev.rclient.compat.Gfx.scale(ctx, 0.5f);
            ctx.drawString(font, s, -font.width(s) / 2, 0, color, false);
            dev.rclient.compat.Gfx.pop(ctx);
        }
    }
}
