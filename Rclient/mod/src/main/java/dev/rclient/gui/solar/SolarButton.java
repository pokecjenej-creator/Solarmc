package dev.rclient.gui.solar;

import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** Solar themed button: dark fill, yellow accent and border on hover, centred label. */
public class SolarButton extends AbstractButton {
    private final Runnable onPress;

    public SolarButton(int x, int y, int w, int h, Component label, Runnable onPress) {
        super(x, y, w, h, label);
        this.onPress = onPress;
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

    private void drawSolar(GuiGraphics ctx) {
        boolean hot = active && isHoveredOrFocused();
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        ctx.fill(x, y, x + w, y + h, hot ? 0xE0202024 : 0xCC101014);
        int border = hot ? Theme.YELLOW : 0x55FFFFFF;
        ctx.fill(x, y, x + w, y + 1, border);
        ctx.fill(x, y + h - 1, x + w, y + h, border);
        ctx.fill(x, y, x + 1, y + h, border);
        ctx.fill(x + w - 1, y, x + w, y + h, border);
        if (hot) ctx.fill(x + 1, y + 1, x + 3, y + h - 1, Theme.YELLOW);
        Font font = Minecraft.getInstance().font;
        int color = !active ? Theme.TEXT_DIM : hot ? Theme.YELLOW_LIGHT : Theme.TEXT;
        ctx.drawString(font, getMessage(), x + (w - font.width(getMessage())) / 2, y + (h - 8) / 2, color, true);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        defaultButtonNarrationText(out);
    }
}
