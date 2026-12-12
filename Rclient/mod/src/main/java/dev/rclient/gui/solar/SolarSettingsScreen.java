package dev.rclient.gui.solar;

import dev.rclient.compat.Gfx;
import dev.rclient.gui.solar.SettingsWidgets.Hitbox;
import dev.rclient.gui.solar.SettingsWidgets.Pill;
import dev.rclient.gui.solar.SettingsWidgets.Select;
import dev.rclient.gui.solar.SettingsWidgets.Slider;
import dev.rclient.gui.solar.SettingsWidgets.Swatch;
import dev.rclient.gui.solar.SettingsWidgets.Toggle;
import dev.rclient.media.MediaState;
import dev.rclient.mods.Category;
import dev.rclient.mods.HudMod;
import dev.rclient.mods.Setting;
import dev.rclient.mods.SolarMod;
import dev.rclient.mods.SolarMods;
import dev.rclient.mods.impl.MusicPlayer;
import dev.rclient.oneconfig.SolarConfigCards;
import dev.rclient.util.Theme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * Solar Settings (from the Right Shift screen). A rounded panel with a sidebar (Mods, Settings, Cosmetics, Profiles)
 * and the page on the right. Mods shows every Solar mod and every Polyfrost mod OneConfig ships ({@link ExternalMod},
 * read by OneConfigMods) as a card with an animated switch, filter chips and a search box; a click on a card opens its
 * options in the same panel as rows of switches, sliders, pickers and colour swatches. The Music Player's page has a
 * live "now playing" card with play/pause, next and previous. Solar changes are saved to solar-mods.json at once,
 * Polyfrost changes through OneConfig, so OneConfig's own menu shows the same values.
 */
public class SolarSettingsScreen extends Screen {
    /** A mod card: what renderBackground/render draw under its widgets. */
    /** {@code on} is null for a mod without an on/off switch. */
    private record Card(int x, int y, int w, int h, String name, String desc, String glyph, BooleanSupplier on,
                        boolean isNew, String tag) {
        boolean lit() { return on != null && on.getAsBoolean(); }
    }

    /** A text label drawn by render(). */
    private record Label(String text, int x, int y, int color, int maxW, boolean bold) {}

    private static final ResourceLocation LOGO = Gfx.id("rclient", "icon.png");
    private static final int ROW_H = 20, ROW_GAP = 3, CTRL_H = 14;
    private static final int[] PALETTE = {0xFFFFFFFF, 0xFFFFC400, 0xFFFF8A00, 0xFFFF5A5A, 0xFFFF6BD8, 0xFFA06BFF,
            0xFF5A7BFF, 0xFF3AC8FF, 0xFF3AE0B0, 0xFF7AE85A, 0xFF9A9AA6, 0xFF000000};

