package dev.rclient.solar;

import dev.rclient.RClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

import java.util.List;
import java.util.Locale;

/**
 * "Join a partner server" daily quest: 5 s after you join a server that is on the pinned partner list (the same list
 * as the launcher's Home), tells the Solar Client server once. Only partner hosts are ever sent; the address of any
 * other server never leaves the game.
 */
public final class PartnerPing {
    private PartnerPing() {}

    private static final long LIST_MAX_AGE_MS = 10 * 60_000L;

    private static volatile List<String> partners = List.of();
    private static volatile long listFetchedAt;
    private static volatile boolean listLoading;
    private static int ticks;
    private static boolean sent;

    public static void tick(Minecraft mc) {
        ServerData server = mc.getCurrentServer();
        if (mc.player == null || mc.getConnection() == null || server == null || mc.isLocalServer()) {
            ticks = 0;
            sent = false;
            return;
        }
        refreshList();
        if (sent || ++ticks < 100) return;
        if (listFetchedAt == 0) return; // list not loaded yet, try again next tick
        sent = true;
        String host = partnerHost(server.ip, partners);
        if (host == null) return;
        String token = mc.getUser().getAccessToken();
        if (token == null || token.length() < 20) return;
        SolarApi.serverPing(token, host).whenComplete((ok, err) -> {
            if (err != null) RClient.LOG.debug("Partner ping failed: {}", SolarApi.message(err));
        });
    }

    private static void refreshList() {
        if (listLoading || System.currentTimeMillis() - listFetchedAt < LIST_MAX_AGE_MS) return;
        listLoading = true;
        SolarApi.featuredServers().whenComplete((list, err) -> {
            if (list != null) partners = List.copyOf(list);
            // on failure wait a full interval too, so a dead server isn't asked every tick
            listFetchedAt = System.currentTimeMillis();
            listLoading = false;
        });
    }

    /** Lower-case host without port or trailing dots. */
    static String normalize(String address) {
        if (address == null) return "";
        String host = address.trim().toLowerCase(Locale.ROOT);
        int colon = host.lastIndexOf(':');
        if (colon > 0 && host.indexOf(':') == colon) host = host.substring(0, colon);
        while (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        return host;
    }

    /** The partner this address belongs to (the host itself or a subdomain of it), or null. */
    static String partnerHost(String address, List<String> partners) {
        String host = normalize(address);
        if (host.isEmpty()) return null;
        for (String p : partners) {
            String partner = normalize(p);
            if (!partner.isEmpty() && (host.equals(partner) || host.endsWith("." + partner))) return partner;
        }
        return null;
    }
}
