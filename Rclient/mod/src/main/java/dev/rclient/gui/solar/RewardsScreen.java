package dev.rclient.gui.solar;

import dev.rclient.solar.DailyWatcher;
import dev.rclient.solar.Json;
import dev.rclient.solar.SolarApi;
import dev.rclient.solar.Winter;
import dev.rclient.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Daily rewards: the login streak (7 day boxes and a Claim button) and today's quests with their progress. Everything
 * is decided by the server; this screen only shows it and asks to claim.
 */
public class RewardsScreen extends Screen {
    private static final int W = 300, BOX_GAP = 4, BOX_H = 28, ROW_H = 22;
    private static final int GREEN = 0xFF6BE36B, RED = 0xFFFF6B6B;

    private final Screen parent;
    private Json.Daily daily;
    private String error;
    private String message;
    private boolean claiming;

    public RewardsScreen(Screen parent) {
        super(Component.literal("Rewards"));
        this.parent = parent;
        load();
    }

    private static String token() {
        return Minecraft.getInstance().getUser().getAccessToken();
    }

    private void load() {
        daily = null;
        error = null;
        SolarApi.daily(token()).whenComplete((d, err) -> Minecraft.getInstance().execute(() -> {
            if (err != null) error = SolarApi.message(err);
            else show(d);
            rebuildWidgets();
        }));
    }

    private void show(Json.Daily d) {
        daily = d;
        DailyWatcher.update(d, false);
    }

    /** True once the rewards have loaded or failed (used by the game test). */
    public boolean settled() {
        return daily != null || error != null;
    }

    private void claim() {
        claiming = true;
        message = null;
        rebuildWidgets();
        SolarApi.claimDaily(token()).whenComplete((d, err) -> Minecraft.getInstance().execute(() -> {
            claiming = false;
            if (err != null) message = SolarApi.message(err);
            else {
                show(d);
                message = "+" + d.claimed() + " Solar coins!";
            }
            rebuildWidgets();
        }));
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
        } else {
            addRenderableWidget(new SolarButton(x + W - 110, height - 28, 110, 20, Icon.CROWN, Component.literal("Leaderboard"), () -> {
                Minecraft mc = Minecraft.getInstance();
                mc.setScreen(SocialScreens.leaderboard(this));
            }));
        }
        if (Winter.season()) {
            // the advent calendar lives next to the daily rewards in December
            addRenderableWidget(new SolarButton(x + 102, height - 28, 84, 20, Icon.GIFT, Component.literal("Advent"), () -> {
                Minecraft mc = Minecraft.getInstance();
                mc.setScreen(SolarScreens.advent(this));
            }));
        }
        if (daily == null) return;
        Json.Login l = daily.login();
        String label = claiming ? "Claiming…" : l.claimedToday() ? "Claimed" : "Claim +" + l.reward();
        SolarButton claim = new SolarButton((width - 120) / 2, 84, 120, 20, Icon.COIN, Component.literal(label), this::claim);
        claim.active = l.claimable() && !claiming;
        addRenderableWidget(claim);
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
        SolarUi.header(ctx, font, x, W, Icon.COIN, "Rewards");
        if (error != null) {
            ctx.drawString(font, error, x, 44, RED, true);
            return;
        }
        if (daily == null) {
            ctx.drawString(font, "Loading…", x, 44, Theme.TEXT_DIM, false);
            return;
        }
        String coins = String.valueOf(daily.coins());
        int cx = x + W - font.width(coins);
        Icon.COIN.draw(ctx, cx - Icon.SIZE - 3, 10, Theme.YELLOW);
        ctx.drawString(font, coins, cx, 14, Theme.YELLOW_LIGHT, true);

