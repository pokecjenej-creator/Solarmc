package dev.rclient.gui.solar;

import dev.rclient.RClient;
import dev.rclient.compat.Gfx;
import dev.rclient.mods.ModFilter;
import dev.rclient.mods.SolarMod;
import dev.rclient.mods.SolarMods;
import dev.rclient.oneconfig.Rconfig;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Solar Mods menu (Right Shift), laid out like Lunar's: a top bar with tabs and "Edit HUD Layout", a Mods tab with a
 * search box, category chips and a grid of mod cards (Enabled/Disabled toggle and options), and a Settings tab. The
 * Polyfrost mods stay one click away under "More mods (SolarConfig)".
 */
public class SolarModsScreen extends Screen {
    public static final String MORE_MODS = "More mods (SolarConfig)";
    private static final String ONECONFIG_UI = "org.polyfrost.oneconfig.api.ui.v1.OneConfigUI";
    private static final int TOP = 24, GAP = 6, CARD_H = 64, MAX_W = 480, MAX_H = 300;
    private static final int TAB_MODS = 0, TAB_SETTINGS = 1;

    /** Set while our "More mods" button opens SolarConfig, so Right Shift's swap lets it through. */
    public static boolean allowOneConfig;

    // remembered between openings, like Lunar
    private static int tab = TAB_MODS;
    private static String chip = "ALL", query = "";
    private static int scrollRow;

    private final Screen parent;
    private EditBox search;
    private final List<Card> cards = new ArrayList<>();
    private boolean empty;

    private record Card(SolarMod mod, int x, int y, int w) {}

    public SolarModsScreen(Screen parent) {
        super(Component.literal("Solar Mods"));
        this.parent = parent;
    }

    private int pw() { return Math.min(width - 16, MAX_W); }
    private int ph() { return Math.min(height - 16, MAX_H); }
    private int px() { return (width - pw()) / 2; }
    private int py() { return (height - ph()) / 2; }

    @Override
    protected void init() {
        cards.clear();
        int x = px(), y = py(), w = pw(), h = ph();

        // top bar: tabs, Edit HUD Layout, close
        String[] names = {"Mods", "Settings", "Cosmetics"};
        Icon[] icons = {Icon.MODS, Icon.OPTIONS, Icon.WARDROBE};
        int tx = x + 64;
        for (int i = 0; i < 3; i++) {
            int t = i;
            int tw = font.width(names[i]) + Icon.SIZE + 14;
            addRenderableWidget(new TabButton(tx, y + 4, tw, 16, icons[i], names[i], tab == i, () -> {
                Minecraft mc = Minecraft.getInstance();
                if (t == 2) { mc.setScreen(new WardrobeScreen(this)); return; }
                tab = t;
                rebuildWidgets();
            }));
            tx += tw + 3;
        }
        addRenderableWidget(SolarButton.iconOnly(x + w - 20, y + 4, 16, Icon.QUIT, "Close", this::onClose));
        int ew = font.width("Edit HUD Layout") + 14;
        addRenderableWidget(new SolarButton(x + w - 24 - ew, y + 4, ew, 16, Component.literal("Edit HUD Layout"), () -> {
            Minecraft mc = Minecraft.getInstance();
            SolarMods.save();
            mc.setScreen(new HudEditorScreen(this));
        }));

        if (tab == TAB_MODS) initMods(x, y, w, h);
        else initSettings(x, y, w);

        if (Rconfig.present()) {
            int mw = font.width(MORE_MODS) + 14;
            addRenderableWidget(new SolarButton(x + 8, y + h - 22, mw, 16, Component.literal(MORE_MODS), SolarModsScreen::openSolarConfig));
        }
    }

    private void initMods(int x, int y, int w, int h) {
        int ry = y + TOP + 6;
        search = new EditBox(font, x + 9, ry + 1, 118, 14, Component.literal("Search mods"));
        search.setHint(Component.literal("Search mods...").withStyle(s -> s.withColor(0x8F8664)));
        search.setValue(query);
        search.setResponder(s -> {
            if (s.equals(query)) return;
            query = s;
            scrollRow = 0;
            rebuildWidgets();
        });
        addRenderableWidget(search);
        int cx = x + 134;
        for (String c : ModFilter.CHIPS) {
            int cw = font.width(c) + 10;
            addRenderableWidget(new ChipButton(cx, ry, cw, 16, c, c.equals(chip), () -> {
                chip = c;
                scrollRow = 0;
                rebuildWidgets();
            }));
            cx += cw + 3;
        }

        List<SolarMod> shown = ModFilter.filter(SolarMods.all(), query, chip);
        empty = shown.isEmpty();
        int gx = x + 8, gy = ry + 22, gw = w - 16, gh = y + h - 28 - gy;
        int cols = Math.max(2, (gw + GAP) / (96 + GAP));
        int cw = (gw - GAP * (cols - 1)) / cols;
        int visibleRows = Math.max(1, (gh + GAP) / (CARD_H + GAP));
        int rows = (shown.size() + cols - 1) / cols;
        scrollRow = Math.max(0, Math.min(scrollRow, rows - visibleRows));
        for (int i = scrollRow * cols; i < Math.min(shown.size(), (scrollRow + visibleRows) * cols); i++) {
            int col = i % cols, row = i / cols - scrollRow;
            int cxp = gx + col * (cw + GAP), cyp = gy + row * (CARD_H + GAP);
            SolarMod m = shown.get(i);
            cards.add(new Card(m, cxp, cyp, cw));
            addRenderableWidget(new ToggleButton(cxp + 4, cyp + CARD_H - 20, cw - 28, 16, m));
            addRenderableWidget(SolarButton.iconOnly(cxp + cw - 20, cyp + CARD_H - 20, 16, Icon.OPTIONS, m.name + " options", () -> {
                Minecraft mc = Minecraft.getInstance();
                mc.setScreen(new ModOptionsScreen(this, m));
            }));
        }
        canScrollDown = scrollRow + visibleRows < rows;
    }

