package dev.rclient.mods;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/** A HUD widget made of text lines in a small box, with the shared text options (background, colour, shadow, brackets). */
public abstract class TextHudMod extends HudMod {
    private static final int PAD = 3, LINE = 10;

    public final Setting.Bool background = add(new Setting.Bool("background", "Background", true));
    public final Setting.Color textColor = add(new Setting.Color("textColor", "Text color", 0xFFFFFFFF));
    public final Setting.Bool shadow = add(new Setting.Bool("shadow", "Text shadow", true));
    public final Setting.Bool brackets = add(new Setting.Bool("brackets", "Brackets", false));

    protected TextHudMod(String id, String name, boolean defaultEnabled) {
        this(id, name, Category.HUD, defaultEnabled);
    }

    protected TextHudMod(String id, String name, Category category, boolean defaultEnabled) {
        this(id, name, category, false, defaultEnabled);
    }

    protected TextHudMod(String id, String name, Category category, boolean isNew, boolean defaultEnabled) {
        super(id, name, category, isNew, defaultEnabled);
    }

    /** The text to show; {@code preview} means sample values (no world, or the HUD editor). */
    protected abstract List<String> lines(Minecraft mc, boolean preview);

    private List<String> shown(boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        boolean sample = preview || mc.player == null || mc.level == null;
        List<String> l = lines(mc, sample);
        return brackets.get() ? l.stream().map(s -> "[" + s + "]").toList() : l;
    }


    @Override
    public int width() {
        Font font = Minecraft.getInstance().font;
        int w = 0;
        for (String s : shown(previewing)) w = Math.max(w, font.width(s));
        return w + PAD * 2;
    }

    @Override
    public int height() {
        return shown(previewing).size() * LINE + PAD * 2 - 2;
    }

    @Override
    public void draw(GuiGraphics ctx, boolean preview) {
        Font font = Minecraft.getInstance().font;
        List<String> l = shown(preview);
        if (l.isEmpty()) return; // nothing to say right now (e.g. no worn-out items)
        if (background.get()) ctx.fill(0, 0, width(), height(), 0x66000000);
        int color = textColor.get() | (textColor.get() >>> 24 == 0 ? 0xFF000000 : 0);
        for (int i = 0; i < l.size(); i++) ctx.drawString(font, l.get(i), PAD, PAD + i * LINE, color, shadow.get());
    }
}
