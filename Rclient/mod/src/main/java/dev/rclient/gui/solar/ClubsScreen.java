package dev.rclient.gui.solar;

import com.google.gson.JsonObject;
import dev.rclient.cosmetic.CapeManager;
import dev.rclient.solar.ClubsJson;
import dev.rclient.solar.SolarApi;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Solar Clubs: two tabs. Club: without a club, start one (name + tag), your invites (Accept / Decline) and open clubs
 * to join; in a club, its [TAG] name and description, invite by name (owner and officers), the members with their
 * roles and an online dot, Leave, and for the owner Promote / Demote / Kick and Settings (description, open, colour).
 * Top clubs: the 25 clubs with the most playtime. Every server answer is the full club state.
 */
public class ClubsScreen extends Screen {
    public static final int TAB_CLUB = 0, TAB_TOP = 1;
    private static final int ROW_H = 22, BTN_H = 18, GREEN = 0xFF55E06A, GREY = 0xFF6A6A6A, RED = 0xFFFF6B6B;
    private static final long POLL_MS = 10_000;
    /** Colours the owner can pick for the club tag. */
    static final int[] COLORS = {0xFFC400, 0xFF9A3A, 0xFF6B6B, 0xFF7BD8, 0xB57BFF, 0x5A8CFF, 0x3AD0FF, 0x55E06A, 0xFFFFFF, 0xAAAAAA};

    /** Last state, kept between openings so the screen shows something right away. */
    private static ClubsJson.State cached;
    private static List<ClubsJson.TopClub> cachedTop = List.of(), cachedOpen = List.of();

    private final Screen parent;
    private int tab;
    private int scroll;
    private ClubsJson.State shown;
    private String error;
    private String note;
    private boolean noteIsError, busy, settingsOpen, loadedTop;
    private long lastPoll;
    private String typedName = "", typedTag = "", typedInvite = "", typedDescription;
    private Boolean editOpen;
    private Integer editColor;
    private EditBox nameBox, tagBox, inviteBox, descriptionBox;
    private final List<Row> rows = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private int listSize;

    /** One line in a list; tag (may be null) is drawn in tagRgb before the name, dot 0 = no dot. */
    private record Row(int y, String tag, int tagRgb, String name, String status, int dot, boolean crown) {}

    private record Label(int y, String text, int color) {}

    public ClubsScreen(Screen parent) {
        this(parent, TAB_CLUB);
    }

    public ClubsScreen(Screen parent, int tab) {
        super(Component.literal("Clubs"));
        this.parent = parent;
        this.tab = tab;
        this.shown = cached;
    }

    private int panelW() {
        return Math.min(400, width - 16);
    }

    private int left() {
        return (width - panelW()) / 2;
    }

    private static String token() {
        String t = Minecraft.getInstance().getUser().getAccessToken();
        return t == null || t.length() < 20 ? null : t;
    }

    // ---------------- network ----------------

