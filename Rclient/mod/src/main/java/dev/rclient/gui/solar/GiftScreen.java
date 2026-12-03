package dev.rclient.gui.solar;

import dev.rclient.solar.FriendsJson;
import dev.rclient.solar.Json;
import dev.rclient.solar.SolarApi;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Gift to a friend: pick a store item (left) and a friend (right), then send it for the item's price in your coins.
 * The server checks everything (friends only, they don't own it yet, your coins, 10 gifts a day).
 */
public class GiftScreen extends Screen {
    private static final int W = 360, COL_GAP = 8, ROW = 20, TOP = 50;
    private static final int GREEN = 0xFF6BE36B, RED = 0xFFFF6B6B;

    private final Screen parent;
    private final List<Json.StoreItem> items;
    private long coins;
    private final Runnable onSent;
    private List<FriendsJson.Friend> friends;
    private String error;
    private String status;
    private boolean statusOk;
    private boolean busy;
    private Json.StoreItem item;
    private FriendsJson.Friend friend;
    private int itemScroll, friendScroll;

    /** items: the store items to offer (event items are left out); preselect: an item id or null. */
    public GiftScreen(Screen parent, List<Json.StoreItem> items, long coins, String preselect, Runnable onSent) {
        super(Component.literal("Gift to a friend"));
        this.parent = parent;
        this.items = new ArrayList<>();
        for (Json.StoreItem i : items) if (i.price() > 0) this.items.add(i);
        this.coins = coins;
        this.onSent = onSent;
        for (Json.StoreItem i : this.items) if (i.id().equals(preselect)) item = i;
        loadFriends();
    }

    private static String token() {
        return Minecraft.getInstance().getUser().getAccessToken();
    }

    private void loadFriends() {
        friends = null;
        error = null;
        SolarApi.friends("friends_state", token(), null).whenComplete((s, err) -> Minecraft.getInstance().execute(() -> {
            if (err != null) error = SolarApi.message(err);
            else friends = s.friends();
            rebuildWidgets();
        }));
    }

    private int colW() {
        return (W - COL_GAP) / 2;
    }

    private int rowsFit() {
        return Math.max(1, (height - 64 - TOP) / ROW);
    }

    @Override
    protected void init() {
        int x = (width - W) / 2, cw = colW();
        addRenderableWidget(new SolarButton(x, height - 28, 98, 20, Icon.BACK, Component.literal("Back"), this::onClose));
        if (error != null) {
            addRenderableWidget(new SolarButton(x + W - 98, height - 28, 98, 20, Icon.RETRY, Component.literal("Retry"), () -> {
                loadFriends();
                rebuildWidgets();
            }));
            return;
        }
        // items
        itemScroll = clamp(itemScroll, items.size());
        int y = TOP;
        for (int i = itemScroll; i < items.size() && i < itemScroll + rowsFit(); i++, y += ROW) {
            Json.StoreItem it = items.get(i);
            String label = (it == item ? "» " : "") + it.name() + "  " + it.price();
            addRenderableWidget(new SolarButton(x, y, cw, ROW - 2, Component.literal(label), () -> {
                item = it;
                status = null;
                rebuildWidgets();
            }));
        }
        // friends
        if (friends != null) {
            friendScroll = clamp(friendScroll, friends.size());
            y = TOP;
            for (int i = friendScroll; i < friends.size() && i < friendScroll + rowsFit(); i++, y += ROW) {
                FriendsJson.Friend f = friends.get(i);
                String label = (friend != null && friend.uuid().equals(f.uuid()) ? "» " : "") + f.name();
                addRenderableWidget(new SolarButton(x + cw + COL_GAP, y, cw, ROW - 2, Component.literal(label), () -> {
                    friend = f;
                    status = null;
                    rebuildWidgets();
                }));
            }
        }
        String send = busy ? "Sending…" : item == null ? "Send" : "Send for " + item.price();
        SolarButton b = new SolarButton(x + W - 140, height - 28, 140, 20, Icon.GIFT, Component.literal(send), this::send);
        b.active = !busy && item != null && friend != null;
        addRenderableWidget(b);
    }

    private int clamp(int scroll, int size) {
        return Math.max(0, Math.min(scroll, size - rowsFit()));
    }

    private void send() {
        Json.StoreItem it = item;
        FriendsJson.Friend f = friend;
        if (it == null || f == null) return;
        busy = true;
        status = null;
        rebuildWidgets();
        SolarApi.gift(token(), it.id(), f.uuid()).whenComplete((r, err) -> Minecraft.getInstance().execute(() -> {
            busy = false;
            if (err != null) {
                status = SolarApi.message(err);
                statusOk = false;
            } else {
                status = "Sent " + r.item() + " to " + r.to() + "! You have " + r.coins() + " coins left.";
                statusOk = true;
                coins = r.coins();
                if (onSent != null) onSent.run();
            }
            rebuildWidgets();
        }));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int x = (width - W) / 2, d = -(int) Math.signum(scrollY);
        if (mouseX < x + colW()) itemScroll = clamp(itemScroll + d, items.size());
        else if (friends != null) friendScroll = clamp(friendScroll + d, friends.size());
        rebuildWidgets();
        return true;
    }

    @Override
    public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int x = (width - W) / 2, cw = colW();
        SolarUi.header(ctx, font, x, W, Icon.GIFT, "Gift to a friend");
        String c = String.valueOf(coins);
        int cx = x + W - font.width(c);
        Icon.COIN.draw(ctx, cx - Icon.SIZE - 3, 10, Theme.YELLOW);
        ctx.drawString(font, c, cx, 14, Theme.YELLOW_LIGHT, true);
        ctx.drawString(font, "Item", x, TOP - 12, Theme.TEXT, true);
        ctx.drawString(font, "Friend", x + cw + COL_GAP, TOP - 12, Theme.TEXT, true);
        if (items.isEmpty()) ctx.drawString(font, "Nothing to gift here.", x, TOP + 4, Theme.TEXT_DIM, false);
        int fx = x + cw + COL_GAP;
        if (error != null) ctx.drawString(font, error, fx, TOP + 4, RED, true);
        else if (friends == null) ctx.drawString(font, "Loading…", fx, TOP + 4, Theme.TEXT_DIM, false);
        else if (friends.isEmpty()) ctx.drawString(font, "Add friends in Solar › Friends.", fx, TOP + 4, Theme.TEXT_DIM, false);
        String line = status != null ? status
                : item != null && friend != null ? "Send " + item.name() + " to " + friend.name() + " for " + item.price() + " coins?"
                : "Pick an item and a friend.";
        int color = status != null ? (statusOk ? GREEN : RED) : Theme.TEXT_DIM;
        ctx.drawString(font, line, x, height - 42, color, status != null);
    }
}
