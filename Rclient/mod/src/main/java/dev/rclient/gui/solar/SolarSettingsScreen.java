package dev.rclient.gui.solar;

import dev.rclient.compat.Gfx;
import dev.rclient.mods.HudMod;
import dev.rclient.mods.Setting;
import dev.rclient.mods.SolarMod;
import dev.rclient.mods.SolarMods;
import dev.rclient.oneconfig.SolarConfigCards;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Solar Settings (from the Right Shift screen): tabs on the left (Mods, Settings, Cosmetics, Profiles). Mods shows
 * every Solar mod and every Polyfrost mod OneConfig ships ({@link ExternalMod}, read by OneConfigMods) as a card with
 * its Enabled/Disabled switch; a card's options open in the same panel. Solar changes are saved to solar-mods.json at
 * once, Polyfrost changes through OneConfig, so OneConfig's own menu shows the same values.
 */
public class SolarSettingsScreen extends Screen {
    /** What a card shows: the mod's name and whether it is on (its border lights up). */
    private record CardInfo(String name, java.util.function.BooleanSupplier on) {}

    private static final ResourceLocation LOGO = Gfx.id("rclient", "icon.png");
    private static final int SIDEBAR = 86, HEADER = 28, CARD_H = 46, GAP = 6, ROW_H = 24, CONTROL_W = 120;
    private static final int[] PALETTE = {0xFFFFFFFF, 0xFFFFC400, 0xFFFF5A5A, 0xFF7AE85A, 0xFF3AC8FF, 0xFFA06BFF,
            0xFFFF6BD8, 0xFF000000};

    enum Tab { MODS, SETTINGS, COSMETICS, PROFILES }

    private final Screen parent;
    private final Screen oneConfig;
    private Tab tab = Tab.MODS;
    private SolarMod open;
    private ExternalMod openExt;
    /** The Polyfrost mods, read from OneConfig once when the panel opens (empty without OneConfig). */
    private List<ExternalMod> external;
    private int scroll;
    private int contentHeight;
    /** What render() draws next to the widgets: card boxes and row labels. */
    private final List<int[]> cards = new ArrayList<>();
    private final List<CardInfo> cardMods = new ArrayList<>();
    private final List<Object[]> labels = new ArrayList<>();

    public SolarSettingsScreen(Screen parent, Screen oneConfig) {
        super(Component.literal("Solar Settings"));
        this.parent = parent;
        this.oneConfig = oneConfig;
    }

    private int pw() { return Math.min(460, width - 24); }
    private int ph() { return Math.min(280, height - 24); }
    private int px() { return (width - pw()) / 2; }
    private int py() { return (height - ph()) / 2; }
    private int cx() { return px() + SIDEBAR + 8; }
    private int cy() { return py() + HEADER + 6; }
    private int cw() { return pw() - SIDEBAR - 16; }
    private int ch() { return ph() - HEADER - 12; }

