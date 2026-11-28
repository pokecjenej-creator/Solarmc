package dev.rclient.legacy;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rclient.RClient;
import dev.rclient.cosmetic.CapeCatalog;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.living.player.PlayerEntity;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Solar capes on 1.8.9: asks the Solar Client service which players around you wear a Solar cape (same "lookup"
 * action as the 1.21+ mod) and caches uuid -> cape id. Network calls are asynchronous, never on the game thread.
 */
public final class CapeLookup {
    private CapeLookup() {}

    private static final String ENDPOINT = "https://ovuqtzkvkpfdubvoejvx.supabase.co/functions/v1/rclient";
    private static final long REFRESH_MS = 30_000;
    private static final int MAX_PER_REQUEST = 200;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private static final Map<UUID, String> CAPES = new ConcurrentHashMap<>();
    private static final Set<UUID> asked = ConcurrentHashMap.newKeySet();
    private static volatile boolean inFlight;
    private static long lastRefresh;
    private static boolean wasConnected;

    /** Dev/testing only: -Drclient.testCape=&lt;id&gt; puts that cape on yourself. */
    private static final String TEST_CAPE = System.getProperty("rclient.testCape");
    private static volatile UUID self;

    /** The Solar cape a player wears, or null. */
    public static String capeFor(UUID uuid) {
        if (uuid == null) return null;
        if (TEST_CAPE != null && uuid.equals(self) && CapeCatalog.isKnown(TEST_CAPE)) return TEST_CAPE;
        return CAPES.get(uuid);
    }

    /** Called every client tick. */
    public static void tick(Minecraft mc) {
        if (mc.world == null || mc.player == null) {
            if (wasConnected) { CAPES.clear(); asked.clear(); lastRefresh = 0; }
            wasConnected = false;
            return;
        }
        wasConnected = true;
        self = mc.player.getUuid();
        Set<UUID> present = new HashSet<>();
        present.add(mc.player.getUuid());
        for (PlayerEntity p : mc.world.players) present.add(p.getUuid());

        long now = System.currentTimeMillis();
        boolean newcomer = !asked.containsAll(present);
        if (inFlight || (!newcomer && now - lastRefresh < REFRESH_MS)) return;
        lastRefresh = now;
        lookup(new ArrayList<>(present));
    }

    private static void lookup(List<UUID> uuids) {
        if (uuids.size() > MAX_PER_REQUEST) uuids = uuids.subList(0, MAX_PER_REQUEST);
        asked.addAll(uuids);
        HttpRequest req = HttpRequest.newBuilder(URI.create(ENDPOINT))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody(uuids)))
                .build();
        final List<UUID> requested = uuids;
        inFlight = true;
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
            inFlight = false;
            if (err != null || res.statusCode() != 200) {
                RClient.LOG.debug("Solar cape lookup failed: {}", err != null ? err.toString() : "HTTP " + res.statusCode());
                return;
            }
            Map<UUID, String> found = parseCapes(res.body());
            // players we asked about but who are not in the reply have no Solar cape (anymore)
            for (UUID u : requested) {
                String id = found.get(u);
                if (id == null) CAPES.remove(u); else CAPES.put(u, id);
            }
        });
    }

    static String requestBody(List<UUID> uuids) {
        JsonArray ids = new JsonArray();
        for (UUID u : uuids) ids.add(u.toString().replace("-", ""));
        JsonObject body = new JsonObject();
        body.addProperty("action", "lookup");
        body.add("uuids", ids);
        return body.toString();
    }

    /** "capes": {uuid without dashes: cape id}; unknown cape ids and unreadable uuids are skipped. */
    static Map<UUID, String> parseCapes(String body) {
        Map<UUID, String> out = new HashMap<>();
        try {
            JsonElement root = JsonParser.parseString(body);
            if (!root.isJsonObject()) return out;
            JsonElement capes = root.getAsJsonObject().get("capes");
            if (capes == null || !capes.isJsonObject()) return out;
            for (Map.Entry<String, JsonElement> e : capes.getAsJsonObject().entrySet()) {
                if (!e.getValue().isJsonPrimitive()) continue;
                String id = e.getValue().getAsString();
                UUID u = parseUuid(e.getKey());
                if (u != null && CapeCatalog.isKnown(id)) out.put(u, id);
            }
        } catch (RuntimeException ignored) {
            // not JSON: no capes
        }
        return out;
    }

    /** Resource path of the texture to draw for a cape at time {@code nowMs} (animated capes change frame). */
    public static String texturePath(String capeId, long nowMs) {
        return "textures/capes/" + CapeCatalog.frameTexture(capeId, nowMs) + ".png";
    }

    private static UUID parseUuid(String s) {
        if (s == null || s.length() != 32) return null;
        try {
            return UUID.fromString(s.substring(0, 8) + "-" + s.substring(8, 12) + "-" + s.substring(12, 16) + "-"
                    + s.substring(16, 20) + "-" + s.substring(20));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
