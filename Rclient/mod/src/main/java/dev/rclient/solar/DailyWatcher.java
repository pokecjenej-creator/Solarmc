package dev.rclient.solar;

import dev.rclient.RClient;
import dev.rclient.compat.Toasts;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/**
 * Daily rewards toasts. Playtime heartbeats go from the launcher, so the game can't see when a quest completes; while
 * you're in a world it asks the server for today's state every 2 minutes and toasts what changed since the last
 * answer. The first answer is only a baseline, so restarting the game never repeats a toast.
 */
public final class DailyWatcher {
    private DailyWatcher() {}

    public record Note(String title, String body) {}

    public static final Note LOGIN_READY = new Note("Daily reward ready!", "Press Esc > Rewards to claim it");

    private static final int INTERVAL_TICKS = 20 * 120;

    private static Json.Daily last;
    private static int ticks;
    private static volatile boolean inFlight;

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.getConnection() == null) {
            ticks = 0;
            return;
        }
        // first check 10 s after joining a world, then every 2 minutes
        if (++ticks % INTERVAL_TICKS != 200 || inFlight) return;
        String token = mc.getUser().getAccessToken();
        if (token == null || token.length() < 20) return;
        inFlight = true;
        SolarApi.daily(token).whenComplete((daily, err) -> {
            inFlight = false;
            if (err != null) {
                RClient.LOG.debug("Daily rewards check failed: {}", SolarApi.message(err));
                return;
            }
            mc.execute(() -> update(daily, true));
        });
    }

    /** A fresh state (also from the Rewards screen, so claiming there doesn't toast "ready" later). */
    public static void update(Json.Daily daily, boolean toast) {
        List<Note> notes = diff(last, daily);
        last = daily;
        if (toast) for (Note n : notes) Toasts.show(n.title(), n.body());
    }

    /** What to toast going from prev to next (nothing when prev is null: the first answer is a baseline). */
    static List<Note> diff(Json.Daily prev, Json.Daily next) {
        List<Note> out = new ArrayList<>();
        if (prev == null || next == null) return out;
        boolean sameDay = prev.day().equals(next.day());
        for (Json.Quest q : next.quests()) {
            if (!q.done()) continue;
            boolean wasDone = sameDay && prev.quests().stream().anyMatch(p -> p.id().equals(q.id()) && p.done());
            if (!wasDone) out.add(new Note("Quest complete!", q.name() + "  +" + q.coins() + " coins"));
        }
        boolean wasClaimable = sameDay && prev.login().claimable();
        if (next.login().claimable() && !wasClaimable) out.add(LOGIN_READY);
        return out;
    }
}
