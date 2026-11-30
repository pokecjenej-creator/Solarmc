package dev.rclient.solar;

import dev.rclient.RClient;
import dev.rclient.compat.Toasts;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Gift toasts: 15 s after the game starts and then every 2 minutes (menus and worlds alike) it asks the Solar server
 * for gifts you haven't been shown, toasts "Steve sent you Aurora!" and tells the server they were shown. Ids shown
 * this session are remembered, so a failed "seen" call never toasts the same gift twice.
 */
public final class GiftWatcher {
    private GiftWatcher() {}

    private static final int FIRST_TICKS = 20 * 15, INTERVAL_TICKS = 20 * 120;

    private static final Set<Long> shown = new HashSet<>();
    private static final List<Long> unconfirmed = new ArrayList<>();
    private static int ticks;
    private static volatile boolean inFlight;

    public static void tick(Minecraft mc) {
        ticks++;
        if (ticks < FIRST_TICKS || (ticks - FIRST_TICKS) % INTERVAL_TICKS != 0 || inFlight) return;
        String token = mc.getUser().getAccessToken();
        if (token == null || token.length() < 20) return;
        inFlight = true;
        List<Long> confirm = new ArrayList<>(unconfirmed);
        SolarApi.gifts(token, confirm).whenComplete((gifts, err) -> {
            inFlight = false;
            if (err != null) {
                RClient.LOG.debug("Gift check failed: {}", SolarApi.message(err));
                return;
            }
            mc.execute(() -> {
                unconfirmed.removeAll(confirm);
                List<SocialJson.Gift> fresh = fresh(gifts, shown);
                for (SocialJson.Gift g : fresh) {
                    shown.add(g.id());
                    unconfirmed.add(g.id());
                    Toasts.show("You got a gift!", g.message());
                }
                // confirm right away instead of waiting for the next check
                if (!fresh.isEmpty()) ticks = FIRST_TICKS + INTERVAL_TICKS - 20 * 3;
            });
        });
    }

    /** The gifts not toasted yet this session. */
    static List<SocialJson.Gift> fresh(List<SocialJson.Gift> gifts, Set<Long> alreadyShown) {
        List<SocialJson.Gift> out = new ArrayList<>();
        for (SocialJson.Gift g : gifts) if (!alreadyShown.contains(g.id())) out.add(g);
        return out;
    }
}