        drawStreak(ctx, x);
        drawQuests(ctx, x, 124);
    }

    private void drawStreak(GuiGraphics ctx, int x) {
        Json.Login l = daily.login();
        ctx.drawString(font, "Daily login", x, 38, Theme.TEXT, true);
        String streak = l.streak() == 1 ? "1 day streak" : l.streak() + " day streak";
        ctx.drawString(font, streak, x + W - font.width(streak), 38, Theme.YELLOW_LIGHT, true);

        int days = Math.max(1, l.rewards().size());
        int boxW = (W - BOX_GAP * (days - 1)) / days;
        int next = Math.min(l.streak() + 1, days); // the box the next claim fills
        for (int i = 0; i < days; i++) {
            int day = i + 1, bx = x + i * (boxW + BOX_GAP), by = 50;
            boolean filled = day <= l.streak() && day != next;
            boolean current = day == next;
            ctx.fill(bx, by, bx + boxW, by + BOX_H, filled ? 0xCC3A2E00 : 0xCC101014);
            int border = current ? (l.claimable() ? Theme.wave(i * 120L) : Theme.YELLOW_DARK) : filled ? Theme.YELLOW_DARK : 0x55FFFFFF;
            outline(ctx, bx, by, boxW, BOX_H, border);
            String name = day == days ? "Day " + day + "+" : "Day " + day;
            ctx.drawString(font, name, bx + (boxW - font.width(name)) / 2, by + 5, filled ? Theme.YELLOW_LIGHT : Theme.TEXT_DIM, false);
            String reward = (filled ? "✔ " : "+") + (i < l.rewards().size() ? l.rewards().get(i) : 0);
            ctx.drawString(font, reward, bx + (boxW - font.width(reward)) / 2, by + 16, filled ? GREEN : Theme.TEXT, true);
        }

        String status;
        int color = Theme.TEXT_DIM;
        if (message != null) {
            status = message;
            color = message.startsWith("+") ? GREEN : RED;
        } else if (l.claimedToday()) {
            status = "Come back in " + untilReset() + " for +" + l.reward();
        } else if (!l.claimable()) {
            status = "Play " + l.needMinutes() + " more minute" + (l.needMinutes() == 1 ? "" : "s") + " today to unlock it";
        } else {
            status = "Ready! Missing a day resets your streak.";
            color = Theme.YELLOW_LIGHT;
        }
        ctx.drawString(font, status, (width - font.width(status)) / 2, 108, color, true);
    }

    private void drawQuests(GuiGraphics ctx, int x, int y) {
        ctx.drawString(font, "Daily quests", x, y, Theme.TEXT, true);
        String reset = "New in " + untilReset();
        ctx.drawString(font, reset, x + W - font.width(reset), y, Theme.TEXT_DIM, false);
        y += 12;
        for (Json.Quest q : daily.quests()) {
            if (y + ROW_H - 3 > height - 32) break;
            SolarUi.panel(ctx, x, y, W, ROW_H - 3);
            ctx.drawString(font, (q.done() ? "✔ " : "") + q.name(), x + 6, y + 3, q.done() ? GREEN : Theme.TEXT, true);
            // right: coin icon and reward, centred on the row
            String coins = "+" + q.coins();
            int coinX = x + W - 6 - font.width(coins);
            ctx.drawString(font, coins, coinX, y + 6, q.done() ? Theme.TEXT_DIM : Theme.YELLOW_LIGHT, true);
            Icon.COIN.draw(ctx, coinX - Icon.SIZE - 1, y + 2, q.done() ? 0xFF6A6A6A : Theme.YELLOW);
            int right = coinX - Icon.SIZE - 8;
            // progress text on the name line, bar under it, both left of the coin
            String unit = q.id().startsWith("play") ? " min" : "";
            String prog = q.progress() + "/" + q.goal() + unit;
            ctx.drawString(font, prog, right - font.width(prog), y + 3, Theme.TEXT_DIM, false);
            int barX = x + 6, barW = right - barX, barY = y + 14;
            float f = q.goal() <= 0 ? 0 : Math.min(1f, (float) q.progress() / q.goal());
            ctx.fill(barX, barY, barX + barW, barY + 2, 0x55FFFFFF);
            ctx.fill(barX, barY, barX + (int) (barW * f), barY + 2, q.done() ? GREEN : Theme.YELLOW);
            y += ROW_H;
        }
    }

    private String untilReset() {
        try {
            Duration d = Duration.between(Instant.now(), Instant.parse(daily.resetAt()));
            long m = Math.max(0, d.toMinutes());
            return m >= 60 ? (m / 60) + "h " + (m % 60) + "m" : Math.max(1, m) + "m";
        } catch (RuntimeException e) {
            return "a while";
        }
    }

    private static void outline(GuiGraphics ctx, int x, int y, int w, int h, int c) {
        ctx.fill(x, y, x + w, y + 1, c);
        ctx.fill(x, y + h - 1, x + w, y + h, c);
        ctx.fill(x, y, x + 1, y + h, c);
        ctx.fill(x + w - 1, y, x + w, y + h, c);
    }
}
