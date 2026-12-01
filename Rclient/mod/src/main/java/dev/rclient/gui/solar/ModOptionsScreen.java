package dev.rclient.gui.solar;

import dev.rclient.compat.Gfx;
import dev.rclient.mods.HudMod;
import dev.rclient.mods.Setting;
import dev.rclient.mods.SolarMod;
import dev.rclient.mods.SolarMods;
import dev.rclient.mods.impl.Crosshair;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One mod's options: a row per setting (switch, slider, colour, choice) and a live preview on the right. */
public class ModOptionsScreen extends Screen {
    private static final int TOP = 24, ROW = 22, MAX_W = 480, MAX_H = 300;
    private static final int[] PRESETS = {0xFFFFFFFF, 0xFFFFC400, 0xFFFF5555, 0xFF55FF55, 0xFF55FFFF, 0xFF5599FF, 0xFFFF77DD, 0xFF000000};

    private final Screen parent;
    private final SolarMod mod;
    private int scroll;
    private boolean more;
    private final List<String[]> labels = new ArrayList<>(); // {text, y}

    public ModOptionsScreen(Screen parent, SolarMod mod) {
        super(Component.literal(mod.name));
        this.parent = parent;
        this.mod = mod;
    }

    private int pw() { return Math.min(width - 16, MAX_W); }
    private int ph() { return Math.min(height - 16, MAX_H); }
    private int px() { return (width - pw()) / 2; }
    private int py() { return (height - ph()) / 2; }
    private boolean hasPreview() { return pw() >= 360 && (mod instanceof HudMod || mod instanceof Crosshair); }
    private int listW() { return pw() - (hasPreview() ? 150 : 0); }