    private void load(String action, JsonObject extra, String success) {
        lastPoll = System.currentTimeMillis();
        String t = token();
        if (t == null) {
            error = "Sign in with a Minecraft account to use clubs.";
            return;
        }
        busy = true;
        if (success != null) setNote("…", false);
        SolarApi.clubs(action, t, extra).whenComplete((s, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                busy = false;
                if (err != null) {
                    String msg = SolarApi.message(err);
                    if (shown == null) error = msg; else if (success != null) setNote(msg, true);
                } else {
                    apply(s, action.equals("club_top"));
                    error = null;
                    if (success != null) setNote(success, false);
                }
                rebuildKeepingFocus();
            });
        });
    }

    private void apply(ClubsJson.State s, boolean withTop) {
        shown = s;
        cached = s;
        if (withTop) {
            cachedTop = s.top();
            cachedOpen = s.openClubs();
            loadedTop = true;
        }
        ClubsJson.Club c = s.club();
        CapeManager.setSelfClub(c == null ? null : new ClubsJson.Tag(c.tag(), c.rgb()));
    }

    private void act(String action, JsonObject extra, String success) {
        if (busy) return;
        load(action, extra, success);
    }

    // ---------------- layout ----------------

    @Override
    protected void init() {
        rows.clear();
        labels.clear();
        nameBox = tagBox = inviteBox = descriptionBox = null;
        listSize = 0;
        int x = left(), w = panelW();
        if (lastPoll == 0) load("club_top", null, null);

        ClubsJson.State s = shown;
        int tabW = (w - 4) / 2;
        String clubLabel = s != null && s.club() == null && !s.invites().isEmpty() ? "Club (" + s.invites().size() + " invite)" : "Club";
        String[] names = {clubLabel, "Top clubs"};
        Icon[] icons = {Icon.CLUBS, Icon.TROPHY};
        for (int i = 0; i < 2; i++) {
            int t = i;
            addRenderableWidget(new TabButton(x + i * (tabW + 4), 36, tabW, BTN_H, icons[i], names[i], tab == i, () -> {
                tab = t;
                scroll = 0;
                note = null;
                settingsOpen = false;
                if (t == TAB_TOP && !busy) load("club_top", null, null);
                rebuildWidgets();
            }));
        }
        addRenderableWidget(new SolarButton(x, height - 28, 98, 20, Icon.BACK, Component.literal("Back"), this::onClose));
        if (s == null) return;

        int top = 60, bottom = height - 34;
        if (tab == TAB_TOP) topTab(s, x, w, top, bottom);
        else if (s.club() == null) noClubTab(s, x, w, top, bottom);
        else if (settingsOpen && s.club().isOwner()) settingsTab(s.club(), x, w, top);
        else clubTab(s, s.club(), x, w, top, bottom);
    }

    private void noClubTab(ClubsJson.State s, int x, int w, int y, int bottom) {
        labels.add(new Label(y, "Start a club", Theme.YELLOW));
        y += 12;
        int tagW = 64, btnW = 70;
        nameBox = box(x + 1, y + 1, w - tagW - btnW - 10, 24, "Club name", typedName, v -> typedName = v);
        tagBox = box(x + w - tagW - btnW - 5, y + 1, tagW - 2, 5, "TAG", typedTag, v -> typedTag = v);
        addRenderableWidget(new SolarButton(x + w - btnW, y, btnW, BTN_H, Icon.CLUBS, Component.literal("Create"), this::create));
        y += BTN_H + 8;

        if (!s.invites().isEmpty()) {
            labels.add(new Label(y, "Invites", Theme.YELLOW));
            y += 12;
            for (ClubsJson.Invite inv : s.invites()) {
                if (y + ROW_H > bottom) return;
                rows.add(new Row(y, "[" + inv.tag() + "]", inv.rgb(), inv.name(), "invited by " + inv.fromName(), 0, false));
                JsonObject id = club(inv.club());
                addRenderableWidget(new SolarButton(x + w - 128, y + 1, 62, BTN_H, null, Component.literal("Accept"),
                        () -> act("club_accept", id, "You joined " + inv.name() + ".")));
                addRenderableWidget(new SolarButton(x + w - 62, y + 1, 62, BTN_H, null, Component.literal("Decline"),
                        () -> act("club_decline", id, null)));
                y += ROW_H;
            }
            y += 6;
        }

        labels.add(new Label(y, "Open clubs", Theme.YELLOW));
        y += 12;
        List<ClubsJson.TopClub> open = cachedOpen;
        if (open.isEmpty()) {
            labels.add(new Label(y + 4, loadedTop ? "No open clubs right now. Start your own!" : "Loading…", Theme.TEXT_DIM));
            return;
        }
        listSize = open.size();
        scroll = Math.max(0, Math.min(scroll, open.size() - 1));
        for (int i = scroll; i < open.size() && y + ROW_H <= bottom; i++, y += ROW_H) {
            ClubsJson.TopClub c = open.get(i);
            rows.add(new Row(y, "[" + c.tag() + "]", c.rgb(), c.name(), clubStatus(c), 0, false));
            addRenderableWidget(new SolarButton(x + w - 62, y + 1, 62, BTN_H, null, Component.literal("Join"),
                    () -> act("club_join", club(c.id()), "You joined " + c.name() + ".")));
        }
    }

    private void clubTab(ClubsJson.State s, ClubsJson.Club c, int x, int w, int y, int bottom) {
        labels.add(new Label(y + 22, c.description().isEmpty() ? (c.open() ? "Open club: anyone can join." : "Invite only.")
                : c.description(), Theme.TEXT_DIM));
        y += 36;
        if (c.canManage()) {
            inviteBox = box(x + 1, y + 1, w - 84, 16, "Invite a player by Minecraft name", typedInvite, v -> typedInvite = v);
            addRenderableWidget(new SolarButton(x + w - 80, y, 80, BTN_H, Icon.FRIENDS, Component.literal("Invite"), this::invite));
            y += BTN_H + 6;
        }
        String me = s.me().uuid();
        // members, then (owner/officers) pending invites, in one scrolling list
        int total = c.members().size() + c.invited().size();
        listSize = total;
        scroll = Math.max(0, Math.min(scroll, total - 1));
        for (int i = scroll; i < total && y + ROW_H <= bottom; i++, y += ROW_H) {
            int bx = x + w;
            if (i < c.members().size()) {
                ClubsJson.Member m = c.members().get(i);
                boolean isMe = m.uuid().equals(me);
                String role = m.isOwner() ? "owner" : m.isOfficer() ? "officer" : "member";
                rows.add(new Row(y, null, 0, m.name() + (isMe ? " (you)" : ""),
                        role + " · " + hours(m.hours()), m.online() ? GREEN : GREY, m.isOwner()));
                if (isMe) continue;
                boolean canKick = c.isOwner() ? !m.isOwner() : "officer".equals(c.role()) && "member".equals(m.role());
                if (canKick) {
                    bx -= 18;
                    addRenderableWidget(SolarButton.iconOnly(bx, y + 1, 18, Icon.QUIT, "Remove " + m.name() + " from the club",
                            () -> confirmKick(m)));
                }
                if (c.isOwner() && !m.isOwner()) {
                    bx -= 66;
                    boolean officer = m.isOfficer();
                    SolarButton b = new SolarButton(bx, y + 1, 64, BTN_H, null, Component.literal(officer ? "Demote" : "Promote"),
                            () -> act(officer ? "club_demote" : "club_promote", uuid(m.uuid()),
                                    m.name() + (officer ? " is a member again." : " is now an officer.")));
                    b.setTooltip(Tooltip.create(Component.literal(officer ? "Make " + m.name() + " a member."
                            : "Officers can invite players and remove members.")));
                    addRenderableWidget(b);
                }
            } else {
                ClubsJson.Invited inv = c.invited().get(i - c.members().size());
                rows.add(new Row(y, null, 0, inv.name(), "invited · waiting", Theme.YELLOW, false));
                addRenderableWidget(new SolarButton(bx - 62, y + 1, 62, BTN_H, null, Component.literal("Cancel"),
                        () -> act("club_kick", uuid(inv.uuid()), "Cancelled the invite to " + inv.name() + ".")));
            }
        }

        int bx = x + w - 98;
        addRenderableWidget(new SolarButton(bx, height - 28, 98, 20, Icon.QUIT, Component.literal("Leave club"), () -> confirmLeave(c)));
        if (c.isOwner()) {
            addRenderableWidget(new SolarButton(bx - 102, height - 28, 98, 20, Icon.OPTIONS, Component.literal("Settings"), () -> {
                settingsOpen = true;
                typedDescription = c.description();
                editOpen = c.open();
                editColor = c.rgb();
                note = null;
                rebuildWidgets();
            }));
        }
    }

    private void settingsTab(ClubsJson.Club c, int x, int w, int y) {
        if (typedDescription == null) typedDescription = c.description();
        if (editOpen == null) editOpen = c.open();
        if (editColor == null) editColor = c.rgb();
        labels.add(new Label(y, "Description", Theme.YELLOW));
        y += 12;
        descriptionBox = box(x + 1, y + 1, w - 2, 120, "What is your club about?", typedDescription, v -> typedDescription = v);
        y += BTN_H + 10;

        labels.add(new Label(y + 5, "Who can join", Theme.YELLOW));
        boolean open = editOpen;
        SolarButton toggle = new SolarButton(x + 100, y, 130, BTN_H, null,
                Component.literal(open ? "Anyone (open)" : "Invite only"), () -> {
            editOpen = !open;
            rebuildKeepingFocus();
        });
        toggle.setTooltip(Tooltip.create(Component.literal("Open clubs show up in the list of open clubs and anyone can join.")));
        addRenderableWidget(toggle);
        y += BTN_H + 10;

        labels.add(new Label(y + 5, "Tag colour", Theme.YELLOW));
        int sx = x + 100;
        for (int rgb : COLORS) {
            addRenderableWidget(new Swatch(sx, y + 1, 16, rgb, rgb == editColor, () -> {
                editColor = rgb;
                rebuildKeepingFocus();
            }));
            sx += 20;
        }
        y += BTN_H + 14;
        rows.add(new Row(y, "[" + c.tag() + "]", editColor, c.name(), "preview", 0, false));

        int bx = x + w - 98;
        addRenderableWidget(new SolarButton(bx, height - 28, 98, 20, null, Component.literal("Save"), () -> {
            JsonObject extra = new JsonObject();
            extra.addProperty("description", typedDescription == null ? "" : typedDescription);
            extra.addProperty("open", editOpen);
            extra.addProperty("color", ClubsJson.hex(editColor));
            settingsOpen = false;
            act("club_settings", extra, "Club settings saved.");
        }));
        addRenderableWidget(new SolarButton(bx - 102, height - 28, 98, 20, null, Component.literal("Cancel"), () -> {
            settingsOpen = false;
            typedDescription = null;
            editOpen = null;
            editColor = null;
            note = null;
            rebuildWidgets();
        }));
    }

    private void topTab(ClubsJson.State s, int x, int w, int y, int bottom) {
        List<ClubsJson.TopClub> top = cachedTop;
        if (top.isEmpty()) {
            labels.add(new Label(y + 4, loadedTop ? "No clubs yet. Be the first!" : "Loading…", Theme.TEXT_DIM));
            return;
        }
        labels.add(new Label(y, "Ranked by the total playtime of their members", Theme.TEXT_DIM));
        y += 12;
        boolean inClub = s.club() != null;
        listSize = top.size();
        scroll = Math.max(0, Math.min(scroll, top.size() - 1));
        for (int i = scroll; i < top.size() && y + ROW_H <= bottom; i++, y += ROW_H) {
            ClubsJson.TopClub c = top.get(i);
            boolean mine = inClub && s.club().id() == c.id();
            rows.add(new Row(y, "#" + (i + 1) + " [" + c.tag() + "]", c.rgb(), c.name() + (mine ? " (yours)" : ""), clubStatus(c), 0, false));
            if (!inClub && c.open() && c.members() < ClubsJson.MAX_MEMBERS) {
                addRenderableWidget(new SolarButton(x + w - 62, y + 1, 62, BTN_H, null, Component.literal("Join"),
                        () -> act("club_join", club(c.id()), "You joined " + c.name() + ".")));
            }
        }
    }

    // ---------------- helpers ----------------

    private EditBox box(int x, int y, int w, int max, String hint, String value, java.util.function.Consumer<String> responder) {
        EditBox b = new EditBox(font, x, y, w, BTN_H - 2, Component.literal(hint));
        b.setMaxLength(max);
        b.setHint(Component.literal(hint));
        b.setValue(value == null ? "" : value);
        b.setResponder(responder);
        addRenderableWidget(b);
        return b;
    }

    static String hours(double h) {
        if (h <= 0) return "0 h played";
        return (h == Math.floor(h) ? String.valueOf((long) h) : String.format(Locale.ROOT, "%.1f", h)) + " h played";
    }

    private static String clubStatus(ClubsJson.TopClub c) {
        String s = c.members() + "/" + ClubsJson.MAX_MEMBERS + " members · " + hours(c.hours());
        if (!c.description().isEmpty()) s += " · " + c.description();
        return s;
    }

    private static JsonObject uuid(String uuid) {
        JsonObject o = new JsonObject();
        o.addProperty("uuid", uuid);
        return o;
    }

    private static JsonObject club(long id) {
        JsonObject o = new JsonObject();
        o.addProperty("club", id);
        return o;
    }

    private void create() {
        String name = ClubsJson.cleanName(typedName);
        String tag = ClubsJson.cleanTag(typedTag);
        if (name == null) {
            setNote("Club names are 3 to 24 letters, numbers or spaces.", true);
            return;
        }
        if (tag == null) {
            setNote("Tags are 2 to 5 letters or numbers.", true);
            return;
        }
        JsonObject extra = new JsonObject();
        extra.addProperty("name", name);
        extra.addProperty("tag", tag);
        act("club_create", extra, "Welcome to " + name + "! Invite your friends.");
    }

    private void invite() {
        String name = typedInvite.trim();
        if (name.isEmpty()) {
            setNote("Type a Minecraft name first.", true);
            return;
        }
        JsonObject extra = new JsonObject();
        extra.addProperty("name", name);
        typedInvite = "";
        act("club_invite", extra, "Invited " + name + ". They have 7 days to accept.");
    }

    private void confirmLeave(ClubsJson.Club c) {
        boolean last = c.members().size() <= 1;
        String detail = last ? "You're the last member, so the club will be deleted."
                : c.isOwner() ? "The oldest officer (or member) becomes the owner." : "You can join again if they invite you.";
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new ConfirmScreen(yes -> {
            if (yes) act("club_leave", new JsonObject(), last ? "Your club was deleted." : "You left " + c.name() + ".");
            mc.setScreen(this);
        }, Component.literal("Leave " + c.name() + "?"), Component.literal(detail),
                Component.literal("Leave"), Component.literal("Cancel")));
    }

    private void confirmKick(ClubsJson.Member m) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new ConfirmScreen(yes -> {
            if (yes) act("club_kick", uuid(m.uuid()), "Removed " + m.name() + " from the club.");
            mc.setScreen(this);
        }, Component.literal("Remove " + m.name() + "?"), Component.literal("They can join again if someone invites them."),
                Component.literal("Remove"), Component.literal("Cancel")));
    }

    private void setNote(String text, boolean isError) {
        note = text;
        noteIsError = isError;
    }

    private void rebuildKeepingFocus() {
        int focused = nameBox != null && nameBox.isFocused() ? 1 : tagBox != null && tagBox.isFocused() ? 2
                : inviteBox != null && inviteBox.isFocused() ? 3 : descriptionBox != null && descriptionBox.isFocused() ? 4 : 0;
        rebuildWidgets();
        EditBox b = switch (focused) {
            case 1 -> nameBox;
            case 2 -> tagBox;
            case 3 -> inviteBox;
            case 4 -> descriptionBox;
            default -> null;
        };
        if (b != null) setFocused(b);
    }

    @Override
    public void tick() {
        super.tick();
        // refresh online dots and new invites while the screen is open (not while editing settings)
        if (!busy && !settingsOpen && lastPoll != 0 && System.currentTimeMillis() - lastPoll > POLL_MS) {
            boolean wantTop = tab == TAB_TOP || (shown != null && shown.club() == null);
            load(wantTop ? "club_top" : "club_state", null, null);
        }
    }

    @Override
    public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (listSize <= 1) return true;
        int next = Math.max(0, Math.min(listSize - 1, scroll - (int) Math.signum(scrollY)));
        if (next != scroll) {
            scroll = next;
            rebuildKeepingFocus();
        }
        return true;
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int x = left(), w = panelW();
        SolarUi.header(ctx, font, x, w, Icon.CLUBS, "Clubs");
        if (shown == null) {
            String msg = error != null ? error : "Loading…";
            ctx.drawString(font, fit(font, msg, w), x, 64, error != null ? RED : Theme.TEXT_DIM, error != null);
            return;
        }
        ClubsJson.Club c = shown.club();
        if (tab == TAB_CLUB && c != null && !settingsOpen) {
            String tag = "[" + c.tag() + "] ";
            ctx.drawString(font, tag, x, 62, 0xFF000000 | c.rgb(), true);
            ctx.drawString(font, fit(font, c.name(), w - font.width(tag) - 110), x + font.width(tag), 62, Theme.TEXT, true);
            String info = c.members().size() + "/" + ClubsJson.MAX_MEMBERS + " · you're " + roleName(c.role());
            ctx.drawString(font, info, x + w - font.width(info), 62, Theme.TEXT_DIM, false);
        }
        for (Label l : labels) ctx.drawString(font, fit(font, l.text(), w), x, l.y(), l.color(), false);
        for (Row r : rows) {
            ctx.fill(x, r.y(), x + w, r.y() + ROW_H - 2, 0x66000000);
            int tx = x + 6;
            if (r.dot() != 0) {
                ctx.fill(x + 6, r.y() + 7, x + 12, r.y() + 13, r.dot());
                tx = x + 18;
            }
            if (r.crown()) {
                Icon.CROWN.draw(ctx, tx - 2, r.y() + 2, Theme.YELLOW);
                tx += 16;
            }
            if (r.tag() != null) {
                ctx.drawString(font, r.tag(), tx, r.y() + 2, 0xFF000000 | r.tagRgb(), true);
                tx += font.width(r.tag()) + 4;
            }
            ctx.drawString(font, fit(font, r.name(), x + w - 140 - tx), tx, r.y() + 2, Theme.TEXT, true);
            int sx = r.dot() != 0 ? x + 18 : x + 6;
            ctx.drawString(font, fit(font, r.status(), x + w - 140 - sx), sx, r.y() + 11, Theme.TEXT_DIM, false);
        }
        String bottom = note != null ? note : error;
        if (bottom != null) {
            int bx = x + 106;
            int right = tab == TAB_CLUB && (c != null || settingsOpen) ? (c != null && c.isOwner() ? 204 : 104) : 0;
            ctx.drawString(font, fit(font, bottom, w - 106 - right), bx, height - 22, note != null && !noteIsError ? Theme.TEXT_DIM : RED, false);
        }
    }

    private static String roleName(String role) {
        return switch (role) {
            case "owner" -> "the owner";
            case "officer" -> "an officer";
            default -> "a member";
        };
    }

    private static String fit(Font font, String s, int max) {
        if (max <= 0) return "";
        if (font.width(s) <= max) return s;
        String dots = "…";
        int end = s.length();
        while (end > 0 && font.width(s.substring(0, end)) + font.width(dots) > max) end--;
        return s.substring(0, end) + dots;
    }

    /** A tab: a SolarButton with a yellow bar under it when selected. */
    private static final class TabButton extends SolarButton {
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

    /** A colour square for the tag colour picker; outlined when picked. */
    private static final class Swatch extends SolarButton {
        private final int rgb;
        private final boolean picked;

        Swatch(int x, int y, int size, int rgb, boolean picked, Runnable onPress) {
            super(x, y, size, size, null, Component.literal(ClubsJson.hex(rgb)), onPress);
            this.rgb = rgb;
            this.picked = picked;
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            int x = getX(), y = getY(), s = getWidth();
            int edge = picked ? Theme.YELLOW : isHoveredOrFocused() ? 0xFFFFFFFF : 0xFF000000;
            ctx.fill(x, y, x + s, y + s, edge);
            ctx.fill(x + 2, y + 2, x + s - 2, y + s - 2, 0xFF000000 | rgb);
        }
    }
}
