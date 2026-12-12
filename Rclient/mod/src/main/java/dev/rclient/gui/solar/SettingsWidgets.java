package dev.rclient.gui.solar;

import dev.rclient.mods.Setting;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;

/**
 * The controls of Solar Settings: rounded pill buttons and filter chips, animated on/off switches, a "‹ value ›"
 * picker, a colour swatch and a slim slider. All are SolarButtons (or a SolarSlider), so game tests find and press
 * them by their message like any Solar button. Animations survive the panel rebuilding its widgets: their state is
 * kept by key in {@link #ANIM}.
 */
public final class SettingsWidgets {
    private SettingsWidgets() {}

    public static final int ACCENT = Theme.YELLOW;
    // cards with a faint warm tint, like the launcher's store cards
    public static final int CARD = 0xFF1A141C;
    public static final int CARD_HOT = 0xFF241A22;
    public static final int LINE = 0x1FFFFFFF;
    public static final int DIM = 0xFF8C8C96;

    /** Animation values by key. */
    private static final Map<String, Anim> ANIM = new HashMap<>();

    private static final class Anim {
        float value;
        long nanos;
    }

    /** Moves the animation {@code key} toward {@code target} and returns its value now (starts at the target). */
    public static float anim(String key, float target, float speed) {
        long now = System.nanoTime();
        Anim a = ANIM.get(key);
        if (a == null) {
            if (ANIM.size() > 4000) ANIM.clear();
            a = new Anim();
            a.value = target;
            a.nanos = now;
            ANIM.put(key, a);
            return target;
        }
        a.value = SolarUi.approach(a.value, target, (now - a.nanos) / 1e9f, speed);
        a.nanos = now;
        return a.value;
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    /** Rounded button: plain, accent (filled yellow) or a filter chip (yellow when selected). */
    public static class Pill extends SolarButton {
        public enum Style { PLAIN, ACCENT, CHIP, GHOST }

        private final Style style;
        private final Supplier<Icon> icon;
        private boolean selected;
        private boolean iconOnlyPill;

        public Pill(int x, int y, int w, int h, Style style, Icon icon, String label, Runnable onPress) {
            this(x, y, w, h, style, icon == null ? null : () -> icon, label, onPress);
        }

        public Pill(int x, int y, int w, int h, Style style, Supplier<Icon> icon, String label, Runnable onPress) {
            super(x, y, w, h, Component.literal(label), onPress);
            this.style = style;
            this.icon = icon;
        }

        /** Square icon button; the label is its message and tooltip. */
        public static Pill icon(int x, int y, int size, Style style, Supplier<Icon> icon, String name, Runnable onPress) {
            Pill p = new Pill(x, y, size, size, style, icon, name, onPress);
            p.iconOnlyPill = true;
            p.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(name)));
            return p;
        }

