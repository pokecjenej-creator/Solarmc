package dev.rclient.gui.solar;

import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.function.IntSupplier;

/** Icon-only Solar button with a small red count in its top-right corner (hidden at 0), e.g. unread chat messages. */
public final class BadgeButton extends SolarButton {
    private final Icon icon;
    private final IntSupplier count;

    public BadgeButton(int x, int y, int size, Icon icon, String name, IntSupplier count, Runnable onPress) {
        super(x, y, size, size, icon, Component.literal(name), onPress);
        this.icon = icon;
        this.count = count;
        setTooltip(Tooltip.create(Component.literal(name)));
    }

    @Override
    protected void drawSolar(GuiGraphics ctx) {
        drawFrame(ctx);
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        icon.draw(ctx, x + (w - Icon.SIZE) / 2, y + (h - Icon.SIZE) / 2, hot() ? Theme.YELLOW : textColor());
        int n = count.getAsInt();
        if (n <= 0) return;
        Font font = Minecraft.getInstance().font;
        String text = n > 99 ? "99+" : String.valueOf(n);
        int bw = Math.max(9, font.width(text) + 4);
        int bx = x + w - bw + 3, by = y - 3;
        ctx.fill(bx, by, bx + bw, by + 9, 0xFFE0403A);
        ctx.drawString(font, text, bx + (bw - font.width(text)) / 2, by + 1, 0xFFFFFFFF, false);
    }
}
