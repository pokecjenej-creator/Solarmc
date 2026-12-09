package dev.rclient.gui.solar;

import com.google.gson.JsonObject;
import dev.rclient.mods.SolarMods;
import dev.rclient.solar.Chat;
import dev.rclient.solar.ChatJson;
import dev.rclient.solar.Friends;
import dev.rclient.solar.FriendsJson;
import dev.rclient.solar.SolarApi;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Solar Chat: your chats on the left (party, club, then friends you've messaged, with unread badges), the open chat
 * on the right (sender, time, text), a text field and Send at the bottom (Enter sends). Polls every 3 s while open
 * and marks what you've seen as read. Messages never go through Minecraft chat, so this works on any server.
 */
public class ChatScreen extends Screen {
    private static final int LIST_W = 128, ROW_H = 24, LINE_H = 10, BTN_H = 18, RED = 0xFFFF6B6B;
    private static final int POLL_TICKS = 60, CHANNELS_EVERY = 2;

    private final Screen parent;
    /** A friend to open a DM with (from the Friends screen), until their chat shows up in the list. */
    private String pendingUuid, pendingName;

    private List<ChatJson.Channel> channels;
    private String selected;
    private ChatJson.History history;
    private final List<ChatJson.Message> messages = new ArrayList<>();
    private boolean more;
    private String typed = "";
    private String note;
    private boolean noteIsError, sending, loadingOlder, historyInFlight, channelsInFlight;
    private int listScroll, lineScroll, ticks, polls;
    private long readSent;
    private EditBox input;
    private final List<Line> lines = new ArrayList<>();
    private int linesWidth = -1;
    private boolean keepPlace;
    /** The chat whose first page was asked for (failed loads are retried by the poll, not every tick). */
    private String requested;

    /**
     * One drawn row: a sender header, a row of a message's text (body; msg says which message, bubbleW how wide its
     * bubble is) or an empty gap. Your own messages sit on the right.
     */
    private record Line(String text, int color, String time, int msg, boolean mine, boolean body, int bubbleW) {
        static Line gap() { return new Line("", 0, null, -1, false, false, 0); }
    }

    private static final int BUBBLE_MINE = 0xE6A8461C, BUBBLE_OTHER = 0xD82A1F36, BUBBLE_PAD = 5;

    public ChatScreen(Screen parent) {
        this(parent, null, null);
    }

    /** Opens the DM with this friend (it appears in the list even before the first message). */
    public ChatScreen(Screen parent, String friendUuid, String friendName) {
        super(Component.literal("Chat"));
        this.parent = parent;
        this.pendingUuid = ChatJson.normalizeUuid(friendUuid);
        this.pendingName = friendName;
        if (pendingUuid.isEmpty()) pendingUuid = null;
    }

    private int panelW() {
        return Math.min(480, width - 16);
    }

    private int left() {
        return (width - panelW()) / 2;
    }

    /** The signed-in access token, or null (protected: the UI game test shows the chat with sample data). */
    protected String token() {
        Minecraft mc = Minecraft.getInstance();
        String t = mc.getUser().getAccessToken();
        return t == null || t.length() < 20 ? null : t;
    }

    private String me() {
        FriendsJson.State s = Friends.state();
        return s == null ? null : s.me().uuid();
    }

    @Override
    protected void init() {
        int x = left(), w = panelW();
        boolean on = SolarMods.GLOBAL.chatToasts.get();
        SolarButton toasts = new SolarButton(x + w - 112, 8, 112, 16, null,
                Component.literal(on ? "Pop-ups: on" : "Pop-ups: off"), () -> {
            SolarMods.GLOBAL.chatToasts.toggle();
            SolarMods.save();
            rebuildWidgets();
        });
        toasts.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                "Show new direct messages in the corner while this screen is closed.")));
        addRenderableWidget(toasts);
        addRenderableWidget(new SolarButton(x, height - 28, 98, 20, Icon.BACK, Component.literal("Back"), this::onClose));

        if (token() == null) return;
        List<ChatJson.Channel> list = shownChannels();
        int top = 40, bottom = height - 34;
        listScroll = Math.max(0, Math.min(listScroll, list.size() - 1));
        int y = top;
        for (int i = listScroll; i < list.size() && y + ROW_H <= bottom; i++, y += ROW_H) {
            ChatJson.Channel c = list.get(i);
            addRenderableWidget(new ChannelButton(x, y, LIST_W, ROW_H - 2, c, c.channel().equals(selected), () -> select(c.channel())));
        }

        if (selected == null) return;
        int rx = x + LIST_W + 6, rw = w - LIST_W - 6;
        boolean focused = input == null || input.isFocused();
        input = new EditBox(font, rx + 1, bottom - BTN_H + 1, rw - 64, BTN_H - 2, Component.literal("Message"));
        input.setMaxLength(ChatJson.MAX_BODY);
        input.setHint(Component.literal("Write a message"));
        input.setValue(typed);
        input.setResponder(v -> typed = v);
        addRenderableWidget(input);
        if (focused) setFocused(input);
        SolarButton send = new SolarButton(rx + rw - 60, bottom - BTN_H, 60, BTN_H, null, Component.literal("Send"), this::send);
        send.active = !sending;
        addRenderableWidget(send);
    }

    /** The server's chats, plus the friend we were asked to open if they have no messages yet. */
    private List<ChatJson.Channel> shownChannels() {
        List<ChatJson.Channel> out = new ArrayList<>(channels == null ? List.of() : channels);
        String me = me();
        if (pendingUuid != null && me != null) {
            String id = ChatJson.dmChannel(me, pendingUuid);
            if (id != null && out.stream().noneMatch(c -> c.channel().equals(id))) {
                out.add(0, new ChatJson.Channel(id, "dm", pendingName == null ? "Friend" : pendingName, pendingUuid, 0, null));
            }
            if (id != null && selected == null) selected = id;
        }
        if (selected == null && !out.isEmpty() && pendingUuid == null) selected = out.get(0).channel();
        return out;
    }

    private void select(String channel) {
        if (channel.equals(selected)) return;
        selected = channel;
        history = null;
        messages.clear();
        more = false;
        lineScroll = 0;
        readSent = 0;
        note = null;
        linesWidth = -1;
        rebuildWidgets();
        loadHistory();
    }

    // ---- network ----

    protected void loadChannels() {
        String t = token();
        if (t == null || channelsInFlight) return;
        channelsInFlight = true;
        SolarApi.chat("chat_channels", t, null).whenComplete((body, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                channelsInFlight = false;
                if (err != null) {
                    if (channels == null) setNote(SolarApi.message(err), true);
                    return;
                }
                List<ChatJson.Channel> list;
                try {
                    list = ChatJson.parseChannels(body);
                } catch (RuntimeException e) {
                    setNote("The Solar Client server sent an unexpected answer.", true);
                    return;
                }
                boolean changed = !list.equals(channels);
                channels = list;
                int total = 0;
                for (ChatJson.Channel c : list) total += c.unread();
                Chat.setUnread(total);
                if (selected != null && list.stream().noneMatch(c -> c.channel().equals(selected))
                        && !Objects.equals(selected, pendingDm())) {
                    selected = null; // left the party, or no longer friends
                    history = null;
                    messages.clear();
                    changed = true;
                }
                if (changed) rebuildWidgets();
            });
        });
    }

    private String pendingDm() {
        String me = me();
        return pendingUuid == null || me == null ? null : ChatJson.dmChannel(me, pendingUuid);
    }

    protected void loadHistory() {
        String t = token();
        String channel = selected;
        if (t == null || channel == null || historyInFlight) return;
        historyInFlight = true;
        requested = channel;
        JsonObject extra = new JsonObject();
        extra.addProperty("channel", channel);
        SolarApi.chat("chat_history", t, extra).whenComplete((body, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                historyInFlight = false;
                if (!channel.equals(selected)) return;
                if (err != null) {
                    setNote(SolarApi.message(err), true);
                    return;
                }
                applyNewest(body);
            });
        });
    }

    /** A newest-page reply (chat_history without before, or chat_send): merge it with the older pages we have. */
    private void applyNewest(String body) {
        ChatJson.History h;
        try {
            h = ChatJson.parseHistory(body);
        } catch (RuntimeException e) {
            setNote("The Solar Client server sent an unexpected answer.", true);
            return;
        }
        if (!h.channel().equals(selected)) return;
        long oldNewest = messages.isEmpty() ? 0 : messages.get(messages.size() - 1).id();
        if (history == null) {
            messages.clear();
            messages.addAll(h.messages());
            more = h.more();
        } else {
            long oldestNew = h.messages().isEmpty() ? Long.MAX_VALUE : h.messages().get(0).id();
            messages.removeIf(m -> m.id() >= oldestNew);
            if (h.more() && !messages.isEmpty() && messages.get(messages.size() - 1).id() < oldestNew - 1) {
                // a gap (lots of new messages): keep just the newest page
                messages.clear();
                more = true;
            }
            messages.addAll(h.messages());
            if (messages.size() == h.messages().size()) more = h.more();
        }
        history = h;
        if (h.newestId() != oldNewest) {
            linesWidth = -1;
            keepPlace = true; // new lines arrive at the bottom: stay where you're reading
        }
        markRead(h.newestId());
    }

    private void loadOlder() {
        String t = token();
        String channel = selected;
        if (t == null || channel == null || loadingOlder || !more || messages.isEmpty()) return;
        loadingOlder = true;
        JsonObject extra = new JsonObject();
        extra.addProperty("channel", channel);
        extra.addProperty("before", messages.get(0).id());
        SolarApi.chat("chat_history", t, extra).whenComplete((body, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                loadingOlder = false;
                if (!channel.equals(selected) || err != null) return;
                try {
                    ChatJson.History h = ChatJson.parseHistory(body);
                    long oldest = messages.isEmpty() ? Long.MAX_VALUE : messages.get(0).id();
                    List<ChatJson.Message> older = new ArrayList<>();
                    for (ChatJson.Message m : h.messages()) if (m.id() < oldest) older.add(m);
                    messages.addAll(0, older);
                    more = h.more();
                    linesWidth = -1;
                } catch (RuntimeException ignored) {
                    // keep what we have
                }
            });
        });
    }

    protected void markRead(long newest) {
        String t = token();
        if (t == null || newest <= readSent || selected == null) return;
        readSent = newest;
        JsonObject extra = new JsonObject();
        extra.addProperty("channel", selected);
        extra.addProperty("last_id", newest);
        SolarApi.chat("chat_read", t, extra).whenComplete((body, err) -> {
            if (err != null) return;
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                try {
                    Chat.apply(ChatJson.parseSummary(body), false);
                } catch (RuntimeException ignored) {
                    // the next poll fixes the count
                }
            });
        });
    }

    private void send() {
        String t = token();
        String channel = selected;
        if (t == null || channel == null || sending) return;
        String text = ChatJson.clean(typed);
        if (text.isEmpty()) {
            setNote("Type a message first.", true);
            return;
        }
        if (text.codePointCount(0, text.length()) > ChatJson.MAX_BODY) {
            setNote("Messages can be up to " + ChatJson.MAX_BODY + " characters.", true);
            return;
        }
        sending = true;
        note = null;
        JsonObject extra = new JsonObject();
        extra.addProperty("channel", channel);
        extra.addProperty("body", text);
        String before = typed;
        typed = "";
        rebuildWidgets();
        SolarApi.chat("chat_send", t, extra).whenComplete((body, err) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                sending = false;
                if (err != null) {
                    if (typed.isEmpty()) typed = before; // give the text back
                    setNote(SolarApi.message(err), true);
                } else if (channel.equals(selected)) {
                    lineScroll = 0;
                    applyNewest(body);
                    polls = 0; // the list preview changes too
                    loadChannels();
                }
                rebuildWidgets();
            });
        });
    }

    private void setNote(String text, boolean error) {
        note = text;
        noteIsError = error;
    }

    @Override
    public void tick() {
        super.tick();
        if (token() == null) return;
        if (channels == null && ticks == 0) loadChannels();
        // a chat was just picked (or the first list picked one): load it right away
        if (selected != null && !selected.equals(requested)) loadHistory();
        if (++ticks % POLL_TICKS == 0) {
            if (polls++ % CHANNELS_EVERY == 0) loadChannels();
            loadHistory();
        }
    }

    // ---- input ----

    private boolean enter(int key) {
        if ((key == 257 || key == 335) && input != null && input.isFocused()) { // Enter, keypad Enter
            send();
            return true;
        }
        return false;
    }

    //? if >=1.21.9 {
    /*@Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
        if (enter(e.key())) return true;
        return super.keyPressed(e);
    }
    *///?} else {
    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (enter(key)) return true;
        return super.keyPressed(key, scan, mods);
    }
    //?}

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int step = (int) Math.signum(scrollY);
        if (mouseX < left() + LIST_W) {
            int next = Math.max(0, Math.min(shownChannels().size() - 1, listScroll - step));
            if (next != listScroll) {
                listScroll = next;
                rebuildWidgets();
            }
            return true;
        }
        int maxScroll = Math.max(0, lines.size() - visibleLines());
        lineScroll = Math.max(0, Math.min(maxScroll, lineScroll + step * 3));
        if (lineScroll >= maxScroll && step > 0) loadOlder();
        return true;
    }

    @Override
    public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    // ---- drawing ----

    private int visibleLines() {
        int top = 40, bottom = height - 34 - BTN_H - 4;
        return Math.max(1, (bottom - top) / LINE_H);
    }

    private void buildLines(int maxW) {
        int before = lines.size();
        lines.clear();
        linesWidth = maxW;
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        String lastSender = null;
        long lastMillis = 0;
        // bubbles take at most three quarters of the width, like a phone chat
        int wrapW = Math.max(40, maxW * 3 / 4 - BUBBLE_PAD * 2);
        int index = 0;
        for (ChatJson.Message m : messages) {
            long at = millis(m.at());
            boolean header = !m.sender().equals(lastSender) || at - lastMillis > 5 * 60_000L;
            if (header) {
                if (lastSender != null) lines.add(Line.gap());
                lines.add(new Line(m.mine() ? "You" : m.name(), m.mine() ? Theme.YELLOW : Theme.YELLOW_LIGHT,
                        ChatJson.time(m.at(), now, zone), -1, m.mine(), false, 0));
            }
            List<String> rows = wrap(font, m.body(), wrapW);
            int bw = 0;
            for (String r : rows) bw = Math.max(bw, font.width(r));
            for (String r : rows) lines.add(new Line(r, m.mine() ? 0xFFFFF4E0 : Theme.TEXT, null, index, m.mine(), true, bw + BUBBLE_PAD * 2));
            lastSender = m.sender();
            lastMillis = at;
            index++;
        }
        if (keepPlace && lineScroll > 0) lineScroll += Math.max(0, lines.size() - before);
        keepPlace = false;
    }

    private static long millis(String iso) {
        try {
            return java.time.Instant.parse(iso).toEpochMilli();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    static List<String> wrap(Font font, String text, int maxW) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (font.width(candidate) <= maxW) {
                line.setLength(0);
                line.append(candidate);
                continue;
            }
            if (!line.isEmpty()) out.add(line.toString());
            line.setLength(0);
            // a word longer than the line: break it
            String w = word;
            while (font.width(w) > maxW && w.length() > 1) {
                int end = w.length();
                while (end > 1 && font.width(w.substring(0, end)) > maxW) end--;
                out.add(w.substring(0, end));
                w = w.substring(end);
            }
            line.append(w);
        }
        if (!line.isEmpty() || out.isEmpty()) out.add(line.toString());
        return out;
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int x = left(), w = panelW();
        SolarUi.header(ctx, font, x, w, Icon.CHAT, "Chat");
        if (token() == null) {
            ctx.drawString(font, "Sign in with a Minecraft account to use Solar Chat.", x, 44, RED, false);
            return;
        }
        int rx = x + LIST_W + 6, rw = w - LIST_W - 6;
        int top = 40, bottom = height - 34;
        backdrop(ctx, rx, top, rw, bottom - BTN_H - 4 - top);
        if (channels == null) {
            ctx.drawString(font, note != null && noteIsError ? fit(font, note, rw - 12) : "Loading…", rx + 6, top + 6,
                    note != null && noteIsError ? RED : Theme.TEXT_DIM, false);
            return;
        }
        if (shownChannels().isEmpty()) {
            ctx.drawString(font, "No chats yet.", rx + 6, top + 6, Theme.TEXT, false);
            ctx.drawString(font, fit(font, "Open a friend in Friends and press Message,", rw - 12), rx + 6, top + 20, Theme.TEXT_DIM, false);
            ctx.drawString(font, fit(font, "or join a party to chat with it.", rw - 12), rx + 6, top + 30, Theme.TEXT_DIM, false);
        } else if (selected != null) {
            int textW = rw - 12;
            if (linesWidth != textW) buildLines(textW);
            if (history == null) {
                ctx.drawString(font, "Loading…", rx + 6, top + 6, Theme.TEXT_DIM, false);
            } else if (messages.isEmpty()) {
                ctx.drawString(font, "No messages yet. Say hi!", rx + 6, top + 6, Theme.TEXT_DIM, false);
            } else {
                int visible = visibleLines();
                int maxScroll = Math.max(0, lines.size() - visible);
                lineScroll = Math.min(lineScroll, maxScroll);
                int end = lines.size() - lineScroll;
                int start = Math.max(0, end - visible);
                int y = top + 4 + (visible - (end - start)) * LINE_H;
                if (start == 0 && more) {
                    ctx.drawString(font, loadingOlder ? "Loading…" : "Scroll up for older messages", rx + 6, top + 4, Theme.TEXT_DIM, false);
                }
                // bubbles first: one per message, from its first to its last visible row
                int by = y;
                for (int i = start; i < end; i++, by += LINE_H) {
                    Line l = lines.get(i);
                    if (!l.body() || (i > start && lines.get(i - 1).msg() == l.msg())) continue;
                    int rows = 1;
                    while (i + rows < end && lines.get(i + rows).msg() == l.msg()) rows++;
                    int bx = l.mine() ? rx + rw - 6 - l.bubbleW() : rx + 6;
                    SolarUi.round(ctx, bx, by - 2, l.bubbleW(), rows * LINE_H + 2, 4, l.mine() ? BUBBLE_MINE : BUBBLE_OTHER);
                    if (l.mine()) ctx.fill(bx + 3, by - 2, bx + l.bubbleW() - 3, by - 1, 0x40FFD27A);
                }
                for (int i = start; i < end; i++, y += LINE_H) {
                    Line l = lines.get(i);
                    if (l.text().isEmpty()) continue;
                    if (l.body()) {
                        int tx = l.mine() ? rx + rw - 6 - l.bubbleW() + BUBBLE_PAD : rx + 6 + BUBBLE_PAD;
                        ctx.drawString(font, l.text(), tx, y, l.color(), false);
                    } else if (l.mine()) {
                        // your own header on the right: time, then "You"
                        int nx = rx + rw - 6 - font.width(l.text());
                        ctx.drawString(font, l.text(), nx, y, l.color(), true);
                        if (l.time() != null) ctx.drawString(font, l.time(), nx - 4 - font.width(l.time()), y, Theme.TEXT_DIM, false);
                    } else {
                        ctx.drawString(font, l.text(), rx + 6, y, l.color(), true);
                        if (l.time() != null) ctx.drawString(font, l.time(), rx + 10 + font.width(l.text()), y, Theme.TEXT_DIM, false);
                    }
                }
            }
        }
        if (note != null) {
            ctx.drawString(font, fit(font, note, w - 106), x + 106, height - 22, noteIsError ? RED : Theme.TEXT_DIM, false);
        }
    }

    /** A warm colour picked from a name (always the same one for the same name). */
    static int avatarColor(String name) {
        int[] palette = {0xFFD8602A, 0xFFB8326A, 0xFF7A4ACF, 0xFF2A8ACF, 0xFF2E9A8A, 0xFFC8962A, 0xFFCF4A4A, 0xFF5A6ADF};
        return palette[Math.floorMod(name.hashCode(), palette.length)];
    }

    /** The chat's background: a night-to-sunrise gradient with a few stars and the Solar yellow top edge. */
    static void backdrop(GuiGraphics ctx, int x, int y, int w, int h) {
        SolarUi.gradient(ctx, x, y, w, h, 0xD80E0818, 0xD8301424);
        for (int i = 0; i < w * h / 900; i++) {
            long r = (i + 1) * 2654435761L;
            int sx = x + 2 + (int) ((r >>> 7) % Math.max(1, w - 4)), sy = y + 2 + (int) ((r >>> 17) % Math.max(1, h * 2 / 3));
            ctx.fill(sx, sy, sx + 1, sy + 1, (int) ((r >>> 3) % 3) == 0 ? 0x70FFF4C0 : 0x40FFFFFF);
        }
        // a low sun glow along the bottom edge
        SolarUi.gradient(ctx, x, y + h - Math.min(24, h / 3), w, Math.min(24, h / 3), 0x00FF7A1A, 0x30FF7A1A);
        ctx.fill(x, y, x + w, y + 1, 0xAAFFC400);
    }

    static String fit(Font font, String s, int max) {
        if (font.width(s) <= max) return s;
        String dots = "…";
        int end = s.length();
        while (end > 0 && font.width(s.substring(0, end)) + font.width(dots) > max) end--;
        return s.substring(0, end) + dots;
    }

    /** One chat in the list: name, last message, unread badge; a yellow bar when open. */
    private static final class ChannelButton extends SolarButton {
        private final ChatJson.Channel c;
        private final boolean selected;

        ChannelButton(int x, int y, int w, int h, ChatJson.Channel c, boolean selected, Runnable onPress) {
            super(x, y, w, h, Component.literal(c.title()), onPress);
            this.c = c;
            this.selected = selected;
        }

        @Override
        protected void drawSolar(GuiGraphics ctx) {
            drawFrame(ctx);
            Font font = Minecraft.getInstance().font;
            int x = getX(), y = getY(), w = getWidth();
            if (selected) ctx.fill(x + 1, y + 1, x + 3, y + getHeight() - 1, Theme.YELLOW);
            String badge = c.unread() <= 0 ? null : c.unread() > 99 ? "99+" : String.valueOf(c.unread());
            int badgeW = badge == null ? 0 : font.width(badge) + 6;
            // a coloured tile with the first letter: green for clubs, blue for the party, a colour of their own for friends
            boolean party = "party".equals(c.kind()), club = "club".equals(c.kind());
            String title = party ? "Party" : c.title();
            int tile = party ? 0xFF3A7ADF : club ? 0xFF2E9A5A : avatarColor(title);
            int ts = getHeight() - 6;
            SolarUi.round(ctx, x + 5, y + 3, ts, ts, 3, tile);
            String letter = title.isEmpty() ? "?" : title.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
            ctx.drawString(font, letter, x + 5 + (ts - font.width(letter)) / 2 + 1, y + 3 + (ts - 8) / 2 + 1, 0xFFFFFFFF, true);
            int tx = x + 9 + ts, tw = w - (tx - x) - 4;
            String prefix = club ? "Club · " + title : title;
            ctx.drawString(font, fit(font, prefix, tw - badgeW), tx, y + 3, selected || hot() ? Theme.YELLOW_LIGHT : Theme.TEXT, true);
            String preview = c.last() == null ? "No messages yet" : (c.isDm() ? "" : c.last().name() + ": ") + c.last().body();
            ctx.drawString(font, fit(font, preview, tw), tx, y + 12, Theme.TEXT_DIM, false);
            if (badge != null) {
                int bx = x + w - badgeW - 3;
                ctx.fill(bx, y + 2, bx + badgeW, y + 11, Theme.YELLOW);
                ctx.drawString(font, badge, bx + 3, y + 3, 0xFF000000, false);
            }
        }
    }
}
