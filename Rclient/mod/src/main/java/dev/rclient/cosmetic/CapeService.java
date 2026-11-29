package dev.rclient.cosmetic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rclient.RClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Solar capes for the light versions (Ornithe 1.8 - 1.12, Fabric 1.14 - 1.20): asks the Solar Client service which of
 * the players around you wear a Solar cape (the "lookup" action, like {@link CapeManager}) and caches uuid -> cape id.
 * Plain Java (no Minecraft classes), so every version shares it; each version only reports who is around.
 * Network calls are asynchronous, never on the game thread.
 */
public final class CapeService {
    private CapeService() {}

    private static final String ENDPOINT = "https://ovuqtzkvkpfdubvoejvx.supabase.co/functions/v1/rclient";
    private static final long REFRESH_MS = 30_000;
    private static final int MAX_PER_REQUEST = 200;
    private static HttpClient http;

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

    /** Called every client tick. {@code you} is null when not in a world; {@code around} are the players in it. */
    public static void tick(UUID you, Collection<UUID> around) {
        if (you == null) {
            if (wasConnected) {
                CAPES.clear();
                asked.clear();
                lastRefresh = 0;
            }
            wasConnected = false;
            return;
        }
        wasConnected = true;
        self = you;
        Set<UUID> present = new HashSet<>(around);
        present.add(you);
        long now = System.currentTimeMillis();
        if (!shouldLookup(inFlight, !asked.containsAll(present), lastRefresh, now)) return;
        lastRefresh = now;
        lookup(new ArrayList<>(present));
    }

    /** Ask again when a new player shows up, or every 30 seconds; never while a lookup is running. */
    static boolean shouldLookup(boolean running, boolean newcomer, long lastMs, long nowMs) {
        return !running && (newcomer || nowMs - lastMs >= REFRESH_MS);
    }

    private static void lookup(List<UUID> uuids) {
        if (uuids.size() > MAX_PER_REQUEST) uuids = uuids.subList(0, MAX_PER_REQUEST);
        asked.addAll(uuids);
        if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        HttpRequest req = HttpRequest.newBuilder(URI.create(ENDPOINT))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody(uuids)))
                .build();
        final List<UUID> requested = uuids;
        inFlight = true;
        http.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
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
            // the instance parse works on every Gson (1.16.5 ships 2.8, which has no parseString)
            @SuppressWarnings("deprecation") JsonElement root = new JsonParser().parse(body);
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

    /** Resource path (in the rclient namespace) of the texture for a cape at time {@code nowMs}. */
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
