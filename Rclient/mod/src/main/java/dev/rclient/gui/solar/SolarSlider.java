package dev.rclient.gui.solar;

import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

/** Solar themed slider: dark track, yellow fill and knob, value text centred. Maps 0..1 to min..max. */
public class SolarSlider extends AbstractSliderButton {
    protected final double min, max, step;
    private final DoubleConsumer onChange;
    private final DoubleFunction<String> label;

    public SolarSlider(int x, int y, int w, int h, double min, double max, double step, double value,
                       DoubleFunction<String> label, DoubleConsumer onChange) {
        super(x, y, w, h, Component.empty(), (value - min) / (max - min));
        this.min = min;
        this.max = max;
        this.step = step;
        this.label = label;
        this.onChange = onChange;
        updateMessage();
    }

    public double current() {
        double v = min + value * (max - min);
        return step > 0 ? Math.round(v / step) * step : v;
    }

    @Override
    protected void updateMessage() {
        setMessage(Component.literal(label.apply(current())));
    }

    @Override
    protected void applyValue() {
        onChange.accept(current());
    }

    //? if >=26.1 {
    /*@Override
    public void extractWidgetRenderState(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        drawSlider(ctx);
    }
    *///?} else {
    @Override
    public void renderWidget(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        drawSlider(ctx);
    }
    //?}

    protected void drawSlider(GuiGraphics ctx) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean hot = isHoveredOrFocused();
        ctx.fill(x, y, x + w, y + h, 0xCC101014);
        int fill = x + 1 + (int) Math.round(value * (w - 2));
        ctx.fill(x + 1, y + 1, fill, y + h - 1, hot ? 0x66FFC400 : 0x44FFC400);
        int knob = Math.max(x + 1, Math.min(x + w - 4, fill - 2));
        ctx.fill(knob, y, knob + 4, y + h, Theme.YELLOW);
        int border = hot ? Theme.YELLOW : 0x55FFFFFF;
        ctx.fill(x, y, x + w, y + 1, border);
        ctx.fill(x, y + h - 1, x + w, y + h, border);
        Font font = Minecraft.getInstance().font;
        String s = getMessage().getString();
        ctx.drawString(font, s, x + (w - font.width(s)) / 2, y + (h - 8) / 2, Theme.TEXT, true);
    }
}
