package dev.rclient.gui;

import dev.rclient.mods.SolarMods;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;

/**
 * Plain vanilla buttons (Done, Cancel, Back to Server List, ...) drawn in Solar Client's style: dark fill, thin
 * border, gold border and hover bar under the mouse. Only the game's own plain text buttons are changed: icon
 * buttons and other mods' buttons keep their look. Off switch: "Solar buttons" on the Solar HUD card.
 */
public final class VanillaButtons {
    private VanillaButtons() {}

    /** Draws the button the Solar way and returns true, or false when vanilla should draw it. */
    public static boolean paint(AbstractButton b, GuiGraphics ctx) {
        if (!plain(b) || !SolarMods.GLOBAL.solarButtons.get()) return false;
        boolean hot = b.active && b.isHoveredOrFocused();
        int x = b.getX(), y = b.getY(), w = b.getWidth(), h = b.getHeight();
        ctx.fill(x, y, x + w, y + h, !b.active ? 0xB0101010 : hot ? 0xE0241E14 : 0xD0101014);
        ctx.fill(x + 1, y + 1, x + w - 1, y + 2, hot ? 0x40FFC400 : 0x14FFFFFF);
        int border = !b.active ? 0x30FFFFFF : hot ? Theme.YELLOW : 0x55FFFFFF;
        ctx.fill(x, y, x + w, y + 1, border);
        ctx.fill(x, y + h - 1, x + w, y + h, border);
        ctx.fill(x, y, x + 1, y + h, border);
        ctx.fill(x + w - 1, y, x + w, y + h, border);
        if (hot && w > h) ctx.fill(x + 1, y + 1, x + 3, y + h - 1, Theme.YELLOW);

        Font font = Minecraft.getInstance().font;
        String label = b.getMessage().getString();
        int max = w - 8;
        if (font.width(label) > max) {
            while (!label.isEmpty() && font.width(label + "...") > max) label = label.substring(0, label.length() - 1);
            label += "...";
        }
        int color = !b.active ? Theme.TEXT_DIM : hot ? Theme.YELLOW_LIGHT : Theme.TEXT;
        ctx.drawString(font, label, x + (w - font.width(label)) / 2, y + (h - 8) / 2, color, true);
        return true;
    }

    /** The game's own plain text button (not an icon button, not a subclass from another mod). */
    private static boolean plain(AbstractButton b) {
        //? if >=1.21.11 {
        /*return b.getClass() == Button.Plain.class;
        *///?} else {
        return b.getClass() == Button.class;
        //?}
    }
}
