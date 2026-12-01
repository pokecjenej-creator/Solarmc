package dev.rclient.gui.solar;

import com.google.gson.JsonObject;
import dev.rclient.solar.Friends;
import dev.rclient.solar.FriendsJson;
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
 * Solar friends and party: three tabs. Friends: add by name, the list (online first) with where each friend plays,
 * Join / Invite / Remove. Requests: incoming (Accept / Decline) and outgoing (Cancel). Party: follow the leader,
 * your invites, the members (Leave, Kick). "Hide my server" sits in the header. The state comes from
 * {@link Friends}, which polls every 5 s while this screen is open.
 */
public class FriendsScreen extends Screen {
    public static final int TAB_FRIENDS = 0, TAB_REQUESTS = 1, TAB_PARTY = 2;
    private static final int ROW_H = 22, BTN_H = 18, GREEN = 0xFF55E06A, GREY = 0xFF6A6A6A, RED = 0xFFFF6B6B;

    private final Screen parent;
    private int tab;
    private int scroll;
    private FriendsJson.State shown;
    private String shownError;
    private String shownFollow;
    private EditBox nameBox;
    private String typed = "";
    private String note;
    private boolean noteIsError;
    private final List<Row> rows = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();

    private record Row(int y, String name, String status, int dot, boolean crown) {}

    private record Label(int y, String text, int color) {}

    public FriendsScreen(Screen parent) {
        this(parent, TAB_FRIENDS);
    }

    public FriendsScreen(Screen parent, int tab) {
        super(Component.literal("Friends"));
        this.parent = parent;
        this.tab = tab;
    }

    private int panelW() {
        return Math.min(380, width - 16);
    }

    private int left() {
        return (width - panelW()) / 2;
    }