    enum Tab {
        MODS(Icon.MODS), SETTINGS(Icon.OPTIONS), COSMETICS(Icon.WARDROBE), PROFILES(Icon.PROFILE);
        final Icon icon;
        Tab(Icon icon) { this.icon = icon; }
        String label() { return name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT); }
    }

    /** Filter chips above the mod cards. */
    enum Filter {
        ALL("All"), HUD("HUD"), PVP("PvP"), UTILITY("Utility"), NEW("New"), ADDONS("Add-ons");
        final String label;
        Filter(String label) { this.label = label; }
    }

    private final Screen parent;
    private final Screen oneConfig;
    private Tab tab = Tab.MODS;
    private Filter filter = Filter.ALL;
    private String query = "";
    /** Filter on a big add-on page (SoundTweaks, OverflowParticles, ...). */
    private String optionQuery = "";
    private EditBox search;
    private SolarMod open;
    private ExternalMod openExt;
    /** The bundle's other mods (OneConfigMods, AddonMods), read once when the panel opens. */
    private List<ExternalMod> external;
    private int scroll;
    private int contentHeight;
    private final List<Card> cards = new ArrayList<>();
    private final List<int[]> rows = new ArrayList<>();
    /** Orange warning banners {x, y, w, h}. */
    private final List<int[]> warnings = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private String title = "", subtitle = "";
    /** Text, number and list fields on the page: their rounded boxes are drawn by renderBackground. */
    private final List<EditBox> inputs = new ArrayList<>();
    /** The key bind waiting for a key press (Esc unbinds it), or null. */
    private ExternalMod.Option listening;
    /** Top of the now-playing card on the Music Player page (-1: not shown). */
    private int playerY = -1;

    public SolarSettingsScreen(Screen parent, Screen oneConfig) {
        super(Component.literal("Solar Settings"));
        this.parent = parent;
        this.oneConfig = oneConfig;
    }

    private String pendingExternal;

    /** Opens an add-on's options page (by card name) once the panel has read the add-ons (game tests). */
    public SolarSettingsScreen showingAddon(String name) {
        pendingExternal = name;
        return this;
    }

    /** The add-on cards (OneConfig and other bundle mods), read when the panel first opened. */
    public List<ExternalMod> addons() {
        return external == null ? List.of() : external;
    }

    /** Opens a mod's options page at once (game tests, links from other screens). */
    public SolarSettingsScreen showing(SolarMod m) {
        open = m;
        return this;
    }

    // ---------------------------------------------------------------- layout

    private int pw() { return Math.min(620, width - 16); }
    private int ph() { return Math.min(370, height - 16); }
    private int px() { return (width - pw()) / 2; }
    private int py() { return (height - ph()) / 2; }
    private int sidebar() { return pw() >= 520 ? 112 : 92; }
    private int cx() { return px() + sidebar() + 10; }
    private int cw() { return pw() - sidebar() - 20; }
    /** Top of the scrolled list: under the page header (and the chips on the Mods tab). */
    private int cy() { return py() + (showChips() ? 50 + 16 * (chipRows() - 1) : 32); }

    /** Rows the Cosmetics tab's slot chips take (the Mods filters always fit on one). */
    private int chipRows() {
        if (tab != Tab.COSMETICS || wardrobe == null || wardrobe.wardrobe == null) return 1;
        int x = 0, rows = 1;
        for (String n : Wardrobe.SLOT_NAMES) {
            int w = font.width(n) + 14;
            if (x + w > cw()) {
                rows++;
                x = 0;
            }
            x += w + 4;
        }
        return rows;
    }
    private int ch() { return py() + ph() - 8 - cy(); }
    private int controlW() { return Math.min(130, cw() / 2 - 8); }

    private boolean showChips() {
        return (tab == Tab.MODS || tab == Tab.COSMETICS) && open == null && openExt == null;
    }

    /** The Mods tab's card grid scrolls by whole rows of cards. */
    private boolean modGrid() {
        return tab == Tab.MODS && open == null && openExt == null;
    }

    @Override
    protected void init() {
        if (external == null) {
            external = ExternalMod.merge(
                    dev.rclient.oneconfig.Rconfig.present() ? dev.rclient.oneconfig.OneConfigMods.list() : List.of(),
                    dev.rclient.addons.AddonMods.list());
        }
        if (pendingExternal != null) {
            String want = pendingExternal;
            pendingExternal = null;
            openExt = external.stream().filter(m -> m.name().equalsIgnoreCase(want)).findFirst().orElse(null);
        }
        cards.clear();
        rows.clear();
        warnings.clear();
        labels.clear();
        inputs.clear();
        items.clear();
        searchShown = false;
        playerY = -1;
        subtitle = "";
        int x = px(), y = py();
        addRenderableWidget(Pill.icon(x + pw() - 22, y + 7, 16, Pill.Style.GHOST, () -> Icon.QUIT, "Close", this::onClose));
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            addRenderableWidget(new NavButton(x + 6, navY(i), sidebar() - 12, 18, t, () -> {
                tab = t;
                dev.rclient.cosmetic.CapeManager.clearPreview();
                listening = null;
                optionQuery = "";
                open = null;
                openExt = null;
                scroll = 0;
                rebuildWidgets();
            }));
        }
        addRenderableWidget(new Pill(x + 8, y + ph() - 26, sidebar() - 16, 18, Pill.Style.ACCENT, Icon.HUD, "Edit HUD",
                () -> show(new HudEditorScreen(this))));
        if (open != null) settingsPage(open, true);
        else if (openExt != null) externalPage(openExt);
        else switch (tab) {
            case MODS -> modCards();
            case SETTINGS -> settingsPage(SolarMods.GLOBAL, false);
            case COSMETICS -> cosmetics();
            case PROFILES -> profiles();
        }
        int maxScroll = Math.max(0, contentHeight - ch());
        if (modGrid()) maxScroll = (maxScroll + 57) / 58 * 58;
        scroll = Math.max(0, Math.min(scroll, maxScroll));
    }

    private int navY(int i) { return py() + 42 + i * 21; }

    /** Adds a widget only when it is fully inside the scrolled content area. */
    private void place(AbstractWidget w) {
        if (visible(w.getY(), w.getHeight())) addRenderableWidget(w);
    }

    private boolean visible(int y, int h) {
        return y >= cy() && y + h <= cy() + ch();
    }

    // ---------------------------------------------------------------- Mods tab

    /** The search field in the page header (its box is drawn by renderBackground); typing filters the page. */
    private void searchBox(String hint, String value, java.util.function.Consumer<String> onChange) {
        int sw = searchW();
        boolean focused = search != null && search.isFocused() && searchShown;
        search = new EditBox(font, searchX() + 18, py() + 12, sw - 22, 10, Component.literal(hint));
        search.setBordered(false);
        search.setHint(Component.literal(hint).withStyle(ChatFormatting.DARK_GRAY));
        search.setValue(value);
        search.setResponder(v -> {
            if (v.equals(value)) return;
            onChange.accept(v);
            scroll = 0;
            rebuildWidgets();
        });
        addRenderableWidget(search);
        searchShown = true;
        if (focused) setFocused(search);
    }

    private boolean searchShown;

    private int searchW() { return Math.min(130, cw() / 3); }

    /** Left of the search box: before the close button, and before the on/off switch on a mod's page. */
    private int searchX() { return px() + pw() - 28 - searchW() - (showChips() ? 0 : 36); }

    private boolean matches(String name, Category cat, boolean isNew, boolean addon) {
        if (!query.isBlank() && !name.toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT))) return false;
        return switch (filter) {
            case ALL -> true;
            case HUD -> cat == Category.HUD;
            case PVP -> cat == Category.PVP;
            case UTILITY -> cat == Category.MECHANIC;
            case NEW -> isNew;
            case ADDONS -> addon;
        };
    }

    private void modCards() {
        title = "Mods";
        // search box and chips
        searchBox("Search mods", query, v -> query = v);
        int chipX = cx();
        for (Filter f : Filter.values()) {
            if (f == Filter.ADDONS && external.isEmpty()) continue;
            int w = font.width(f.label) + 14;
            if (chipX + w > cx() + cw()) break;
            addRenderableWidget(new Pill(chipX, py() + 31, w, 14, Pill.Style.CHIP, (Icon) null, f.label, () -> {
                filter = f;
                scroll = 0;
                rebuildWidgets();
            }).selected(filter == f));
            chipX += w + 4;
        }

        List<SolarMod> mods = SolarMods.all().stream().filter(m -> m != SolarMods.GLOBAL)
                .filter(m -> matches(m.name, m.category, m.isNew, false)).toList();
        List<ExternalMod> ext = external.stream().filter(m -> matches(m.name(), null, false, true)).toList();
        long on = SolarMods.all().stream().filter(m -> m != SolarMods.GLOBAL && m.hasSwitch() && m.enabled()).count()
                + external.stream().filter(m -> m.enabled() != null && m.enabled().on()).count();
        subtitle = (SolarMods.all().size() + external.size()) + " mods  ·  " + on + " on";

        int gap = 6, cardH = 52;
        int cols = Math.max(1, (cw() - 4 + gap) / (128 + gap));
        int w = (cw() - 4 - (cols - 1) * gap) / cols;
        int total = mods.size() + ext.size();
        contentHeight = ((total + cols - 1) / cols) * (cardH + gap);
        if (total == 0) labels.add(new Label("No mods match \"" + query + "\".", cx(), cy() + 6, SettingsWidgets.DIM, cw(), false));
        for (int i = 0; i < total; i++) {
            int x = cx() + (i % cols) * (w + gap), y = cy() + (i / cols) * (cardH + gap) - scroll;
            if (!visible(y, cardH)) continue;
            if (i < mods.size()) solarCard(mods.get(i), x, y, w, cardH);
            else externalCard(ext.get(i - mods.size()), x, y, w, cardH);
        }
    }

    private void solarCard(SolarMod m, int x, int y, int w, int h) {
        boolean options = !m.settings().isEmpty() || !m.actions().isEmpty() || m instanceof HudMod;
        String tag = switch (m.category) { case HUD -> "HUD"; case PVP -> "PvP"; case MECHANIC -> "Utility"; };
        cards.add(new Card(x, y, w, h, m.name, m.description(), m.glyph(), m.hasSwitch() ? m::enabled : null, m.isNew, tag));
        if (m.hasSwitch()) {
            addRenderableWidget(new Toggle(x + 7, y + h - 19, "mod:" + m.id, m::enabled, () -> {
                m.setEnabled(!m.enabled());
                changed();
            }));
        }
        Runnable openIt = () -> {
            open = m;
            scroll = 0;
            rebuildWidgets();
        };
        if (options) addRenderableWidget(Pill.icon(x + w - 23, y + h - 21, 16, Pill.Style.GHOST, () -> Icon.OPTIONS, m.name + " options", openIt));
        addRenderableWidget(new Hitbox(x, y, w, h - 22, m.name, options ? openIt : () -> {
            if (!m.hasSwitch()) return;
            m.setEnabled(!m.enabled());
            changed();
        }));
    }

    private void externalCard(ExternalMod m, int x, int y, int w, int h) {
        boolean options = !m.options().isEmpty();
        long count = m.options().stream().filter(o -> o.kind() != ExternalMod.Kind.INFO).count();
        String desc = count + " option" + (count == 1 ? "" : "s");
        cards.add(new Card(x, y, w, h, m.name(), desc, glyphOf(m.name()), m.enabled() == null ? null : () -> m.enabled().on(), false, "Add-on"));
        if (m.enabled() != null) {
            addRenderableWidget(new Toggle(x + 7, y + h - 19, "ext:" + m.id(), () -> m.enabled().on(), () -> {
                m.enabled().set().accept(!m.enabled().on());
                rebuildWidgets();
            }));
        }
        Runnable openIt = () -> {
            openExt = m;
            scroll = 0;
            rebuildWidgets();
        };
        if (options) {
            addRenderableWidget(Pill.icon(x + w - 23, y + h - 21, 16, Pill.Style.GHOST, () -> Icon.OPTIONS, m.name() + " options", openIt));
            addRenderableWidget(new Hitbox(x, y, w, h - 22, m.name(), openIt));
        }
    }

    private static String glyphOf(String name) {
        String[] w = name.replaceAll("[^A-Za-z0-9 ]", " ").trim().split("\\s+");
        if (w.length > 1) return ("" + w[0].charAt(0) + w[1].charAt(0)).toUpperCase(Locale.ROOT);
        String caps = name.replaceAll("[^A-Z]", "");
        if (caps.length() >= 2) return caps.substring(0, 2);
        return name.substring(0, Math.min(2, name.length())).toUpperCase(Locale.ROOT);
    }

    // ---------------------------------------------------------------- option pages

    /** A row: rounded background, label on the left, control on the right. Returns the next row's y. */
    private int row(int y, String label, AbstractWidget control) {
        if (visible(y, ROW_H)) {
            rows.add(new int[] {cx(), y, cw() - 4, ROW_H});
            labels.add(new Label(label, cx() + 8, y + 6, Theme.TEXT, cw() - controlW() - 24, false));
            if (control != null) place(control);
        }
        return y + ROW_H + ROW_GAP;
    }

    private int controlX() { return cx() + cw() - 4 - controlW() - 4; }
    private int ctrlY(int rowY) { return rowY + (ROW_H - CTRL_H) / 2; }

    /** One mod's options (or the global settings): a row per setting, the control on the right. */
    private void settingsPage(SolarMod m, boolean withBack) {
        int y = cy() - scroll;
        if (withBack) {
            title = m.name;
            subtitle = m.description();
            addRenderableWidget(Pill.icon(cx(), py() + 9, 16, Pill.Style.PLAIN, () -> Icon.BACK, "Back", () -> {
                open = null;
                scroll = 0;
                rebuildWidgets();
            }));
            if (m.hasSwitch()) {
                addRenderableWidget(new Toggle(px() + pw() - 30 - 30, py() + 8, 30, 15, "mod:" + m.id, m::enabled, () -> {
                    m.setEnabled(!m.enabled());
                    changed();
                }));
            }
        } else {
            title = "Settings";
            subtitle = "For every HUD widget and the Solar menus";
        }
        if (m == SolarMods.MUSIC) {
            if (visible(y, 66)) playerY = y;
            placePlayer(y);
            y += 66 + ROW_GAP + 4;
        }
        for (Setting<?> s : m.settings()) y = row(y, s.label(), control(s, controlX(), ctrlY(y)));
        if (m != SolarMods.MUSIC) {
            for (SolarMod.Action a : m.actions()) {
                y = row(y, a.title(), new Pill(controlX(), ctrlY(y), controlW(), CTRL_H, Pill.Style.PLAIN, (Icon) null, a.button(), () -> {
                    a.run().run();
                    changed();
                }));
            }
        }
        if (m instanceof HudMod || m == SolarMods.GLOBAL) {
            y = row(y, "Position on screen", new Pill(controlX(), ctrlY(y), controlW(), CTRL_H, Pill.Style.PLAIN, Icon.HUD, "Move",
                    () -> show(new HudEditorScreen(this))));
        }
        if (m.settings().isEmpty() && m.actions().isEmpty() && !(m instanceof HudMod)) {
            labels.add(new Label("This mod has no options.", cx() + 2, y + 4, SettingsWidgets.DIM, cw(), false));
        }
        contentHeight = y + scroll - cy();
    }

    /** The Music Player's now-playing card: cover, title, artist, progress and the three transport buttons. */
    private void placePlayer(int y) {
        if (!visible(y, 66)) return;
        MusicPlayer mp = SolarMods.MUSIC;
        int bx = cx() + cw() - 4 - 10 - 3 * 20;
        int by = y + 66 - 10 - 18;
        place(Pill.icon(bx, by, 18, Pill.Style.PLAIN, () -> Icon.PREV, "Previous", MusicPlayer.SESSION::previous));
        place(Pill.icon(bx + 21, by, 18, Pill.Style.ACCENT, () -> mp.shown(false).playing() ? Icon.PAUSE : Icon.PLAY,
                "Play / Pause", MusicPlayer.SESSION::togglePlay));
        place(Pill.icon(bx + 42, by, 18, Pill.Style.PLAIN, () -> Icon.NEXT, "Next", MusicPlayer.SESSION::next));
    }

    private void drawPlayer(GuiGraphics ctx, int y) {
        MusicPlayer mp = SolarMods.MUSIC;
        mp.keepAlive();
        MediaState s = mp.shown(false);
        int x = cx(), w = cw() - 4, h = 66;
        SolarUi.roundBorder(ctx, x, y, w, h, 6, 0xFF1A1812, 0x40FFC400);
        SolarUi.gradient(ctx, x + 1, y + 1, w - 2, 12, 0x22FFC400, 0x00FFC400);
        int cover = 50;
        MusicPlayer.drawCover(ctx, x + 8, y + 8, cover, s.present() ? mp.cover() : null, Theme.YELLOW);
        int tx = x + 8 + cover + 10, tw = w - (tx - x) - 10;
        String app = s.present() ? s.appName().toUpperCase(Locale.ROOT) : "MUSIC PLAYER";
        ctx.drawString(font, (s.playing() ? "▶ " : "") + app, tx, y + 9, Theme.YELLOW, false);
        if (!s.present()) {
            ctx.drawString(font, Component.literal("Nothing playing").withStyle(ChatFormatting.BOLD), tx, y + 21, Theme.TEXT, false);
            String why = MusicPlayer.SESSION.problem();
            ctx.drawString(font, SolarUi.fit(font, why.isEmpty() ? "Play a song in Spotify or any player." : why, tw),
                    tx, y + 33, SettingsWidgets.DIM, false);
            return;
        }
        ctx.drawString(font, Component.literal(SolarUi.fit(font, s.title(), tw - 10)).withStyle(ChatFormatting.BOLD), tx, y + 21, Theme.TEXT, false);
        ctx.drawString(font, SolarUi.fit(font, s.artist(), tw - 70), tx, y + 32, SettingsWidgets.DIM, false);
        if (s.durationMs() > 0) {
            long now = System.currentTimeMillis();
            int barW = tw - 70 - 4, bx = tx, byy = y + 55;
            SolarUi.round(ctx, bx, byy, barW, 3, 1, 0xFF34343C);
            SolarUi.round(ctx, bx, byy, Math.max(2, Math.round(barW * s.progressAt(now))), 3, 1, Theme.YELLOW);
            String a = MediaState.time(s.positionAt(now)), b = MediaState.time(s.durationMs());
            ctx.drawString(font, a + " / " + b, bx, y + 43, 0xFF6E6E78, false);
        }
    }

    /** A Polyfrost mod's options: grouped under their section names, the control on the right. */
    private void externalPage(ExternalMod m) {
        title = m.name();
        subtitle = m.options().stream().filter(o -> o.kind() != ExternalMod.Kind.INFO).count() + " options";
        addRenderableWidget(Pill.icon(cx(), py() + 9, 16, Pill.Style.PLAIN, () -> Icon.BACK, "Back", () -> {
            openExt = null;
            scroll = 0;
            rebuildWidgets();
        }));
        if (m.enabled() != null) {
            addRenderableWidget(new Toggle(px() + pw() - 30 - 30, py() + 8, 30, 15, "ext:" + m.id(), () -> m.enabled().on(), () -> {
                m.enabled().set().accept(!m.enabled().on());
                rebuildWidgets();
            }));
        }
        if (m.options().size() > 25) searchBox("Search options", optionQuery, v -> optionQuery = v);
        String q = optionQuery.trim().toLowerCase(Locale.ROOT);
        int y = cy() - scroll;
        String warn = ExternalMod.warning(m.name());
        if (warn != null) y = warningRow(y, warn);
        String section = "";
        for (ExternalMod.Option o : m.options()) {
            if (!o.shown().getAsBoolean()) continue;
            if (!q.isEmpty() && !(o.label() + " " + o.section()).toLowerCase(Locale.ROOT).contains(q)) continue;
            if (!o.section().isEmpty() && !o.section().equals(section)) {
                section = o.section();
                if (visible(y, 14)) labels.add(new Label(section.toUpperCase(Locale.ROOT), cx() + 2, y + 5, Theme.YELLOW, cw(), true));
                y += 17;
            }
            y = switch (o.kind()) {
                case INFO -> note(y, String.valueOf(o.get().get()));
                case RANGE -> rangeRow(y, o);
                default -> row(y, o.label(), externalControl(o, controlX(), ctrlY(y)));
            };
        }
        contentHeight = y + scroll - cy();
    }

    private AbstractWidget externalControl(ExternalMod.Option o, int x, int y) {
        int w = controlW();
        return switch (o.kind()) {
            case TOGGLE -> new Toggle(x + w - 26, y, "opt:" + o.label() + o.section(), o::on, () -> {
                o.set().accept(!o.on());
                rebuildWidgets();
            });
            case SLIDER -> new Slider(x, y, w, CTRL_H, o.min(), o.max(),
                    o.step() > 0 ? o.step() : ((o.max() - o.min()) > 4 ? 0.1 : 0.05), o.number(),
                    v -> o.whole() ? String.valueOf((long) Math.round(v)) : String.format(Locale.ROOT, "%.2f", v),
                    v -> o.set().accept(v));
            case CYCLE -> new Select(x, y, w, CTRL_H,
                    o.index() >= 0 && o.index() < o.choices().size() ? o.choices().get(o.index()) : "?", () -> {
                o.set().accept(ExternalMod.nextIndex(o.index(), o.choices().size()));
                rebuildWidgets();
            });
            case COLOR -> new Swatch(x, y, w, CTRL_H, o.argb(), () -> {
                o.set().accept(nextColor(o.argb()));
                rebuildWidgets();
            });
            case BUTTON -> new Pill(x, y, w, CTRL_H, Pill.Style.PLAIN, (Icon) null, String.valueOf(o.get().get()), () -> {
                o.press().run();
                rebuildWidgets();
            });
            case KEYBIND -> new SettingsWidgets.KeyBind(x, y, w, CTRL_H, String.valueOf(o.get().get()), () -> listening == o, () -> {
                listening = listening == o ? null : o;
                rebuildWidgets();
            });
            case TEXT, LIST -> input(x, y, w, String.valueOf(o.get().get()), o.label(), v -> o.set().accept(v));
            case NUMBER -> input(x, y, w, numberText(o), o.label(), v -> {
                Double d = ExternalMod.parseNumber(v);
                if (d != null) o.set().accept(d);
            });
            case RANGE, INFO -> null;
        };
    }

    /** A text field in Solar style (its box is drawn by renderBackground); every change is saved at once. */
    private EditBox input(int x, int y, int w, String value, String name, java.util.function.Consumer<String> onChange) {
        EditBox box = new EditBox(font, x + 5, y + 3, w - 10, CTRL_H - 4, Component.literal(name));
        box.setBordered(false);
        box.setMaxLength(2048);
        box.setValue(value);
        box.moveCursorToStart(false);
        box.setResponder(onChange);
        inputs.add(box);
        return box;
    }

    private static String numberText(ExternalMod.Option o) {
        double v = o.number();
        return o.whole() ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%s", (float) v);
    }

    /** The warning shown on a disputed mod's page: an orange banner across the page. */
    private int warningRow(int y, String text) {
        List<String> lines = wrap(text, cw() - 36);
        int h = Math.max(ROW_H, lines.size() * 10 + 8);
        if (visible(y, h)) {
            warnings.add(new int[] {cx(), y, cw() - 4, h});
            int ly = y + 5;
            for (String l : lines) {
                labels.add(new Label(l, cx() + 22, ly, ExternalMod.WARNING_COLOR, cw() - 30, false));
                ly += 10;
            }
        }
        return y + h + ROW_GAP + 2;
    }

    /** Every text label on the page now (game tests check the warning). */
    public List<String> shownTexts() {
        return labels.stream().map(Label::text).toList();
    }

    /** A note (OneConfig info text): dim text across the whole row, wrapped. */
    private int note(int y, String text) {
        List<String> lines = wrap(text, cw() - 26);
        int h = Math.max(ROW_H, lines.size() * 10 + 8);
        if (visible(y, h)) {
            rows.add(new int[] {cx(), y, cw() - 4, h});
            int ly = y + 5;
            for (String l : lines) {
                labels.add(new Label(l, cx() + 8, ly, SettingsWidgets.DIM, cw() - 20, false));
                ly += 10;
            }
        }
        return y + h + ROW_GAP;
    }

    /** A from-to range: two sliders on one row, the first never past the second. */
    private int rangeRow(int y, ExternalMod.Option o) {
        if (!visible(y, ROW_H)) return y + ROW_H + ROW_GAP;
        double[] v = (double[]) o.get().get();
        double step = o.step() > 0 ? o.step() : o.whole() ? 1 : ((o.max() - o.min()) > 4 ? 0.1 : 0.05);
        java.util.function.DoubleFunction<String> fmt = d -> o.whole() ? String.valueOf((long) Math.round(d)) : String.format(Locale.ROOT, "%.1f", d);
        int w = controlW() + 30, half = (w - 4) / 2, x = cx() + cw() - 8 - w;
        rows.add(new int[] {cx(), y, cw() - 4, ROW_H});
        labels.add(new Label(o.label(), cx() + 8, y + 6, Theme.TEXT, x - cx() - 14, false));
        place(new Slider(x, ctrlY(y), half, CTRL_H, o.min(), o.max(), step, v[0], fmt, d -> {
            double[] cur = (double[]) o.get().get();
            o.set().accept(new double[] {Math.min(d, cur[1]), cur[1]});
        }));
        place(new Slider(x + half + 4, ctrlY(y), half, CTRL_H, o.min(), o.max(), step, v[1], fmt, d -> {
            double[] cur = (double[]) o.get().get();
            o.set().accept(new double[] {cur[0], Math.max(d, cur[0])});
        }));
        return y + ROW_H + ROW_GAP;
    }

    /** A key press while a key bind listens: binds it (Esc unbinds). True when the key was taken. */
    private boolean bindKey(int key) {
        if (listening == null) return false;
        listening.set().accept(key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE ? -1 : key);
        listening = null;
        rebuildWidgets();
        return true;
    }

    //? if >=1.21.9 {
    /*@Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
        if (bindKey(e.key())) return true;
        return super.keyPressed(e);
    }
    *///?} else {
    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (bindKey(key)) return true;
        return super.keyPressed(key, scan, mods);
    }
    //?}

    @SuppressWarnings({"unchecked", "rawtypes"})
    private AbstractWidget control(Setting<?> s, int x, int y) {
        int w = controlW();
        if (s instanceof Setting.Bool b) {
            return new Toggle(x + w - 26, y, "set:" + System.identityHashCode(b), b::get, () -> {
                b.toggle();
                changed();
            });
        }
        if (s instanceof Setting.Choice c) {
            return new Select(x, y, w, CTRL_H, SolarConfigCards.label(c.get()), () -> {
                c.next();
                changed();
            });
        }
        if (s instanceof Setting.Int i) {
            return new Slider(x, y, w, CTRL_H, i.min, i.max, 1, i.get(), v -> String.valueOf((int) v), v -> {
                i.set((int) Math.round(v));
                saveQuietly();
            });
        }
        if (s instanceof Setting.Float f) {
            double step = (f.max - f.min) > 4 ? 0.1 : 0.05;
            return new Slider(x, y, w, CTRL_H, f.min, f.max, step, f.get(),
                    v -> String.format(Locale.ROOT, "%.2f", v), v -> {
                f.set((float) v);
                saveQuietly();
            });
        }
        if (s instanceof Setting.Color c) {
            return new Swatch(x, y, w, CTRL_H, c.get(), () -> {
                c.set(nextColor(c.get()));
                changed();
            });
        }
        return new Pill(x, y, w, CTRL_H, Pill.Style.PLAIN, (Icon) null, String.valueOf(s.get()), () -> {});
    }

    /** The next colour of the palette after argb (the first one if argb isn't in it). */
    static int nextColor(int argb) {
        for (int i = 0; i < PALETTE.length; i++) if (PALETTE[i] == argb) return PALETTE[(i + 1) % PALETTE.length];
        return PALETTE[0];
    }

    // ---------------------------------------------------------------- other tabs

    // ---------------------------------------------------------------- Cosmetics tab (the wardrobe)

    private static final int PREVIEW_W = 104, ITEM_H = 30, ITEM_GAP = 6, ITEM_MIN_W = 104;

    /** An item card on the Cosmetics tab: drawn by renderBackground/render, hovered = previewed on your player. */
    private record ItemCard(int x, int y, int w, int h, Wardrobe.Choice choice, boolean worn) {}

    private Wardrobe wardrobe;
    private final List<ItemCard> items = new ArrayList<>();

    /** Opens on the Cosmetics tab (the Wardrobe buttons in the menus). */
    public SolarSettingsScreen showingCosmetics() {
        tab = Tab.COSMETICS;
        return this;
    }

    /** True once the Cosmetics tab has loaded the wardrobe or failed (game tests). */
    public boolean wardrobeSettled() {
        return wardrobe != null && wardrobe.settled();
    }

    private int gridX() { return cx() + PREVIEW_W + 8; }
    private int gridW() { return cw() - 4 - PREVIEW_W - 8; }

    private void cosmetics() {
        title = "Cosmetics";
        if (wardrobe == null) {
            wardrobe = new Wardrobe(this::rebuildWidgets);
            wardrobe.load();
        }
        Wardrobe wd = wardrobe;
        subtitle = wd.status != null ? wd.status
                : wd.wardrobe != null ? wd.wardrobe.coins() + " coins  ·  hover an item to try it on" : "Capes, hats, wings, pets and emotes";
        contentHeight = 0;
        if (wd.error != null) {
            labels.add(new Label(wd.error, gridX(), cy() + 6, 0xFFFF6B6B, gridW(), false));
            addRenderableWidget(new Pill(gridX(), cy() + 22, 90, 18, Pill.Style.ACCENT, Icon.RETRY, "Retry", () -> {
                wd.load();
                rebuildWidgets();
            }));
            return;
        }
        if (wd.wardrobe == null) {
            labels.add(new Label("Loading…", gridX(), cy() + 6, SettingsWidgets.DIM, gridW(), false));
            return;
        }
        // slot chips in the header row (like the Mods filters)
        // the slot chips: on one row when they fit, else on two (the list then starts a row lower)
        int chipGap = 4, chipY = py() + 31, chipX = cx();
        for (int i = 0; i < Wardrobe.SLOTS.length; i++) {
            int s = i;
            String label = Wardrobe.SLOT_NAMES[i];
            int w = font.width(label) + 14;
            if (chipX + w > cx() + cw()) {
                chipX = cx();
                chipY += 16;
            }
            addRenderableWidget(new Pill(chipX, chipY, w, 14, Pill.Style.CHIP, (Icon) null, label, () -> {
                wd.slot = s;
                wd.status = null;
                scroll = 0;
                dev.rclient.cosmetic.CapeManager.clearPreview();
                rebuildWidgets();
            }).selected(wd.slot == i));
            chipX += w + chipGap;
        }
        String slot = wd.slotId();
        if (slot.equals(Wardrobe.OUTFITS)) {
            outfitsPage(wd);
            return;
        }
        addRenderableWidget(new Pill(px() + pw() - 28 - 62, py() + 8, 58, 16, Pill.Style.PLAIN, Icon.GIFT, "Gift", () ->
                show(SocialScreens.gift(this, wd.slotItems(slot), wd.wardrobe.coins(), null, wd::refresh))));
        List<Wardrobe.Choice> choices = wd.choices(slot);
        int cols = Math.max(1, (gridW() + ITEM_GAP) / (ITEM_MIN_W + ITEM_GAP));
        int w = (gridW() - (cols - 1) * ITEM_GAP) / cols;
        contentHeight = ((choices.size() + cols - 1) / cols) * (ITEM_H + ITEM_GAP);
        if (choices.isEmpty()) labels.add(new Label("Nothing here yet. The launcher's Store has more.", gridX(), cy() + 6, SettingsWidgets.DIM, gridW(), false));
        String worn = wd.equipped(slot);
        for (int i = 0; i < choices.size(); i++) {
            Wardrobe.Choice c = choices.get(i);
            int x = gridX() + (i % cols) * (w + ITEM_GAP), y = cy() + (i / cols) * (ITEM_H + ITEM_GAP) - scroll;
            if (!visible(y, ITEM_H)) continue;
            items.add(new ItemCard(x, y, w, ITEM_H, c, c.id().equals(worn)));
            Hitbox hit = new Hitbox(x, y, w, ITEM_H, c.name(), () -> {
                if (wd.press(c)) {
                    dev.rclient.cosmetic.CapeManager.clearPreview();
                    SolarMods.save();
                    show(null);
                }
            });
            hit.active = c.available() && !wd.busy;
            addRenderableWidget(hit);
        }
    }

    private void outfitsPage(Wardrobe wd) {
        int x = gridX(), w = gridW(), y = cy() - scroll;
        if (wd.outfits == null) {
            if (wd.outfitsError == null) {
                if (!wd.busy) wd.outfits(null, null);
                labels.add(new Label("Loading…", x, cy() + 6, SettingsWidgets.DIM, w, false));
            } else {
                labels.add(new Label(wd.outfitsError, x, cy() + 6, 0xFFFF6B6B, w, false));
                addRenderableWidget(new Pill(x, cy() + 22, 90, 18, Pill.Style.ACCENT, Icon.RETRY, "Retry", () -> {
                    wd.outfitsError = null;
                    rebuildWidgets();
                }));
            }
            return;
        }
        if (visible(y, ROW_H)) {
            rows.add(new int[] {x, y, w, ROW_H});
            EditBox box = new EditBox(font, x + 8, y + 6, w - 80, 10, Component.literal("Outfit name"));
            box.setBordered(false);
            box.setMaxLength(20);
            box.setHint(Component.literal("Name, e.g. PvP").withStyle(ChatFormatting.DARK_GRAY));
            box.setValue(wd.outfitName);
            box.setResponder(v -> wd.outfitName = v);
            addRenderableWidget(box);
            Pill save = new Pill(x + w - 66, ctrlY(y), 60, CTRL_H, Pill.Style.ACCENT, (Icon) null, "Save outfit", wd::saveOutfit);
            save.active = !wd.busy;
            addRenderableWidget(save);
        }
        y += ROW_H + ROW_GAP;
        if (wd.outfits.outfits().isEmpty()) {
            labels.add(new Label("Save what you wear now as an outfit.", x + 2, y + 6, SettingsWidgets.DIM, w, false));
        }
        for (dev.rclient.solar.SocialJson.Outfit o : wd.outfits.outfits()) {
            if (visible(y, ROW_H)) {
                rows.add(new int[] {x, y, w, ROW_H});
                labels.add(new Label(o.name(), x + 8, y + 6, Theme.TEXT, w - 110, false));
                Pill wear = new Pill(x + w - 92, ctrlY(y), 60, CTRL_H, Pill.Style.PLAIN, (Icon) null, "Wear", () -> wd.applyOutfit(o));
                wear.active = !wd.busy;
                addRenderableWidget(wear);
                Pill del = new Pill(x + w - 28, ctrlY(y), 22, CTRL_H, Pill.Style.GHOST, (Icon) null,
                        wd.pendingDelete == o.id() ? "?" : "✖", () -> wd.deleteOutfit(o));
                del.active = !wd.busy;
                addRenderableWidget(del);
            }
            y += ROW_H + ROW_GAP;
        }
        contentHeight = y + scroll - cy();
    }

    /** Hovered item previews on your player; otherwise what you wear. */
    private void previewHovered(int mouseX, int mouseY) {
        if (tab != Tab.COSMETICS || wardrobe == null || open != null) return;
        String slot = wardrobe.slotId();
        if (!slot.equals("emote") && !slot.equals(Wardrobe.OUTFITS)) {
            for (ItemCard c : items) {
                if (mouseX >= c.x() && mouseX < c.x() + c.w() && mouseY >= c.y() && mouseY < c.y() + c.h()) {
                    dev.rclient.cosmetic.CapeManager.preview(slot, c.choice().id());
                    return;
                }
            }
        }
        dev.rclient.cosmetic.CapeManager.clearPreview();
    }

    private void drawItemBack(GuiGraphics ctx, ItemCard c, int mouseX, int mouseY) {
        boolean hot = c.choice().available() && mouseX >= c.x() && mouseX < c.x() + c.w() && mouseY >= c.y() && mouseY < c.y() + c.h();
        float hov = SettingsWidgets.anim("item:" + c.choice().id(), hot ? 1 : 0, 16);
        int border = c.worn() ? 0xDDFFC400 : Theme.lerp(0x22FFFFFF, 0xAAFFC400, hov);
        int fill = c.choice().available() ? Theme.lerp(SettingsWidgets.CARD, SettingsWidgets.CARD_HOT, hov) : 0xFF121216;
        SolarUi.roundBorder(ctx, c.x(), c.y(), c.w(), c.h(), 6, fill, border);
        if (c.worn()) SolarUi.gradient(ctx, c.x() + 2, c.y() + 1, c.w() - 4, 9, 0x22FFC400, 0x00FFC400);
    }

    private void drawItemText(GuiGraphics ctx, ItemCard c) {
        Wardrobe.Choice ch = c.choice();
        int tx = c.x() + 8, tw = c.w() - 16;
        int nameColor = ch.available() ? Theme.TEXT : 0xFF7A7A84;
        ctx.drawString(font, Component.literal(SolarUi.fit(font, ch.name(), tw)).withStyle(ChatFormatting.BOLD), tx, c.y() + 6, nameColor, false);
        String sub = c.worn() ? "✔ Wearing" : ch.available() ? (wardrobe.slotId().equals("emote") ? "Play" : "Owned") : "🔒 " + (ch.locked() == null ? "Locked" : ch.locked());
        int subColor = c.worn() ? Theme.YELLOW_LIGHT : ch.available() ? SettingsWidgets.DIM : 0xFF8A6A3A;
        ctx.drawString(font, SolarUi.fit(font, sub, tw), tx, c.y() + 17, subColor, false);
    }

    /** Your player beside the items: live 3D in a world, a flat skin view on the title screen. */
    private void drawWardrobePreview(GuiGraphics ctx, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        int x1 = cx(), y1 = cy(), x2 = cx() + PREVIEW_W, y2 = cy() + ch();
        if (mc.player != null) {
            int size = Math.max(30, Math.min(58, (y2 - y1) / 3));
            net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventoryFollowsMouse(ctx, x1, y1, x2, y2, size, 0.0625f, mouseX, mouseY, mc.player);
            return;
        }
        ResourceLocation skin;
        try {
            skin = dev.rclient.util.Branding.playerSkin();
        } catch (Throwable t) {
            return;
        }
        int s = 3, w = 16 * s, px0 = (x1 + x2) / 2 - w / 2, py0 = y1 + 14;
        Gfx.blit(ctx, skin, px0 + 4 * s, py0, 8, 8, 8 * s, 8 * s, 8, 8, 64, 64, -1);
        Gfx.blit(ctx, skin, px0 + 4 * s, py0, 40, 8, 8 * s, 8 * s, 8, 8, 64, 64, -1);
        Gfx.blit(ctx, skin, px0 + 4 * s, py0 + 8 * s, 20, 20, 8 * s, 12 * s, 8, 12, 64, 64, -1);
        Gfx.blit(ctx, skin, px0, py0 + 8 * s, 44, 20, 4 * s, 12 * s, 4, 12, 64, 64, -1);
        Gfx.blit(ctx, skin, px0 + 12 * s, py0 + 8 * s, 36, 52, 4 * s, 12 * s, 4, 12, 64, 64, -1);
        Gfx.blit(ctx, skin, px0 + 4 * s, py0 + 20 * s, 4, 20, 4 * s, 12 * s, 4, 12, 64, 64, -1);
        Gfx.blit(ctx, skin, px0 + 8 * s, py0 + 20 * s, 20, 52, 4 * s, 12 * s, 4, 12, 64, 64, -1);
        String note = "3D in a world";
        ctx.drawString(font, note, (x1 + x2 - font.width(note)) / 2, y2 - 12, SettingsWidgets.DIM, false);
    }

    private void profiles() {
        title = "Profiles";
        subtitle = "Your HUD layouts";
        int y = cy();
        int cX = controlX();
        y = row(y, "A HUD layout for each server", new Toggle(cX + controlW() - 26, ctrlY(y), "set:hudPerServer",
                SolarMods.GLOBAL.hudPerServer::get, () -> {
            SolarMods.GLOBAL.hudPerServer.toggle();
            changed();
        }));
        String layout = SolarMods.GLOBAL.hudPerServer.get()
                ? (dev.rclient.mods.HudProfiles.DEFAULT.equals(SolarMods.layoutName()) ? "Singleplayer & menus" : SolarMods.layoutName())
                : "One layout for every server";
        y = row(y, "Now editing", new Pill(cX, ctrlY(y), controlW(), CTRL_H, Pill.Style.CHIP, (Icon) null, layout, () -> {}).selected(true));
        y = row(y, "Move the HUD widgets", new Pill(cX, ctrlY(y), controlW(), CTRL_H, Pill.Style.PLAIN, Icon.HUD, "Edit layout",
                () -> show(new HudEditorScreen(this))));
        row(y, "Put every widget back", new Pill(cX, ctrlY(y), controlW(), CTRL_H, Pill.Style.PLAIN, Icon.RETRY, "Reset positions", () -> {
            SolarMods.resetPositions();
            for (HudMod m : SolarMods.hudMods()) SolarMods.setPosition(m, m.defaultPosition());
            changed();
        }));
        contentHeight = 0;
    }

    // ---------------------------------------------------------------- helpers

    /** Splits {@code text} into lines no wider than {@code max} pixels, at spaces. */
    private List<String> wrap(String text, int max) {
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && font.width(next) > max) { lines.add(line); line = word; } else line = next;
        }
        if (!line.isEmpty()) lines.add(line);
        return lines;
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
        // the Mods tab moves by whole rows of cards, so the top row is never cut off
        int step = modGrid() ? 58 : tab == Tab.COSMETICS ? ITEM_H + ITEM_GAP : 24;
        if (modGrid()) max = (max + step - 1) / step * step;
        int next = Math.max(0, Math.min(max, scroll - (int) Math.signum(scrollY) * step));
        if (modGrid()) next = next / step * step;
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
        return true;
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        int x = px(), y = py(), w = pw(), h = ph(), sb = sidebar();
        // panel with a soft shadow and a warm night tint, the sidebar a shade darker
        SolarUi.round(ctx, x - 2, y - 1, w + 4, h + 4, 9, 0x40000000);
        SolarUi.roundBorder(ctx, x, y, w, h, 8, 0xF4130E16, 0x34FFD27A);
        // the content side fades from night at the top to a hint of sunrise at the bottom
        SolarUi.gradient(ctx, x + sb + 2, y + 9, w - sb - 3, h - 18, 0x00000000, 0x1CFF7A1A);
        SolarUi.round(ctx, x + 1, y + 1, sb, h - 2, 7, 0xF40D0911);
        ctx.fill(x + sb - 6, y + 1, x + sb + 1, y + h - 1, 0xF40D0911);
        // a little sun behind the Solar logo, glowing into the sidebar
        SolarUi.gradient(ctx, x + 1, y + 1, sb, 40, 0x30FF9A2A, 0x00FF9A2A);
        ctx.fill(x + sb + 1, y + 8, x + sb + 2, y + h - 8, SettingsWidgets.LINE);
        SolarUi.gradient(ctx, x + sb + 2, y + 1, w - sb - 3, 30, 0x18FFC400, 0x00FFC400);
        // sunrise line along the top edge
        int seg = Math.max(1, (w - 16) / 3);
        ctx.fill(x + 8, y, x + 8 + seg, y + 1, 0xCC3A1430);
        ctx.fill(x + 8 + seg, y, x + 8 + 2 * seg, y + 1, 0xCCFF7A1A);
        ctx.fill(x + 8 + 2 * seg, y, x + w - 8, y + 1, 0xCCFFC400);
        // nav highlight slides to the open tab
        float ny = SettingsWidgets.anim("nav", navY(tab.ordinal()), 14);
        int hy = Math.round(ny);
        SolarUi.round(ctx, x + 6, hy, sb - 12, 18, 5, 0x24FFC400);
        ctx.fill(x + 6, hy + 4, x + 8, hy + 14, Theme.YELLOW);
        // search box
        if (searchShown && search != null) {
            boolean f = search.isFocused();
            SolarUi.roundBorder(ctx, searchX(), y + 8, searchW() - 2, 16, 5, 0xFF1A141C, f ? 0xCCFFC400 : 0x26FFFFFF);
            Icon.SEARCH.draw(ctx, searchX() + 2, y + 8, f ? Theme.YELLOW : SettingsWidgets.DIM);
        }
        for (int[] r : rows) {
            boolean hot = mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3];
            SolarUi.round(ctx, r[0], r[1], r[2], r[3], 5, hot ? 0xFF241A22 : 0xFF1A141C);
        }
        for (int[] r : warnings) {
            SolarUi.roundBorder(ctx, r[0], r[1], r[2], r[3], 5, 0xFF2A1A0E, 0xAAFF8A3D);
            int cx0 = r[0] + 7, cy0 = r[1] + r[3] / 2 - 5;
            SolarUi.round(ctx, cx0, cy0, 10, 10, 5, ExternalMod.WARNING_COLOR);
            ctx.drawString(font, "!", cx0 + 4, cy0 + 1, 0xFF1A0E05, false);
        }
        for (EditBox b : inputs) {
            if (!children().contains(b)) continue;
            boolean f = b.isFocused();
            SolarUi.roundBorder(ctx, b.getX() - 5, b.getY() - 3, b.getWidth() + 10, CTRL_H, 4, 0xFF140F16, f ? 0xCCFFC400 : 0x30FFFFFF);
        }
        if (playerY >= 0) drawPlayer(ctx, playerY);
        for (Card c : cards) drawCardBack(ctx, c, mouseX, mouseY);
        if (tab == Tab.COSMETICS && open == null && openExt == null) {
            SolarUi.round(ctx, cx(), cy(), PREVIEW_W, ch(), 6, 0xFF120D14);
            SolarUi.gradient(ctx, cx() + 1, cy() + ch() / 2, PREVIEW_W - 2, ch() / 2 - 1, 0x00FFC400, 0x14FFC400);
            for (ItemCard c : items) drawItemBack(ctx, c, mouseX, mouseY);
        }
        // scrollbar
        if (contentHeight > ch()) {
            int tx = cx() + cw() - 1, th = Math.max(16, ch() * ch() / contentHeight);
            int ty = cy() + (int) ((long) (ch() - th) * scroll / Math.max(1, contentHeight - ch()));
            SolarUi.round(ctx, tx, cy(), 2, ch(), 1, 0x14FFFFFF);
            SolarUi.round(ctx, tx, ty, 2, th, 1, 0x99FFC400);
        }
    }

    private void drawCardBack(GuiGraphics ctx, Card c, int mouseX, int mouseY) {
        boolean hot = mouseX >= c.x() && mouseX < c.x() + c.w() && mouseY >= c.y() && mouseY < c.y() + c.h();
        boolean on = c.lit();
        float hov = SettingsWidgets.anim("card:" + c.name(), hot ? 1 : 0, 16);
        float lit = SettingsWidgets.anim("card-on:" + c.name(), on ? 1 : 0, 12);
        int border = Theme.lerp(Theme.lerp(0x22FFFFFF, 0x66FFC400, lit), 0xDDFFC400, hov);
        SolarUi.roundBorder(ctx, c.x(), c.y(), c.w(), c.h(), 6, Theme.lerp(SettingsWidgets.CARD, SettingsWidgets.CARD_HOT, hov), border);
        if (lit > 0.01f) SolarUi.gradient(ctx, c.x() + 2, c.y() + 1, c.w() - 4, 10, Theme.withAlpha(Theme.YELLOW, 0.10f * lit), 0x00FFC400);
        // glyph badge
        int bs = 20;
        SolarUi.round(ctx, c.x() + 7, c.y() + 7, bs, bs, 5, Theme.lerp(0xFF26262D, Theme.YELLOW, lit));
        ctx.fill(c.x() + 7, c.y() + c.h() - 24, c.x() + c.w() - 7, c.y() + c.h() - 23, SettingsWidgets.LINE);
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        previewHovered(mouseX, mouseY);
        super.render(ctx, mouseX, mouseY, delta);
        int x = px(), y = py(), sb = sidebar();
        if (tab == Tab.COSMETICS && open == null && openExt == null && wardrobe != null && wardrobe.wardrobe != null) {
            drawWardrobePreview(ctx, mouseX, mouseY);
            for (ItemCard c : items) drawItemText(ctx, c);
        }
        Gfx.blit(ctx, LOGO, x + 10, y + 11, 0, 0, 18, 18, 512, 512, 512, 512, 0xFFFFFFFF);
        ctx.drawString(font, Component.literal("Solar").withStyle(ChatFormatting.BOLD), x + 33, y + 12, Theme.YELLOW, false);
        ctx.drawString(font, "Settings", x + 33, y + 22, SettingsWidgets.DIM, false);
        // page header
        int tx = (open != null || openExt != null) ? cx() + 22 : cx();
        int maxTitle = (searchShown ? searchX() - 6 : px() + pw() - 70) - tx;
        String t = SolarUi.fitBold(font, title, maxTitle);
        ctx.drawString(font, Component.literal(t).withStyle(ChatFormatting.BOLD), tx, y + 10, Theme.TEXT, false);
        if (!subtitle.isEmpty()) ctx.drawString(font, SolarUi.fit(font, subtitle, maxTitle), tx, y + 21, SettingsWidgets.DIM, false);
        for (Card c : cards) {
            boolean on = c.lit();
            String g = SolarUi.fit(font, c.glyph(), 18);
            float lit = SettingsWidgets.anim("card-on:" + c.name(), on ? 1 : 0, 12);
            ctx.drawString(font, g, c.x() + 7 + (20 - font.width(g)) / 2, c.y() + 13, Theme.lerp(0xFFB0B0BA, 0xFF16130A, lit), false);
            int nx = c.x() + 33, nw = c.w() - 40;
            if (ExternalMod.warning(c.name()) != null) {
                int tw = font.width("RISKY") + 6;
                SolarUi.round(ctx, c.x() + c.w() - tw - 6, c.y() + 6, tw, 10, 3, ExternalMod.WARNING_COLOR);
                ctx.drawString(font, "RISKY", c.x() + c.w() - tw - 3, c.y() + 7, 0xFF1A0E05, false);
                nw -= tw + 2;
            } else if (c.isNew()) {
                int tw = font.width("NEW") + 6;
                SolarUi.round(ctx, c.x() + c.w() - tw - 6, c.y() + 6, tw, 10, 3, 0xFFFFC400);
                ctx.drawString(font, "NEW", c.x() + c.w() - tw - 3, c.y() + 7, 0xFF16130A, false);
                nw -= tw + 2;
            }
            ctx.drawString(font, Component.literal(SolarUi.fitBold(font, c.name(), nw)).withStyle(ChatFormatting.BOLD), nx, c.y() + 8, Theme.TEXT, false);
            boolean risky = ExternalMod.warning(c.name()) != null;
            String d = risky ? "Banned on some servers" : c.desc().isEmpty() ? c.tag() : c.desc();
            ctx.drawString(font, SolarUi.fit(font, d, c.w() - 40), nx, c.y() + 19, risky ? ExternalMod.WARNING_COLOR : SettingsWidgets.DIM, false);
            if (c.on() != null) {
                ctx.drawString(font, on ? "On" : "Off", c.x() + 37, c.y() + c.h() - 16, on ? Theme.YELLOW_LIGHT : SettingsWidgets.DIM, false);
            } else {
                ctx.drawString(font, "Open settings", c.x() + 9, c.y() + c.h() - 16, SettingsWidgets.DIM, false);
            }
        }
        for (Label l : labels) {
            String s = SolarUi.fit(font, l.text(), l.maxW());
            if (l.bold()) ctx.drawString(font, Component.literal(s).withStyle(ChatFormatting.BOLD), l.x(), l.y(), l.color(), false);
            else ctx.drawString(font, s, l.x(), l.y(), l.color(), false);
        }
    }

    /** Sidebar tab: icon and name; the sliding highlight behind it is drawn by the panel. */
    private class NavButton extends SolarButton {
        private final Tab t;

        NavButton(int x, int y, int w, int h, Tab t, Runnable onPress) {
            super(x, y, w, h, Component.literal(t.label()), onPress);
            this.t = t;
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean current = tab == t && open == null && openExt == null;
            boolean sel = tab == t;
            float hov = SettingsWidgets.anim("nav-hot:" + t, hot() && !current ? 1 : 0, 18);
            if (hov > 0.01f) SolarUi.round(ctx, x, y, w, h, 5, Theme.withAlpha(0xFFFFFF, 0.06f * hov));
            int color = sel ? Theme.YELLOW_LIGHT : Theme.lerp(0xFFA8A8B2, Theme.TEXT, hov);
            t.icon.draw(ctx, x + 6, y + 1, sel ? Theme.YELLOW : Theme.lerp(0xFF6E6E78, Theme.TEXT, hov));
            ctx.drawString(Minecraft.getInstance().font, t.label(), x + 26, y + 5, color, false);
        }
    }

    @Override
    public void onClose() {
        SolarMods.save();
        dev.rclient.cosmetic.CapeManager.clearPreview();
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
