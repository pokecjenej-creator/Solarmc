package dev.rclient.gui.solar;

import dev.rclient.compat.Gfx;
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
 *
 * <p>Animated: the hover glow eases in and out, a gold stripe grows on the left, and a light sweeps across the button
 * when the mouse arrives. {@link #revealAt} makes it fly in from below (the main menu's intro). Subclasses that draw
 * their own colors pass them through {@link #fade} so they fade in with it.
 */
public class SolarButton extends AbstractButton {
    private static final long SHINE_MS = 450, REVEAL_MS = 340;

    private final Runnable onPress;
    private final Icon icon;
    private boolean iconOnly;
    /** 0..1, eased towards 1 while hovered. */
    private float hover;
    private long lastNanos, shineStart = -1, revealAt;
    private boolean wasHot;
    /** Fade-in of the reveal for the frame being drawn (1 = fully shown). */
    private float alpha = 1f;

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

    /** Flies in from below at {@code atMillis} (System.currentTimeMillis()), fading in. */
    public SolarButton revealAt(long atMillis) {
        revealAt = atMillis;
        return this;
    }

    /** {@code argb} faded with the reveal, for subclasses that draw their own colors. */
    protected int fade(int argb) {
        if (alpha >= 1f) return argb;
        return Theme.withAlpha(argb, (argb >>> 24) / 255f * alpha);
    }

    /** How hovered the button looks right now, 0..1 (eased). */
    protected float hover() {
        return hover;
    }

    private void step() {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 1f : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        boolean hot = hot();
        hover += ((hot ? 1f : 0f) - hover) * (1f - (float) Math.exp(-dt * 16f));
        if (hot && !wasHot) shineStart = System.currentTimeMillis();
        wasHot = hot;
    }

    /** Runs the reveal and hover animation around {@link #drawSolar}. */
    private void paint(GuiGraphics ctx) {
        step();
        if (revealAt == 0) {
            drawSolar(ctx);
            return;
        }
        float p = (System.currentTimeMillis() - revealAt) / (float) REVEAL_MS;
        if (p <= 0) return;
        if (p >= 1) {
            revealAt = 0;
            drawSolar(ctx);
            return;
        }
        float e = 1 - (1 - p) * (1 - p) * (1 - p);
        alpha = e;
        Gfx.push(ctx);
        Gfx.translate(ctx, 0, (1 - e) * 12f);
        try {
            drawSolar(ctx);
        } finally {
            Gfx.pop(ctx);
            alpha = 1f;
        }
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
        paint(ctx);
    }
    *///?} elif >=1.21.11 {
    /*@Override
    protected void renderContents(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        paint(ctx);
    }
    *///?} else {
    @Override
    protected void renderWidget(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        paint(ctx);
    }
    //?}

    protected boolean hot() {
        return active && isHoveredOrFocused();
    }

    /** Background, border, the gold stripe that grows on hover and the light sweeping across. */
    protected void drawFrame(GuiGraphics ctx) {
        float k = hover;
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        ctx.fill(x, y, x + w, y + h, fade(Theme.lerp(0xCC101014, 0xE0241E14, k)));
        ctx.fill(x + 1, y + 1, x + w - 1, y + 2, fade(Theme.lerp(0x14FFFFFF, 0x40FFC400, k)));
        int border = fade(Theme.lerp(0x55FFFFFF, Theme.YELLOW, k));
        ctx.fill(x, y, x + w, y + 1, border);
        ctx.fill(x, y + h - 1, x + w, y + h, border);
        ctx.fill(x, y, x + 1, y + h, border);
        ctx.fill(x + w - 1, y, x + w, y + h, border);
        if (k > 0.02f && w > h) {
            int bar = Math.round((h - 2) * k), top = y + 1 + (h - 2 - bar) / 2;
            ctx.fill(x + 1, top, x + 3, top + bar, fade(Theme.YELLOW));
        }
        drawShine(ctx, x, y, w, h);
    }

    /** A soft band of light that crosses the button once when the mouse arrives. */
    private void drawShine(GuiGraphics ctx, int x, int y, int w, int h) {
        if (shineStart < 0 || !active) return;
        float p = (System.currentTimeMillis() - shineStart) / (float) SHINE_MS;
        if (p >= 1) {
            shineStart = -1;
            return;
        }
        float e = p < 0.5f ? 2 * p * p : 1 - (float) Math.pow(-2 * p + 2, 2) / 2;
        int half = Math.max(4, Math.min(10, w / 8));
        int cx = Math.round(x - half + (w + 2 * half) * e);
        for (int dx = -half; dx <= half; dx++) {
            int col = cx + dx;
            if (col <= x || col >= x + w - 1) continue;
            float a = (1 - Math.abs(dx) / (half + 1f)) * 0.22f * (1 - p * 0.4f);
            ctx.fill(col, y + 1, col + 1, y + h - 1, fade(Theme.withAlpha(0xFFF0B0, a)));
        }
    }

    protected int textColor() {
        if (!active) return fade(Theme.TEXT_DIM);
        return fade(Theme.lerp(Theme.TEXT, Theme.YELLOW_LIGHT, hover));
    }

    /** Whether text is drawn this frame (very faint text is drawn opaque by the game, so it waits for the fade). */
    protected boolean textVisible() {
        return alpha > 0.06f;
    }

    protected void drawSolar(GuiGraphics ctx) {
        drawFrame(ctx);
        Font font = Minecraft.getInstance().font;
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        int color = textColor();
        Component label = getMessage();
        int textW = iconOnly || label.getString().isEmpty() ? 0 : font.width(label);
        boolean text = textVisible();
        if (icon == null) {
            if (text) ctx.drawString(font, label, x + (w - textW) / 2, y + (h - 8) / 2, color, true);
            return;
        }
        int iconColor = !active ? fade(0xFF6A6A6A) : fade(Theme.lerp(Theme.YELLOW_DARK | 0xFF000000, Theme.YELLOW, hover));
        // the icon lifts a pixel as the hover comes in
        int lift = Math.round(hover);
        if (textW == 0) {
            icon.draw(ctx, x + (w - Icon.SIZE) / 2, y + (h - Icon.SIZE) / 2 - lift,
                    active ? fade(Theme.lerp(Theme.TEXT, Theme.YELLOW, hover)) : color);
            return;
        }
        int total = Icon.SIZE + 4 + textW;
        int left = x + Math.max(4, (w - total) / 2);
        icon.draw(ctx, left, y + (h - Icon.SIZE) / 2 - lift, iconColor);
        if (text) ctx.drawString(font, label, left + Icon.SIZE + 4, y + (h - 8) / 2, color, true);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        defaultButtonNarrationText(out);
    }
}