    @Override
    protected void init() {
        if (external == null) {
            external = dev.rclient.oneconfig.Rconfig.present() ? dev.rclient.oneconfig.OneConfigMods.list() : List.of();
        }
        cards.clear();
        cardMods.clear();
        labels.clear();
        int x = px(), y = py();
        addRenderableWidget(SolarButton.iconOnly(x + pw() - 22, y + 5, 18, Icon.QUIT, "Close", this::onClose));
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            String name = t.name().charAt(0) + t.name().substring(1).toLowerCase(Locale.ROOT);
            SolarButton b = new SolarButton(x + 6, y + HEADER + 6 + i * 22, SIDEBAR - 12, 18, Component.literal(name), () -> {
                tab = t;
                open = null;
                openExt = null;
                scroll = 0;
                rebuildWidgets();
            });
            b.active = tab != t || open != null || openExt != null;
            addRenderableWidget(b);
        }
        if (open != null) settingsPage(open, true);
        else if (openExt != null) externalPage(openExt);
        else switch (tab) {
            case MODS -> modCards();
            case SETTINGS -> settingsPage(SolarMods.GLOBAL, false);
            case COSMETICS -> cosmetics();
            case PROFILES -> profiles();
        }
    }

    /** Adds a widget only when it is fully inside the scrolled content area. */
    private void place(net.minecraft.client.gui.components.AbstractWidget w) {
        if (w.getY() >= cy() && w.getY() + w.getHeight() <= cy() + ch()) addRenderableWidget(w);
    }

    private boolean visible(int y, int h) {
        return y >= cy() && y + h <= cy() + ch();
    }

    // ---------------------------------------------------------------- tabs

    private void modCards() {
        List<SolarMod> mods = SolarMods.all().stream().filter(m -> m != SolarMods.GLOBAL).toList();
        int cols = Math.max(1, (cw() + GAP) / (110 + GAP));
        int w = (cw() - (cols - 1) * GAP) / cols;
        int total = mods.size() + external.size();
        contentHeight = ((total + cols - 1) / cols) * (CARD_H + GAP);
        for (int i = mods.size(); i < total; i++) {
            ExternalMod m = external.get(i - mods.size());
            int x = cx() + (i % cols) * (w + GAP), y = cy() + (i / cols) * (CARD_H + GAP) - scroll;
            if (!visible(y, CARD_H)) continue;
            cards.add(new int[]{x, y, w, CARD_H});
            cardMods.add(new CardInfo(m.name(), () -> m.enabled() == null || m.enabled().on()));
            boolean options = !m.options().isEmpty() || m.more() != null;
            int tw = options ? w - 30 : w - 8;
            if (m.enabled() != null) {
                addRenderableWidget(new SolarButton(x + 4, y + CARD_H - 21, tw, 16,
                        Component.literal(m.enabled().on() ? "Enabled" : "Disabled"), () -> {
                    m.enabled().set().accept(!m.enabled().on());
                    rebuildWidgets();
                }));
            }
            if (options) {
                addRenderableWidget(SolarButton.iconOnly(x + w - 22, y + CARD_H - 21, 18, Icon.OPTIONS, m.name() + " options", () -> {
                    openExt = m;
                    scroll = 0;
                    rebuildWidgets();
                }));
            }
        }
        for (int i = 0; i < mods.size(); i++) {
            SolarMod m = mods.get(i);
            int x = cx() + (i % cols) * (w + GAP), y = cy() + (i / cols) * (CARD_H + GAP) - scroll;
            if (!visible(y, CARD_H)) continue;
            cards.add(new int[]{x, y, w, CARD_H});
            cardMods.add(new CardInfo(m.name, m::enabled));
            boolean options = !m.settings().isEmpty() || !m.actions().isEmpty() || m instanceof HudMod;
            int tw = options ? w - 30 : w - 8;
            if (m.hasSwitch()) {
                addRenderableWidget(new SolarButton(x + 4, y + CARD_H - 21, tw, 16,
                        Component.literal(m.enabled() ? "Enabled" : "Disabled"), () -> {
                    m.setEnabled(!m.enabled());
                    changed();
                }));
            }
            if (options) {
                addRenderableWidget(SolarButton.iconOnly(x + w - 22, y + CARD_H - 21, 18, Icon.OPTIONS, m.name + " options", () -> {
                    open = m;
                    scroll = 0;
                    rebuildWidgets();
                }));
            }
        }
    }

    /** One mod's options (or the global settings): a row per setting, the control on the right. */
    private void settingsPage(SolarMod m, boolean withBack) {
        int y = cy() - scroll;
        int right = cx() + cw() - CONTROL_W;
        if (withBack) {
            place(new SolarButton(cx(), y, 60, 16, Icon.BACK, Component.literal("Back"), () -> {
                open = null;
                scroll = 0;
                rebuildWidgets();
            }));
            if (m.hasSwitch()) {
                place(new SolarButton(right, y, CONTROL_W, 16, Component.literal(m.enabled() ? "Enabled" : "Disabled"), () -> {
                    m.setEnabled(!m.enabled());
                    changed();
                }));
            }
            labelAt(m.name, cx() + 66, y + 4, Theme.YELLOW);
            y += ROW_H;
        }
        for (Setting<?> s : m.settings()) {
            if (visible(y, 16)) labelAt(s.label(), cx(), y + 4, Theme.TEXT);
            place(control(s, right, y));
            y += ROW_H;
        }
        for (SolarMod.Action a : m.actions()) {
            if (visible(y, 16)) labelAt(a.title(), cx(), y + 4, Theme.TEXT);
            place(new SolarButton(right, y, CONTROL_W, 16, Component.literal(a.button()), () -> {
                a.run().run();
                changed();
            }));
            y += ROW_H;
        }
        if (m instanceof HudMod || m == SolarMods.GLOBAL) {
            if (visible(y, 16)) labelAt("Position on screen", cx(), y + 4, Theme.TEXT);
            place(new SolarButton(right, y, CONTROL_W, 16, Component.literal("Move"), () -> show(parent)));
            y += ROW_H;
        }
        if (m.settings().isEmpty() && m.actions().isEmpty() && !(m instanceof HudMod)) {
            labelAt("This mod has no options.", cx(), y + 4, Theme.TEXT_DIM);
        }
        contentHeight = y + scroll - cy();
    }

    /** A Polyfrost mod's options: grouped under their OneConfig section names, the control on the right. */
    private void externalPage(ExternalMod m) {
        int y = cy() - scroll;
        int right = cx() + cw() - CONTROL_W;
        place(new SolarButton(cx(), y, 60, 16, Icon.BACK, Component.literal("Back"), () -> {
            openExt = null;
            scroll = 0;
            rebuildWidgets();
        }));
        if (m.enabled() != null) {
            place(new SolarButton(right, y, CONTROL_W, 16, Component.literal(m.enabled().on() ? "Enabled" : "Disabled"), () -> {
                m.enabled().set().accept(!m.enabled().on());
                rebuildWidgets();
            }));
        }
        if (visible(y, 16)) labelAt(m.name(), cx() + 66, y + 4, Theme.YELLOW);
        y += ROW_H;
        String section = "";
        for (ExternalMod.Option o : m.options()) {
            if (!o.shown().getAsBoolean()) continue;
            if (!o.section().isEmpty() && !o.section().equals(section)) {
                section = o.section();
                if (visible(y, 12)) wideLabel(section.toUpperCase(Locale.ROOT), cx(), y + 6, Theme.YELLOW);
                y += 18;
            }
            if (visible(y, 16)) labelAt(o.label(), cx(), y + 4, Theme.TEXT);
            place(externalControl(o, right, y));
            y += ROW_H;
        }
        if (m.more() != null) {
            if (visible(y, 16)) labelAt("Key binds and text", cx(), y + 4, Theme.TEXT_DIM);
            place(new SolarButton(right, y, CONTROL_W, 16, Component.literal("More in OneConfig"), m.more()));
            y += ROW_H;
        }
        contentHeight = y + scroll - cy();
    }

    private net.minecraft.client.gui.components.AbstractWidget externalControl(ExternalMod.Option o, int x, int y) {
        return switch (o.kind()) {
            case TOGGLE -> new SolarButton(x, y, CONTROL_W, 16, Component.literal(o.on() ? "On" : "Off"), () -> {
                o.set().accept(!o.on());
                rebuildWidgets();
            });
            case SLIDER -> new SolarSlider(x, y, CONTROL_W, 16, o.min(), o.max(),
                    o.step() > 0 ? o.step() : ((o.max() - o.min()) > 4 ? 0.1 : 0.05), o.number(),
                    v -> o.whole() ? String.valueOf((long) Math.round(v)) : String.format(Locale.ROOT, "%.2f", v),
                    v -> o.set().accept(v));
            case CYCLE -> new SolarButton(x, y, CONTROL_W, 16,
                    Component.literal(o.index() >= 0 && o.index() < o.choices().size() ? o.choices().get(o.index()) : "?"), () -> {
                o.set().accept(ExternalMod.nextIndex(o.index(), o.choices().size()));
                rebuildWidgets();
            });
            case COLOR -> new SolarButton(x, y, CONTROL_W, 16, Component.literal(Setting.Color.hex(o.argb())), () -> {
                o.set().accept(nextColor(o.argb()));
                rebuildWidgets();
            });
            case BUTTON -> new SolarButton(x, y, CONTROL_W, 16, Component.literal(String.valueOf(o.get().get())), () -> {
                o.press().run();
                rebuildWidgets();
            });
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private net.minecraft.client.gui.components.AbstractWidget control(Setting<?> s, int x, int y) {
        if (s instanceof Setting.Bool b) {
            return new SolarButton(x, y, CONTROL_W, 16, Component.literal(b.get() ? "On" : "Off"), () -> {
                b.toggle();
                changed();
            });
        }
        if (s instanceof Setting.Choice c) {
            return new SolarButton(x, y, CONTROL_W, 16, Component.literal(SolarConfigCards.label(c.get())), () -> {
                c.next();
                changed();
            });
        }
        if (s instanceof Setting.Int i) {
            return new SolarSlider(x, y, CONTROL_W, 16, i.min, i.max, 1, i.get(), v -> String.valueOf((int) v), v -> {
                i.set((int) Math.round(v));
                saveQuietly();
            });
        }
        if (s instanceof Setting.Float f) {
            double step = (f.max - f.min) > 4 ? 0.1 : 0.05;
            return new SolarSlider(x, y, CONTROL_W, 16, f.min, f.max, step, f.get(),
                    v -> String.format(Locale.ROOT, "%.2f", v), v -> {
                f.set((float) v);
                saveQuietly();
            });
        }
        if (s instanceof Setting.Color c) {
            return new SolarButton(x, y, CONTROL_W, 16, Component.literal(Setting.Color.hex(c.get())), () -> {
                c.set(nextColor(c.get()));
                changed();
            });
        }
        return new SolarButton(x, y, CONTROL_W, 16, Component.literal(String.valueOf(s.get())), () -> {});
    }

    /** The next colour of the palette after argb (the first one if argb isn't in it). */
    static int nextColor(int argb) {
        for (int i = 0; i < PALETTE.length; i++) if (PALETTE[i] == argb) return PALETTE[(i + 1) % PALETTE.length];
        return PALETTE[0];
    }

    private void cosmetics() {
        int y = cy();
        wideLabel("Capes, hats, wings, pets and emotes.", cx(), y, Theme.TEXT);
        addRenderableWidget(new SolarButton(cx(), y + 14, 140, 20, Icon.WARDROBE, Component.literal("Open Wardrobe"),
                () -> show(new WardrobeScreen(this))));
        int ly = y + 46;
        for (String line : wrap("Solar+ supporters get a blue badge, the Solar+ cape, wings, halo and coins. Open the launcher and choose Solar+.", cw() - 4)) {
            wideLabel(line, cx(), ly, Theme.TEXT_DIM);
            ly += 12;
        }
        contentHeight = 0;
    }

    private void profiles() {
        int y = cy();
        int right = cx() + cw() - CONTROL_W;
        labelAt("A HUD layout for each server", cx(), y + 4, Theme.TEXT);
        addRenderableWidget(new SolarButton(right, y, CONTROL_W, 16,
                Component.literal(SolarMods.GLOBAL.hudPerServer.get() ? "On" : "Off"), () -> {
            SolarMods.GLOBAL.hudPerServer.toggle();
            changed();
        }));
        y += ROW_H;
        String layout = SolarMods.GLOBAL.hudPerServer.get()
                ? (dev.rclient.mods.HudProfiles.DEFAULT.equals(SolarMods.layoutName()) ? "singleplayer & menus" : SolarMods.layoutName())
                : "one layout for every server";
        labelAt("Now editing: " + layout, cx(), y + 4, Theme.TEXT_DIM);
        y += ROW_H;
        labelAt("Move the HUD widgets", cx(), y + 4, Theme.TEXT);
        addRenderableWidget(new SolarButton(right, y, CONTROL_W, 16, Component.literal("Edit layout"),
                () -> show(parent)));
        y += ROW_H;
        labelAt("Put every widget back", cx(), y + 4, Theme.TEXT);
        addRenderableWidget(new SolarButton(right, y, CONTROL_W, 16, Component.literal("Reset positions"), () -> {
            SolarMods.resetPositions();
            for (HudMod m : SolarMods.hudMods()) SolarMods.setPosition(m, m.defaultPosition());
            changed();
        }));
        contentHeight = 0;
    }

    // ---------------------------------------------------------------- helpers

    private void labelAt(String text, int x, int y, int color) {
        labels.add(new Object[]{text, x, y, color, cw() - CONTROL_W - 8});
    }

    /** Splits {@code text} into lines no wider than {@code max} pixels, at spaces. */
    private java.util.List<String> wrap(String text, int max) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && font.width(next) > max) { lines.add(line); line = word; } else line = next;
        }
        if (!line.isEmpty()) lines.add(line);
        return lines;
    }

    /** A label with no control next to it: it may use the whole content width. */
    private void wideLabel(String text, int x, int y, int color) {
        labels.add(new Object[]{text, x, y, color, cw() - 4});
    }

    private void saveQuietly() {
        SolarMods.save();
        SolarConfigCards.refresh();
    }

    private void changed() {
        saveQuietly();
        rebuildWidgets();
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        int max = Math.max(0, contentHeight - ch());
        int next = Math.max(0, Math.min(max, scroll - (int) Math.signum(scrollY) * 20));
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        int x = px(), y = py(), w = pw(), h = ph();
        ctx.fill(x, y, x + w, y + h, 0xF0141414);
        ctx.fill(x, y, x + w, y + HEADER, 0xF00C0C0C);
        ctx.fill(x, y + HEADER, x + SIDEBAR, y + h, 0xF0101010);
        border(ctx, x, y, w, h, Theme.YELLOW);
        ctx.fill(x, y + HEADER, x + w, y + HEADER + 1, 0x66FFC400);
        ctx.fill(x + SIDEBAR, y + HEADER, x + SIDEBAR + 1, y + h, 0x66FFC400);
        for (int i = 0; i < cards.size(); i++) {
            int[] c = cards.get(i);
            boolean on = cardMods.get(i).on().getAsBoolean();
            ctx.fill(c[0], c[1], c[0] + c[2], c[1] + c[3], 0xF01C1C1C);
            border(ctx, c[0], c[1], c[2], c[3], on ? 0xAAFFC400 : 0x44FFFFFF);
        }
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int x = px(), y = py();
        Gfx.blit(ctx, LOGO, x + 8, y + 6, 0, 0, 16, 16, 512, 512, 512, 512, 0xFFFFFFFF);
        ctx.drawString(font, "Solar Settings", x + 30, y + 10, Theme.YELLOW, true);
        for (int i = 0; i < cards.size(); i++) {
            int[] c = cards.get(i);
            CardInfo m = cardMods.get(i);
            ctx.drawString(font, SolarUi.fit(font, m.name(), c[2] - 10), c[0] + 5, c[1] + 6, Theme.YELLOW, false);
        }
        for (Object[] l : labels) {
            ctx.drawString(font, SolarUi.fit(font, (String) l[0], (int) l[4]), (int) l[1], (int) l[2], (int) l[3], false);
        }
    }

    private static void border(GuiGraphics ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x, y, x + w, y + 1, color);
        ctx.fill(x, y + h - 1, x + w, y + h, color);
        ctx.fill(x, y, x + 1, y + h, color);
        ctx.fill(x + w - 1, y, x + w, y + h, color);
    }

    @Override
    public void onClose() {
        SolarMods.save();
        show(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Through a local named mc so the 26.2+ rewrite (mc.setScreen -> mc.gui.setScreen) applies. */
    private static void show(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(screen);
    }
}
