package dev.rclient.gui.solar;

import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/**
 * Solar themed button: dark fill, yellow accent and border on hover, optional icon before the label. Icon-only
 * buttons ({@link #iconOnly}) keep the name as their message for narration and show it as a tooltip. Subclasses can replace {@link #drawSolar}.
 */
public class SolarButton extends AbstractButton {
    private final Runnable onPress;
    private final Icon icon;
    private boolean iconOnly;

    public SolarButton(int x, int y, int w, int h, Component label, Runnable onPress) {
        this(x, y, w, h, null, label, onPress);
    }

    public SolarButton(int x, int y, int w, int h, Icon icon, Component label, Runnable onPress) {
        super(x, y, w, h, label);
        this.onPress = onPress;
        this.icon = icon;
    }

    /** Square icon-only button with a tooltip. */
    public static SolarButton iconOnly(int x, int y, int size, Icon icon, String name, Runnable onPress) {
        SolarButton b = new SolarButton(x, y, size, size, icon, Component.literal(name), onPress);
        b.iconOnly = true;
        b.setTooltip(Tooltip.create(Component.literal(name)));
        return b;
    }

    /** Runs the button's action (game tests press buttons through this; the press API differs per version). */
    public void press() {
        onPress.run();
    }

    //? if >=1.21.9 {
    /*@Override
    public void onPress(net.minecraft.client.input.InputWithModifiers input) {
        onPress.run();
    }
    *///?} else {
    @Override
    public void onPress() {
        onPress.run();
    }
    //?}

    //? if >=26.1 {
    /*@Override
    protected void extractContents(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        drawSolar(ctx);
    }
    *///?} elif >=1.21.11 {
    /*@Override
    protected void renderContents(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        drawSolar(ctx);
    }
    *///?} else {
    @Override
    protected void renderWidget(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        drawSolar(ctx);
    }
    //?}

    protected boolean hot() {
        return active && isHoveredOrFocused();
    }

    /** Background, border and the yellow hover bar. */
    protected void drawFrame(GuiGraphics ctx) {
        boolean hot = hot();
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        ctx.fill(x, y, x + w, y + h, hot ? 0xE0241E14 : 0xCC101014);
        ctx.fill(x + 1, y + 1, x + w - 1, y + 2, hot ? 0x40FFC400 : 0x14FFFFFF);
        int border = hot ? Theme.YELLOW : 0x55FFFFFF;
        ctx.fill(x, y, x + w, y + 1, border);
        ctx.fill(x, y + h - 1, x + w, y + h, border);
        ctx.fill(x, y, x + 1, y + h, border);
        ctx.fill(x + w - 1, y, x + w, y + h, border);
        if (hot && getWidth() > getHeight()) ctx.fill(x + 1, y + 1, x + 3, y + h - 1, Theme.YELLOW);
    }

    protected int textColor() {
        return !active ? Theme.TEXT_DIM : hot() ? Theme.YELLOW_LIGHT : Theme.TEXT;
    }

    protected void drawSolar(GuiGraphics ctx) {
        drawFrame(ctx);
        Font font = Minecraft.getInstance().font;
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        int color = textColor();
        Component label = getMessage();
        int textW = iconOnly || label.getString().isEmpty() ? 0 : font.width(label);
        if (icon == null) {
            ctx.drawString(font, label, x + (w - textW) / 2, y + (h - 8) / 2, color, true);
            return;
        }
        int iconColor = !active ? 0xFF6A6A6A : hot() ? Theme.YELLOW : Theme.YELLOW_DARK | 0xFF000000;
        if (textW == 0) {
            icon.draw(ctx, x + (w - Icon.SIZE) / 2, y + (h - Icon.SIZE) / 2, hot() ? Theme.YELLOW : color);
            return;
        }
        int total = Icon.SIZE + 4 + textW;
        int left = x + Math.max(4, (w - total) / 2);
        icon.draw(ctx, left, y + (h - Icon.SIZE) / 2, iconColor);
        ctx.drawString(font, label, left + Icon.SIZE + 4, y + (h - 8) / 2, color, true);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        defaultButtonNarrationText(out);
    }
}