    private boolean canScrollDown;

    private void initSettings(int x, int y, int w) {
        int ry = y + TOP + 14, cw = Math.min(220, w - 140), cx = x + w - 12 - cw;
        addRenderableWidget(new SolarSlider(cx, ry, cw, 16, 0.5, 2, 0.05, SolarMods.GLOBAL.hudScale.get(),
                v -> "HUD scale: " + Math.round(v * 100) + "%", v -> SolarMods.GLOBAL.hudScale.set((float) v)));
        addRenderableWidget(new SolarButton(cx, ry + 24, cw, 16, Component.literal("Change in Controls"), () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(this, mc.options));
        }));
        addRenderableWidget(new SolarButton(cx, ry + 48, cw, 16, Component.literal("Reset all Solar mods"), this::confirmReset));
    }

    private void confirmReset() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
            if (yes) {
                for (SolarMod m : SolarMods.all()) {
                    m.setEnabled(m.defaultEnabled());
                    m.resetSettings();
                }
                SolarMods.GLOBAL.resetSettings();
                SolarMods.resetPositions();
                SolarMods.save();
            }
            mc.setScreen(this);
        }, Component.literal("Reset all Solar mods?"),
                Component.literal("Every built-in mod goes back to its default settings and HUD position.")));
    }

    /** Opens the Polyfrost mods menu (OneConfig, shown as SolarConfig). */
    public static void openSolarConfig() {
        SolarMods.save();
        allowOneConfig = true;
        try {
            Class<?> ui = Class.forName(ONECONFIG_UI, true, SolarModsScreen.class.getClassLoader());
            ui.getMethod("open").invoke(null);
        } catch (Throwable t) {
            allowOneConfig = false;
            RClient.LOG.warn("Couldn't open SolarConfig: {}", t.toString());
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (tab != TAB_MODS) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        int next = scrollRow - (int) Math.signum(scrollY);
        if (next < 0 || (scrollY < 0 && !canScrollDown)) return true;
        scrollRow = next;
        rebuildWidgets();
        return true;
    }

    @Override
    public void onClose() {
        SolarMods.save();
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    /** True while the search box has focus (Right Shift then types instead of closing). */
    public boolean typing() {
        return search != null && search.isFocused() && tab == TAB_MODS;
    }

    /** The panel and cards are drawn as the background, so the buttons draw on top of them. */
    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        int x = px(), y = py(), w = pw(), h = ph();
        drawChrome(ctx, x, y, w, h);
        if (tab == TAB_MODS) drawCards(ctx, mouseX, mouseY);
        else drawSettings(ctx, x, y, w);
    }

    private void drawChrome(GuiGraphics ctx, int x, int y, int w, int h) {
        ctx.fill(x, y, x + w, y + h, 0xF00C0B08);
        ctx.fill(x, y, x + w, y + TOP, 0xFF14120C);
        ctx.fill(x, y + TOP, x + w, y + TOP + 1, 0x66FFC400);
        Gfx.outline(ctx, x - 1, y - 1, w + 2, h + 2, 0x55FFC400);
        ctx.drawString(font, "SOLAR", x + 9, y + 8, Theme.YELLOW, true);
        ctx.drawString(font, "MODS", x + 9 + font.width("SOLAR "), y + 8, Theme.TEXT_DIM, false);
        ctx.fill(x, y + h - 28, x + w, y + h - 27, 0x22FFFFFF);
        String hint = "Right Shift to close";
        ctx.drawString(font, hint, x + w - 8 - font.width(hint), y + h - 18, 0xFF6F6850, false);
    }

    private void drawCards(GuiGraphics ctx, int mouseX, int mouseY) {
        if (empty) {
            String s = "No mods match \"" + query + "\"";
            ctx.drawString(font, s, (width - font.width(s)) / 2, py() + TOP + 60, Theme.TEXT_DIM, false);
            return;
        }
        for (Card c : cards) {
            boolean on = c.mod.enabled();
            boolean hover = mouseX >= c.x && mouseX < c.x + c.w && mouseY >= c.y && mouseY < c.y + CARD_H;
            ctx.fill(c.x, c.y, c.x + c.w, c.y + CARD_H, hover ? 0xFF1E1A10 : 0xFF15130D);
            Gfx.outline(ctx, c.x, c.y, c.w, CARD_H, on ? 0x88FFC400 : 0x22FFFFFF);
            if (on) ctx.fill(c.x + 1, c.y + 1, c.x + c.w - 1, c.y + 2, Theme.YELLOW);
            String g = c.mod.glyph();
            Gfx.push(ctx);
            Gfx.translate(ctx, c.x + c.w / 2f, c.y + 7);
            Gfx.scale(ctx, 2f);
            ctx.drawString(font, g, -font.width(g) / 2, 0, on ? Theme.YELLOW : 0xFF6F6850, true);
            Gfx.pop(ctx);
            String n = fit(font, c.mod.name, c.w - 6);
            ctx.drawString(font, n, c.x + (c.w - font.width(n)) / 2, c.y + 28, on ? Theme.TEXT : Theme.TEXT_DIM, false);
            if (c.mod.isNew) {
                ctx.fill(c.x + c.w - 24, c.y + 4, c.x + c.w - 4, c.y + 13, Theme.YELLOW);
                ctx.drawString(font, "NEW", c.x + c.w - 23, c.y + 5, 0xFF000000, false);
            }
        }
        if (canScrollDown) {
            String more = "▼ scroll for more";
            ctx.drawString(font, more, (width - font.width(more)) / 2, py() + ph() - 38, 0xFF6F6850, false);
        }
    }

    private void drawSettings(GuiGraphics ctx, int x, int y, int w) {
        int ry = y + TOP + 14;
        ctx.drawString(font, "HUD scale", x + 12, ry + 4, Theme.TEXT, false);
        ctx.drawString(font, "Size of every Solar HUD widget", x + 12, ry + 14 - 1, Theme.TEXT_DIM, false);
        Minecraft mc = Minecraft.getInstance();
        String key = dev.rclient.mods.MenuKey.boundName();
        ctx.drawString(font, "Menu key: " + key, x + 12, ry + 28, Theme.TEXT, false);
        ctx.drawString(font, "Reset", x + 12, ry + 52, Theme.TEXT, false);
        ctx.drawString(font, RClient.NAME + " " + RClient.VERSION, x + 12, ry + 84, 0xFF6F6850, false);
    }

    static String fit(Font font, String s, int max) {
        if (font.width(s) <= max) return s;
        int end = s.length();
        while (end > 0 && font.width(s.substring(0, end)) + font.width("…") > max) end--;
        return s.substring(0, end) + "…";
    }

    /** Tab in the top bar: yellow underline when selected. */
    static final class TabButton extends SolarButton {
        private final boolean selected;

        TabButton(int x, int y, int w, int h, Icon icon, String label, boolean selected, Runnable onPress) {
            super(x, y, w, h, icon, Component.literal(label), onPress);
            this.selected = selected;
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            super.drawSolar(ctx);
            if (selected) ctx.fill(getX() + 1, getY() + getHeight() - 2, getX() + getWidth() - 1, getY() + getHeight(), Theme.YELLOW);
        }
    }

    /** Category filter chip: filled yellow when selected. */
    static final class ChipButton extends SolarButton {
        private final boolean selected;

        ChipButton(int x, int y, int w, int h, String label, boolean selected, Runnable onPress) {
            super(x, y, w, h, Component.literal(label), onPress);
            this.selected = selected;
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            if (!selected) { super.drawSolar(ctx); return; }
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            ctx.fill(x, y, x + w, y + h, Theme.YELLOW);
            Font font = Minecraft.getInstance().font;
            String s = getMessage().getString();
            ctx.drawString(font, s, x + (w - font.width(s)) / 2, y + (h - 8) / 2, 0xFF000000, false);
        }
    }

    /** Enabled / Disabled switch on a mod card. */
    static final class ToggleButton extends SolarButton {
        private final SolarMod mod;

        ToggleButton(int x, int y, int w, int h, SolarMod mod) {
            super(x, y, w, h, Component.literal(mod.enabled() ? "Enabled" : "Disabled"), () -> {});
            this.mod = mod;
        }

        //? if >=1.21.9 {
        /*@Override
        public void onPress(net.minecraft.client.input.InputWithModifiers input) {
            flip();
        }
        *///?} else {
        @Override
        public void onPress() {
            flip();
        }
        //?}

        private void flip() {
            mod.setEnabled(!mod.enabled());
            setMessage(Component.literal(mod.enabled() ? "Enabled" : "Disabled"));
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean on = mod.enabled(), hot = hot();
            ctx.fill(x, y, x + w, y + h, on ? (hot ? Theme.YELLOW_LIGHT : Theme.YELLOW) : (hot ? 0xFF2A2516 : 0xFF1E1B12));
            if (!on) Gfx.outline(ctx, x, y, w, h, hot ? Theme.YELLOW : 0x33FFFFFF);
            Font font = Minecraft.getInstance().font;
            String s = getMessage().getString();
            ctx.drawString(font, s, x + (w - font.width(s)) / 2, y + (h - 8) / 2, on ? 0xFF000000 : Theme.TEXT_DIM, false);
        }
    }
}
