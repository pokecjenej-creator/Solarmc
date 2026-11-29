package dev.rclient.solar;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/**
 * The Solar partner servers shown at the top of the Multiplayer list. Fetched from the public "featured" action at
 * most every 10 minutes; a failed call keeps the last list (empty at first) and shows no error.
 * Dev only: -Drclient.testFeatured=Name|host|description;... replaces the server reply.
 */
public final class Partners {
    private Partners() {}

    private static final long MAX_AGE_MS = 10 * 60 * 1000L;

    private static volatile List<Json.FeaturedServer> current = List.of();
    private static long fetchedAt;
    private static boolean fetching;
    /** The newest Multiplayer list waiting for the reply; a list opened while a fetch runs still gets updated. */
    private static Runnable listener;

    /** The last known partner servers; never null. */
    public static List<Json.FeaturedServer> current() {
        List<Json.FeaturedServer> test = testOverride();
        return test != null ? test : current;
    }

    /** Fetches the list when it is older than 10 minutes; the newest onChange runs on the client thread if it changed. */
    public static synchronized void refresh(Runnable onChange) {
        if (testOverride() != null || (fetchedAt != 0 && System.currentTimeMillis() - fetchedAt < MAX_AGE_MS)) return;
        listener = onChange;
        if (fetching) return;
        fetching = true;
        SolarApi.featured().whenComplete((list, err) -> {
            Runnable notify;
            synchronized (Partners.class) {
                fetching = false;
                fetchedAt = System.currentTimeMillis();
                notify = listener;
                listener = null;
            }
            if (err != null || list == null || list.equals(current)) return;
            current = List.copyOf(list);
            if (notify != null) Minecraft.getInstance().execute(notify);
        });
    }

    private static List<Json.FeaturedServer> testOverride() {
        String prop = System.getProperty("rclient.testFeatured");
        if (prop == null || prop.isBlank()) return null;
        List<Json.FeaturedServer> out = new ArrayList<>();
        for (String item : prop.split(";")) {
            String[] f = item.split("\\|", -1);
            if (f.length >= 2 && !f[1].isBlank()) out.add(new Json.FeaturedServer(f[0].trim(), f[1].trim(), f.length > 2 ? f[2].trim() : ""));
        }
        return out;
    }
}
