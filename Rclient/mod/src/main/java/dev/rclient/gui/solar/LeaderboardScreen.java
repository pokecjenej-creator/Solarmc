package dev.rclient.gui.solar;

import dev.rclient.solar.SocialJson;
import dev.rclient.solar.SolarApi;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Top 25 players by hours played (with invited friends), login streak and invites; your own row is highlighted. */
public class LeaderboardScreen extends Screen {
    private static final int W = 300, ROW_H = 14, TOP = 62;
    private static final String[] TABS = {"Hours", "Login streak", "Invites"};

    private final Screen parent;
    private SocialJson.Leaderboard board;
    private String error;
    private int tab;
    private int scroll;

    public LeaderboardScreen(Screen parent) {
        super(Component.literal("Leaderboard"));
        this.parent = parent;
        load();
    }

    private void load() {
        board = null;
        error = null;
        String token = Minecraft.getInstance().getUser().getAccessToken();
        SolarApi.leaderboard(token).whenComplete((b, err) -> Minecraft.getInstance().execute(() -> {
            if (err != null) error = SolarApi.message(err);
            else board = b;
            rebuildWidgets();
        }));
    }

    /** True once the leaderboard has loaded or failed (used by the game test). */
    public boolean settled() {
        return board != null || error != null;
    }

    @Override
    protected void init() {
        int x = (width - W) / 2;
        addRenderableWidget(new SolarButton(x, height - 28, 98, 20, Icon.BACK, Component.literal("Back"), this::onClose));
        if (error != null) {
            addRenderableWidget(new SolarButton(x + W - 98, height - 28, 98, 20, Icon.RETRY, Component.literal("Retry"), () -> {
                load();
                rebuildWidgets();
            }));
        }
        int tw = (W - 8) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int t = i;
            String label = (i == tab ? "» " : "") + TABS[i];
            addRenderableWidget(new SolarButton(x + i * (tw + 4), 36, tw, 18, Component.literal(label), () -> {
                tab = t;
                scroll = 0;
                rebuildWidgets();
            }));
        }
    }

    private List<SocialJson.Entry> rows() {
        return switch (tab) {
            case 1 -> board.byStreak();
            case 2 -> board.byInvites();
            default -> board.byHours();
        };
    }

    private String value(double v) {
        return switch (tab) {
            case 1 -> (int) v == 1 ? "1 day" : (int) v + " days";
            case 2 -> (int) v == 1 ? "1 invite" : (int) v + " invites";
            default -> (v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v)) + " h";
        };
    }

    private int visibleRows() {
        return Math.max(1, (height - 50 - TOP) / ROW_H);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (board == null) return true;
        int max = Math.max(0, rows().size() - visibleRows());
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(scrollY)));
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
        int x = (width - W) / 2;
        SolarUi.header(ctx, font, x, W, Icon.TROPHY, "Leaderboard");
        if (error != null) {
            ctx.drawString(font, error, x, TOP, 0xFFFF6B6B, true);
            return;
        }
        if (board == null) {
            ctx.drawString(font, "Loading…", x, TOP, Theme.TEXT_DIM, false);
            return;
        }
        List<SocialJson.Entry> rows = rows();
        String myName = board.me().name();
        int y = TOP;
        if (rows.isEmpty()) ctx.drawString(font, "Nobody here yet. Be the first!", x, y, Theme.TEXT_DIM, false);
        for (int i = scroll; i < rows.size() && i < scroll + visibleRows(); i++, y += ROW_H) {
            SocialJson.Entry e = rows.get(i);
            boolean mine = !myName.isEmpty() && myName.equalsIgnoreCase(e.name());
            if (mine) ctx.fill(x - 2, y - 2, x + W + 2, y + ROW_H - 2, 0x553A2E00);
            int rankColor = i == 0 ? Theme.YELLOW : i < 3 ? Theme.YELLOW_LIGHT : Theme.TEXT_DIM;
            ctx.drawString(font, "#" + (i + 1), x + 2, y, rankColor, true);
            ctx.drawString(font, e.name(), x + 34, y, mine ? Theme.YELLOW_LIGHT : Theme.TEXT, true);
            String v = value(e.value());
            ctx.drawString(font, v, x + W - 2 - font.width(v), y, mine ? Theme.YELLOW_LIGHT : Theme.TEXT, true);
        }
        // your own place, also when you're not in the top 25
        SocialJson.Mine me = board.me();
        int rank = tab == 1 ? me.rankStreak() : tab == 2 ? me.rankInvites() : me.rankHours();
        double mineValue = tab == 1 ? me.streak() : tab == 2 ? me.invites() : me.hours();
        String you = rank > 0 ? "You: #" + rank + " · " + value(mineValue) : "You: " + value(mineValue);
        SolarUi.fadeLine(ctx, x, height - 46, W);
        ctx.drawString(font, you, x, height - 40, Theme.YELLOW_LIGHT, true);
    }
}
