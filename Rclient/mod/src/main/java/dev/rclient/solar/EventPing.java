package dev.rclient.solar;

import dev.rclient.RClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

import java.util.Locale;

/**
 * Community events (Corrupted Universe): while you play on an event server, tells the Solar Client server once a
 * minute so your time counts towards the community goal. Only event servers are ever reported; the address of any
 * other server you join never leaves the game.
 */
public final class EventPing {
    private EventPing() {}

    /** Servers whose playtime counts (the host and its subdomains, e.g. play.corruptedmc.lol). */
    private static final String[] EVENT_HOSTS = {"corruptedmc.lol"};
    private static final int INTERVAL_TICKS = 20 * 60;

    private static int ticks;
    private static volatile boolean inFlight;

    public static void tick(Minecraft mc) {
        ServerData server = mc.getCurrentServer();
        if (mc.player == null || mc.getConnection() == null || server == null || mc.isLocalServer()) {
            ticks = 0;
            return;
        }
        // first ping 5 s after joining, then every minute
        if (++ticks % INTERVAL_TICKS != 100 || inFlight) return;
        String host = eventHost(server.ip);
        if (host == null) return;
        String token = mc.getUser().getAccessToken();
        if (token == null || token.length() < 20) return;
        inFlight = true;
        SolarApi.serverPing(token, host).whenComplete((ok, err) -> {
            inFlight = false;
            if (err != null) RClient.LOG.debug("Event ping failed: {}", SolarApi.message(err));
        });
    }

    /** The event host this address belongs to, or null if it isn't an event server. */
    static String eventHost(String address) {
        if (address == null) return null;
        String host = address.trim().toLowerCase(Locale.ROOT);
        int colon = host.lastIndexOf(':');
        if (colon > 0 && host.indexOf(':') == colon) host = host.substring(0, colon);
        while (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        for (String event : EVENT_HOSTS) {
            if (host.equals(event) || host.endsWith("." + event)) return event;
        }
        return null;
    }
}