    @Override
    protected void init() {
        labels.clear();
        int x = px(), y = py(), w = pw(), h = ph();
        addRenderableWidget(SolarButton.iconOnly(x + 4, y + 4, 16, Icon.BACK, "Back", this::onClose));
        addRenderableWidget(new SolarModsScreen.ToggleButton(x + w - 74, y + 4, 70, 16, mod));

        int lw = listW(), cw = Math.min(130, lw - 120), cx = x + lw - 10 - cw;
        int top = y + TOP + 8, bottom = y + h - 30;
        int visible = Math.max(1, (bottom - top) / ROW);
        List<Setting<?>> all = mod.settings();
        scroll = Math.max(0, Math.min(scroll, all.size() - visible));
        more = scroll + visible < all.size();
        for (int i = scroll; i < Math.min(all.size(), scroll + visible); i++) {
            Setting<?> s = all.get(i);
            int ry = top + (i - scroll) * ROW;
            labels.add(new String[] {s.label(), String.valueOf(ry + 4)});
            control(s, cx, ry, cw);
        }
        addRenderableWidget(new SolarButton(x + 8, y + h - 22, 110, 16, Component.literal("Reset settings"), () -> {
            mod.resetSettings();
            rebuildWidgets();
        }));
        if (mod instanceof dev.rclient.mods.impl.WaypointsMod) {
            addRenderableWidget(new SolarButton(x + 124, y + h - 22, 110, 16, Component.literal("Your waypoints"), () -> {
                SolarMods.save();
                Minecraft mc = Minecraft.getInstance();
                mc.setScreen(WaypointsScreen.waypoints(this));
            }));
        }
        addRenderableWidget(new SolarButton(x + w - 78, y + h - 22, 70, 16, Component.literal("Done"), this::onClose));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void control(Setting<?> s, int x, int y, int w) {
        if (s instanceof Setting.Bool b) {
            addRenderableWidget(new Switch(x + w - 40, y, 40, 16, b));
        } else if (s instanceof Setting.Int n) {
            addRenderableWidget(new SolarSlider(x, y, w, 16, n.min, n.max, 1, n.get(),
                    v -> String.valueOf((int) Math.round(v)), v -> n.set((int) Math.round(v))));
        } else if (s instanceof Setting.Float f) {
            addRenderableWidget(new SolarSlider(x, y, w, 16, f.min, f.max, 0.05, f.get(),
                    v -> String.format(Locale.ROOT, "%.2f", v), v -> f.set((float) v)));
        } else if (s instanceof Setting.Color c) {
            EditBox hex = new EditBox(font, x + 21, y + 1, w - 22, 14, Component.literal(s.label()));
            hex.setMaxLength(9);
            hex.setValue(Setting.Color.hex(c.get()));
            hex.setResponder(t -> {
                Integer v = Setting.Color.parse(t);
                if (v != null) c.set(v);
            });
            addRenderableWidget(new Swatch(x, y, 16, 16, c, () -> {
                int i = 0;
                while (i < PRESETS.length && PRESETS[i] != c.get()) i++;
                c.set(PRESETS[(i + 1) % PRESETS.length]);
                hex.setValue(Setting.Color.hex(c.get()));
            }));
            addRenderableWidget(hex);
        } else if (s instanceof Setting.Choice ch) {
            addRenderableWidget(new SolarButton(x, y, w, 16, Component.literal(pretty(ch.get())), () -> {
                ch.next();
                rebuildWidgets();
            }));
        }
    }

    /** "PLUS_GAP" -> "Plus gap"; enums with their own toString keep it. */
    static String pretty(Object e) {
        String s = String.valueOf(e);
        if (e instanceof Enum<?> en && !s.equals(en.name())) return s;
        s = s.toLowerCase(Locale.ROOT).replace('_', ' ');
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int next = scroll - (int) Math.signum(scrollY);
        if (next < 0 || (scrollY < 0 && !more)) return true;
        scroll = next;
        rebuildWidgets();
        return true;
    }

    @Override
    public void onClose() {
        SolarMods.save();
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        int x = px(), y = py(), w = pw(), h = ph();
        ctx.fill(x, y, x + w, y + h, 0xF00C0B08);
        ctx.fill(x, y, x + w, y + TOP, 0xFF14120C);
        ctx.fill(x, y + TOP, x + w, y + TOP + 1, 0x66FFC400);
        Gfx.outline(ctx, x - 1, y - 1, w + 2, h + 2, 0x55FFC400);
        ctx.drawString(font, mod.name, x + 26, y + 5, Theme.YELLOW, true);
        String d = SolarModsScreen.fit(font, mod.description(), w - 26 - 84 - font.width(mod.name) - 8);
        ctx.drawString(font, d, x + 26 + font.width(mod.name) + 8, y + 5, Theme.TEXT_DIM, false);
        ctx.fill(x, y + h - 28, x + w, y + h - 27, 0x22FFFFFF);
        for (String[] l : labels) ctx.drawString(font, l[0], x + 12, Integer.parseInt(l[1]), Theme.TEXT, false);
        if (mod.settings().isEmpty()) ctx.drawString(font, "This mod has no options.", x + 12, y + TOP + 12, Theme.TEXT_DIM, false);
        if (more) ctx.drawString(font, "▼ more", x + 12, y + h - 40, 0xFF6F6850, false);
        if (hasPreview()) preview(ctx, x + w - 146, y + TOP + 8, 138, h - TOP - 40);
    }

    private void preview(GuiGraphics ctx, int x, int y, int w, int h) {
        ctx.fill(x, y, x + w, y + h, 0xFF3A4A5C); // sky-ish backdrop so light and dark colours both show
        ctx.fill(x, y + h * 2 / 3, x + w, y + h, 0xFF4E6B3A);
        Gfx.outline(ctx, x, y, w, h, 0x33FFFFFF);
        ctx.drawString(font, "Preview", x + 4, y + 4, 0xCCFFFFFF, true);
        if (mod instanceof Crosshair c) {
            Gfx.push(ctx);
            Gfx.translate(ctx, x + w / 2f, y + h / 2f);
            Gfx.scale(ctx, 2f);
            c.drawAt(ctx, 0, 0);
            Gfx.pop(ctx);
        } else if (mod instanceof HudMod m) {
            m.previewing(true);
            int mw = m.width(), mh = m.height();
            float s = Math.min(1.5f, Math.min((w - 12f) / Math.max(1, mw), (h - 24f) / Math.max(1, mh)));
            Gfx.push(ctx);
            Gfx.translate(ctx, x + (w - mw * s) / 2f, y + 16 + (h - 16 - mh * s) / 2f);
            Gfx.scale(ctx, s);
            m.draw(ctx, true);
            Gfx.pop(ctx);
        }
    }

    /** On/off switch for a boolean setting. */
    private static final class Switch extends SolarButton {
        private final Setting.Bool b;

        Switch(int x, int y, int w, int h, Setting.Bool b) {
            super(x, y, w, h, Component.literal(b.get() ? "On" : "Off"), b::toggle);
            this.b = b;
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean on = b.get();
            ctx.fill(x, y, x + w, y + h, on ? 0xFF3D3214 : 0xFF1E1B12);
            Gfx.outline(ctx, x, y, w, h, hot() ? Theme.YELLOW : on ? 0x88FFC400 : 0x33FFFFFF);
            int kx = on ? x + w - h : x;
            ctx.fill(kx + 2, y + 2, kx + h - 2, y + h - 2, on ? Theme.YELLOW : 0xFF6F6850);
            Font font = Minecraft.getInstance().font;
            String s = on ? "On" : "Off";
            int tx = on ? x + 5 : x + w - 5 - font.width(s);
            ctx.drawString(font, s, tx, y + (h - 8) / 2, on ? Theme.TEXT : Theme.TEXT_DIM, false);
        }
    }

    /** Colour sample; click for the next preset colour. */
    private static final class Swatch extends SolarButton {
        private final Setting.Color c;

        Swatch(int x, int y, int w, int h, Setting.Color c, Runnable next) {
            super(x, y, w, h, Component.literal("Next color"), next);
            this.c = c;
            setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Click for the next preset color")));
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            for (int i = 0; i < 4; i++) ctx.fill(x + (i % 2) * w / 2, y + (i / 2) * h / 2, x + (i % 2 + 1) * w / 2, y + (i / 2 + 1) * h / 2,
                    (i == 0 || i == 3) ? 0xFFCCCCCC : 0xFF888888); // checkerboard under transparent colours
            ctx.fill(x, y, x + w, y + h, c.get());
            Gfx.outline(ctx, x, y, w, h, hot() ? Theme.YELLOW : 0x88FFFFFF);
        }
    }
}