        public Pill selected(boolean s) {
            selected = s;
            return this;
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean hot = hot();
            float hov = anim("pill:" + style + ":" + getMessage().getString() + ":" + x + ":" + y, hot ? 1 : 0, 18);
            int r = Math.min(h / 2, 5);
            int fill, border, text;
            switch (style) {
                case ACCENT -> {
                    fill = Theme.lerp(ACCENT, Theme.YELLOW_LIGHT, hov);
                    border = fill;
                    text = 0xFF14110A;
                }
                case CHIP -> {
                    fill = selected ? 0x33FFC400 : Theme.lerp(0x00FFFFFF, 0x14FFFFFF, hov);
                    border = selected ? 0xCCFFC400 : Theme.lerp(0x26FFFFFF, 0x66FFFFFF, hov);
                    text = selected ? Theme.YELLOW_LIGHT : Theme.lerp(0xFFB4B4BE, 0xFFFFFFFF, hov);
                }
                case GHOST -> {
                    fill = Theme.lerp(0x00FFFFFF, 0x1AFFFFFF, hov);
                    border = fill;
                    text = Theme.lerp(0xFFC8C8D0, Theme.YELLOW, hov);
                }
                default -> {
                    fill = Theme.lerp(0xFF202027, 0xFF2A2720, hov);
                    border = Theme.lerp(0x30FFFFFF, 0xFFFFC400, hov);
                    text = Theme.lerp(Theme.TEXT, Theme.YELLOW_LIGHT, hov);
                }
            }
            if (!active) text = 0xFF66666E;
            SolarUi.roundBorder(ctx, x, y, w, h, r, fill, border);
            Font font = font();
            Icon ic = icon == null ? null : icon.get();
            String label = iconOnlyPill ? "" : getMessage().getString();
            int textW = label.isEmpty() ? 0 : font.width(label);
            if (ic == null) {
                ctx.drawString(font, SolarUi.fit(font, label, w - 6), x + Math.max(3, (w - textW) / 2), y + (h - 7) / 2, text, false);
                return;
            }
            if (textW == 0) {
                ic.draw(ctx, x + (w - Icon.SIZE) / 2, y + (h - Icon.SIZE) / 2, text);
                return;
            }
            int total = Icon.SIZE + 3 + textW;
            int left = x + Math.max(3, (w - total) / 2);
            ic.draw(ctx, left, y + (h - Icon.SIZE) / 2, style == Style.ACCENT ? text : (hot || selected ? ACCENT : DIM));
            ctx.drawString(font, SolarUi.fit(font, label, w - (left - x) - Icon.SIZE - 6), left + Icon.SIZE + 3, y + (h - 7) / 2, text, false);
        }
    }

    /** Animated on/off switch. Its message is "On"/"Off" (narration, game tests). */
    public static class Toggle extends SolarButton {
        private final String key;
        private final BooleanSupplier on;

        public Toggle(int x, int y, String key, BooleanSupplier on, Runnable onPress) {
            this(x, y, 26, 14, key, on, onPress);
        }

        public Toggle(int x, int y, int w, int h, String key, BooleanSupplier on, Runnable onPress) {
            super(x, y, w, h, Component.literal(on.getAsBoolean() ? "On" : "Off"), onPress);
            this.key = key;
            this.on = on;
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean isOn = on.getAsBoolean();
            float t = anim("toggle:" + key, isOn ? 1 : 0, 16);
            float hov = anim("toggle-hot:" + key, hot() ? 1 : 0, 18);
            int track = Theme.lerp(0xFF34343C, ACCENT, t);
            if (hov > 0) track = Theme.lerp(track, isOn ? Theme.YELLOW_LIGHT : 0xFF45454F, hov * 0.6f);
            SolarUi.round(ctx, x, y, w, h, h / 2, track);
            int d = h - 4;
            int kx = x + 2 + Math.round((w - 4 - d) * t);
            SolarUi.round(ctx, kx, y + 2, d, d, d / 2, isOn ? 0xFF15120A : 0xFFE6E6EC);
        }
    }

    /** "‹ Value ›": click for the next choice. */
    public static class Select extends SolarButton {
        public Select(int x, int y, int w, int h, String value, Runnable onPress) {
            super(x, y, w, h, Component.literal(value), onPress);
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            float hov = anim("select:" + x + ":" + y, hot() ? 1 : 0, 18);
            SolarUi.roundBorder(ctx, x, y, w, h, 4, Theme.lerp(0xFF1D1D23, 0xFF26241F, hov), Theme.lerp(0x30FFFFFF, 0xCCFFC400, hov));
            Font font = font();
            String v = SolarUi.fit(font, getMessage().getString(), w - 22);
            ctx.drawString(font, v, x + (w - font.width(v)) / 2, y + (h - 7) / 2, Theme.TEXT, false);
            int arrow = Theme.lerp(DIM, ACCENT, hov);
            ctx.drawString(font, "‹", x + 5, y + (h - 7) / 2, arrow, false);
            ctx.drawString(font, "›", x + w - 5 - font.width("›"), y + (h - 7) / 2, arrow, false);
        }
    }

    /** Colour swatch with its hex code; click for the next colour of the palette. */
    public static class Swatch extends SolarButton {
        private final int argb;

        public Swatch(int x, int y, int w, int h, int argb, Runnable onPress) {
            super(x, y, w, h, Component.literal(Setting.Color.hex(argb)), onPress);
            this.argb = argb;
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            float hov = anim("swatch:" + x + ":" + y, hot() ? 1 : 0, 18);
            SolarUi.roundBorder(ctx, x, y, w, h, 4, 0xFF1D1D23, Theme.lerp(0x30FFFFFF, 0xCCFFC400, hov));
            int s = h - 6;
            SolarUi.roundBorder(ctx, x + 3, y + 3, s, s, 2, argb | 0xFF000000, 0x60FFFFFF);
            Font font = font();
            String hex = "#" + String.format("%06X", argb & 0xFFFFFF);
            ctx.drawString(font, hex, x + 3 + s + 5, y + (h - 7) / 2, Theme.TEXT, false);
        }
    }

    /** A key bind: shows the key; click, then press a key (Esc unbinds). Pulses yellow while it listens. */
    public static class KeyBind extends SolarButton {
        private final BooleanSupplier listening;

        public KeyBind(int x, int y, int w, int h, String key, BooleanSupplier listening, Runnable onPress) {
            super(x, y, w, h, Component.literal(key), onPress);
            this.listening = listening;
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean on = listening.getAsBoolean();
            float hov = anim("key:" + x + ":" + y, hot() ? 1 : 0, 18);
            float pulse = on ? (float) (Math.sin(System.currentTimeMillis() / 160.0) * 0.5 + 0.5) : 0;
            int border = on ? Theme.lerp(0x80FFC400, ACCENT, pulse) : Theme.lerp(0x30FFFFFF, 0xCCFFC400, hov);
            SolarUi.roundBorder(ctx, x, y, w, h, 4, on ? 0xFF2A2516 : 0xFF1D1D23, border);
            Font font = font();
            String key = getMessage().getString();
            String text = on ? "Press a key..." : key;
            int color = on ? Theme.YELLOW_LIGHT : "None".equals(key) ? DIM : Theme.TEXT;
            text = SolarUi.fit(font, text, w - 8);
            ctx.drawString(font, text, x + (w - font.width(text)) / 2, y + (h - 7) / 2, color, false);
        }
    }

    /** Invisible button over a card: a click anywhere on the card opens it. Drawn by the panel itself. */
    public static class Hitbox extends SolarButton {
        public Hitbox(int x, int y, int w, int h, String name, Runnable onPress) {
            super(x, y, w, h, Component.literal(name), onPress);
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {}
    }

    /** Slim slider: track and round knob on the left, the value on the right. */
    public static class Slider extends SolarSlider {
        private static final int VALUE_W = 38;

        public Slider(int x, int y, int w, int h, double min, double max, double step, double value,
                      DoubleFunction<String> label, DoubleConsumer onChange) {
            super(x, y, w, h, min, max, step, value, label, onChange);
        }

        @Override
        protected void drawSlider(GuiGraphics ctx) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean hot = isHoveredOrFocused();
            float hov = anim("slider:" + x + ":" + y, hot ? 1 : 0, 18);
            int tw = w - VALUE_W - 6;
            int ty = y + h / 2 - 1;
            SolarUi.round(ctx, x + 2, ty, tw - 4, 3, 1, 0xFF34343C);
            int fill = x + 2 + (int) Math.round(value * (tw - 4));
            SolarUi.round(ctx, x + 2, ty, Math.max(2, fill - x - 2), 3, 1, ACCENT);
            int k = hot ? 9 : 8;
            SolarUi.round(ctx, fill - k / 2, y + (h - k) / 2, k, k, k / 2, Theme.lerp(0xFFF2F2F2, Theme.YELLOW_LIGHT, hov));
            Font font = font();
            String s = getMessage().getString();
            int vx = x + w - VALUE_W;
            SolarUi.round(ctx, vx, y + 1, VALUE_W, h - 2, 3, 0xFF1D1D23);
            ctx.drawString(font, SolarUi.fit(font, s, VALUE_W - 4), vx + (VALUE_W - Math.min(font.width(s), VALUE_W - 4)) / 2,
                    y + (h - 7) / 2, Theme.lerp(Theme.TEXT, Theme.YELLOW_LIGHT, hov), false);
        }
    }
}