    @Override
    protected void init() {
        rows.clear();
        labels.clear();
        shown = Friends.state();
        shownError = Friends.error();
        shownFollow = Friends.followServer();
        int x = left(), w = panelW();

        FriendsJson.State s = shown;
        if (s != null) {
            boolean hidden = s.me().hideServer();
            SolarButton toggle = new SolarButton(x + w - 112, 8, 112, 16, null,
                    Component.literal(hidden ? "Server: hidden" : "Server: shown"), () -> {
                JsonObject extra = new JsonObject();
                extra.addProperty("hide", !hidden);
                run("friends_privacy", extra, hidden ? "Friends can see your server again." : "Your server is hidden from friends.");
            });
            toggle.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                    "Choose whether friends see which server you're on. LAN and private servers are never shown.")));
            addRenderableWidget(toggle);
        }

        // tabs
        int tabW = (w - 8) / 3;
        String[] names = {
                "Friends" + (s == null ? "" : " (" + online(s) + "/" + s.friends().size() + ")"),
                "Requests" + (s == null || s.incoming().isEmpty() ? "" : " (" + s.incoming().size() + ")"),
                "Party" + (s == null ? "" : s.invites().isEmpty() ? (s.party() == null ? "" : " (" + s.party().members().size() + ")") : " (" + s.invites().size() + " invite)")};
        Icon[] icons = {Icon.FRIENDS, Icon.ACCOUNTS, Icon.PARTY};
        for (int i = 0; i < 3; i++) {
            int t = i;
            addRenderableWidget(new TabButton(x + i * (tabW + 4), 36, tabW, BTN_H, icons[i], names[i], tab == i, () -> {
                tab = t;
                scroll = 0;
                note = null;
                rebuildWidgets();
            }));
        }

        addRenderableWidget(new SolarButton(x, height - 28, 98, 20, Icon.BACK, Component.literal("Back"), this::onClose));
        if (s == null) return;

        int top = 60, bottom = height - 34;
        switch (tab) {
            case TAB_FRIENDS -> friendsTab(s, x, w, top, bottom);
            case TAB_REQUESTS -> requestsTab(s, x, w, top, bottom);
            default -> partyTab(s, x, w, top, bottom);
        }
    }

    private void friendsTab(FriendsJson.State s, int x, int w, int y, int bottom) {
        nameBox = new EditBox(font, x + 1, y + 1, w - 74, BTN_H - 2, Component.literal("Minecraft name"));
        nameBox.setMaxLength(16);
        nameBox.setHint(Component.literal("Add a friend by Minecraft name"));
        nameBox.setValue(typed);
        nameBox.setResponder(v -> typed = v);
        addRenderableWidget(nameBox);
        addRenderableWidget(new SolarButton(x + w - 70, y, 70, BTN_H, Icon.FRIENDS, Component.literal("Add"), this::addFriend));
        y += BTN_H + 6;
        if (s.friends().isEmpty()) {
            labels.add(new Label(y + 4, "No friends yet. Add someone who plays with Solar Client.", Theme.TEXT_DIM));
            return;
        }
        long now = System.currentTimeMillis();
        FriendsJson.Party party = s.party();
        boolean canInvite = party == null || party.isLeader(s.me().uuid());
        List<FriendsJson.Friend> list = s.friends();
        scroll = Math.max(0, Math.min(scroll, list.size() - 1));
        for (int i = scroll; i < list.size() && y + ROW_H <= bottom; i++, y += ROW_H) {
            FriendsJson.Friend f = list.get(i);
            rows.add(new Row(y, f.name(), f.status(now), f.online() ? GREEN : GREY, false));
            int bx = x + w;
            bx -= 18;
            addRenderableWidget(SolarButton.iconOnly(bx, y + 1, 18, Icon.QUIT, "Remove " + f.name(), () -> confirmRemove(f)));
            boolean inParty = party != null && party.members().stream().anyMatch(m -> m.uuid().equals(f.uuid()));
            if (canInvite && !inParty) {
                bx -= 20;
                addRenderableWidget(SolarButton.iconOnly(bx, y + 1, 18, Icon.PARTY, "Invite " + f.name() + " to your party",
                        () -> run("party_invite", uuid(f.uuid()), "Invited " + f.name() + " to your party.")));
            }
            bx -= 52;
            addRenderableWidget(new SolarButton(bx, y + 1, 50, BTN_H, null, Component.literal("Message"), () -> {
                Minecraft mc = Minecraft.getInstance();
                mc.setScreen(ChatScreens.dm(this, f.uuid(), f.name()));
            }));
            if (f.canJoin()) {
                bx -= 46;
                addRenderableWidget(new SolarButton(bx, y + 1, 44, BTN_H, null, Component.literal("Join"),
                        () -> Friends.join(this, f.server(), null)));
            }
        }
    }

    private void requestsTab(FriendsJson.State s, int x, int w, int y, int bottom) {
        if (s.incoming().isEmpty() && s.outgoing().isEmpty()) {
            labels.add(new Label(y + 4, "No friend requests.", Theme.TEXT_DIM));
            return;
        }
        if (!s.incoming().isEmpty()) {
            labels.add(new Label(y, "Wants to be your friend", Theme.YELLOW));
            y += 12;
            for (FriendsJson.Request r : s.incoming()) {
                if (y + ROW_H > bottom) return;
                rows.add(new Row(y, r.name(), "", Theme.YELLOW, false));
                addRenderableWidget(new SolarButton(x + w - 128, y + 1, 62, BTN_H, null, Component.literal("Accept"),
                        () -> run("friend_accept", uuid(r.uuid()), "You and " + r.name() + " are now friends.")));
                addRenderableWidget(new SolarButton(x + w - 62, y + 1, 62, BTN_H, null, Component.literal("Decline"),
                        () -> run("friend_remove", uuid(r.uuid()), "Declined " + r.name() + ".")));
                y += ROW_H;
            }
            y += 6;
        }
        if (!s.outgoing().isEmpty()) {
            labels.add(new Label(y, "Sent", Theme.YELLOW));
            y += 12;
            for (FriendsJson.Request r : s.outgoing()) {
                if (y + ROW_H > bottom) return;
                rows.add(new Row(y, r.name(), "waiting for an answer", GREY, false));
                addRenderableWidget(new SolarButton(x + w - 62, y + 1, 62, BTN_H, null, Component.literal("Cancel"),
                        () -> run("friend_remove", uuid(r.uuid()), "Cancelled your request to " + r.name() + ".")));
                y += ROW_H;
            }
        }
    }

    private void partyTab(FriendsJson.State s, int x, int w, int y, int bottom) {
        FriendsJson.Party party = s.party();
        if (shownFollow != null && party != null) {
            labels.add(new Label(y + 5, party.leaderName() + " joined " + shownFollow, Theme.YELLOW));
            String server = shownFollow;
            addRenderableWidget(new SolarButton(x + w - 80, y, 80, BTN_H, Icon.MULTIPLAYER, Component.literal("Follow"),
                    () -> Friends.join(this, server, null)));
            y += ROW_H + 4;
        }
        for (FriendsJson.Invite inv : s.invites()) {
            if (y + ROW_H > bottom) return;
            rows.add(new Row(y, inv.fromName(), "invited you to their party", Theme.YELLOW, false));
            JsonObject id = new JsonObject();
            id.addProperty("party", inv.party());
            addRenderableWidget(new SolarButton(x + w - 128, y + 1, 62, BTN_H, null, Component.literal("Accept"),
                    () -> run("party_accept", id, "You joined " + inv.fromName() + "'s party.")));
            addRenderableWidget(new SolarButton(x + w - 62, y + 1, 62, BTN_H, null, Component.literal("Decline"),
                    () -> run("party_decline", id, null)));
            y += ROW_H;
        }
        if (!s.invites().isEmpty()) y += 6;
        if (party == null) {
            labels.add(new Label(y + 4, "You're not in a party.", Theme.TEXT_DIM));
            labels.add(new Label(y + 16, "Invite friends from the Friends tab; they can follow you to any server.", Theme.TEXT_DIM));
            return;
        }
        boolean leader = party.isLeader(s.me().uuid());
        labels.add(new Label(y, "Party · " + party.members().size() + "/8"
                + (leader ? (s.me().hideServer() ? " · your server is hidden, so they can't follow you" : " · you lead") : ""), Theme.YELLOW));
        y += 12;
        for (FriendsJson.Member m : party.members()) {
            if (y + ROW_H > bottom - ROW_H) break;
            boolean isLeader = party.isLeader(m.uuid());
            boolean isMe = m.uuid().equals(s.me().uuid());
            rows.add(new Row(y, m.name() + (isMe ? " (you)" : ""), isLeader ? "leader" : m.online() ? "online" : "offline",
                    m.online() ? GREEN : GREY, isLeader));
            if (leader && !isMe) {
                addRenderableWidget(new SolarButton(x + w - 62, y + 1, 62, BTN_H, null, Component.literal("Kick"),
                        () -> run("party_kick", uuid(m.uuid()), "Removed " + m.name() + " from the party.")));
            }
            y += ROW_H;
        }
        for (FriendsJson.Request r : party.invited()) {
            if (y + ROW_H > bottom - ROW_H) break;
            rows.add(new Row(y, r.name(), "invited · waiting", GREY, false));
            y += ROW_H;
        }
        addRenderableWidget(new SolarButton(x + w - 98, height - 28, 98, 20, Icon.QUIT, Component.literal("Leave party"),
                () -> run("party_leave", new JsonObject(), "You left the party.")));
    }

    private static int online(FriendsJson.State s) {
        int n = 0;
        for (FriendsJson.Friend f : s.friends()) if (f.online()) n++;
        return n;
    }

    private static JsonObject uuid(String uuid) {
        JsonObject o = new JsonObject();
        o.addProperty("uuid", uuid);
        return o;
    }

    private void addFriend() {
        String name = typed.trim();
        if (name.isEmpty()) {
            setNote("Type a Minecraft name first.", true);
            return;
        }
        JsonObject extra = new JsonObject();
        extra.addProperty("name", name);
        run("friend_add", extra, "Friend request sent to " + name + ".");
        typed = "";
    }

    private void confirmRemove(FriendsJson.Friend f) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
            if (yes) run("friend_remove", uuid(f.uuid()), "Removed " + f.name() + " from your friends.");
            mc.setScreen(this);
        }, Component.literal("Remove " + f.name() + "?"), Component.literal("You'll stop seeing each other online."),
                Component.literal("Remove"), Component.literal("Cancel")));
    }

    private void run(String action, JsonObject extra, String success) {
        setNote("…", false);
        Friends.act(action, extra, err -> {
            if (err != null) setNote(err, true);
            else setNote(success, false);
            rebuildWidgets();
        });
    }

    private void setNote(String text, boolean error) {
        note = text;
        noteIsError = error;
    }

    @Override
    public void tick() {
        super.tick();
        if (Friends.state() != shown || !java.util.Objects.equals(Friends.error(), shownError)
                || !java.util.Objects.equals(Friends.followServer(), shownFollow)) {
            boolean focused = nameBox != null && nameBox.isFocused();
            rebuildWidgets();
            if (focused && nameBox != null) setFocused(nameBox);
        }
    }

    @Override
    public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (tab != TAB_FRIENDS || shown == null) return true;
        int next = Math.max(0, Math.min(shown.friends().size() - 1, scroll - (int) Math.signum(scrollY)));
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int x = left(), w = panelW();
        SolarUi.header(ctx, font, x, w, Icon.FRIENDS, "Friends");
        if (shown == null) {
            String msg = shownError != null ? shownError : "Loading…";
            ctx.drawString(font, msg, x, 64, shownError != null ? RED : Theme.TEXT_DIM, shownError != null);
            return;
        }
        for (Label l : labels) ctx.drawString(font, fit(font, l.text(), w), x, l.y(), l.color(), false);
        for (Row r : rows) {
            ctx.fill(x, r.y(), x + w, r.y() + ROW_H - 2, 0x66000000);
            ctx.fill(x + 6, r.y() + 7, x + 12, r.y() + 13, r.dot());
            int tx = x + 18;
            if (r.crown()) {
                Icon.CROWN.draw(ctx, tx - 2, r.y() + 2, Theme.YELLOW);
                tx += 16;
            }
            ctx.drawString(font, r.name(), tx, r.y() + 2, Theme.TEXT, true);
            ctx.drawString(font, fit(font, r.status(), w - 160), tx, r.y() + 11, Theme.TEXT_DIM, false);
        }
        String bottom = note != null ? note : shownError;
        if (bottom != null) {
            int bx = x + 106;
            int max = w - 106 - (tab == TAB_PARTY && shown.party() != null ? 104 : 0);
            ctx.drawString(font, fit(font, bottom, max), bx, height - 22, note != null && !noteIsError ? Theme.TEXT_DIM : RED, false);
        }
    }

    private static String fit(Font font, String s, int max) {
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
}
