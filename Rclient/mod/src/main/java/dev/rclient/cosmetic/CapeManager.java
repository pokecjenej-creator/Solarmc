package dev.rclient.cosmetic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rclient.RClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rclient capes: asks the Rclient service which of the players around you have an Rclient cape
 * equipped and caches uuid -> cape id. All network calls are asynchronous (never on the render thread).
 */
public final class CapeManager {
    private CapeManager() {}

    private static final String ENDPOINT = "https://ovuqtzkvkpfdubvoejvx.supabase.co/functions/v1/rclient";
    private static final long REFRESH_MS = 30_000;
    private static final int MAX_PER_REQUEST = 200;

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final Map<UUID, String> CAPES = new ConcurrentHashMap<>();
    /** Cosmetics Store effects per player: hat (halo/crown), aura and boots trail ids. */
    private static final Map<UUID, String> HATS = new ConcurrentHashMap<>();
    private static final Map<UUID, String> AURAS = new ConcurrentHashMap<>();
    private static final Map<UUID, String> BOOTS = new ConcurrentHashMap<>();
    /** 1.0.22 slots: wings/backpacks (hide the cape), face items and pets. */
    private static final Map<UUID, String> BACKS = new ConcurrentHashMap<>();
    private static final Map<UUID, String> FACES = new ConcurrentHashMap<>();
    private static final Map<UUID, String> PETS = new ConcurrentHashMap<>();
    /** Tags admins gave a player (shown after the name in the tab list), each with its colour. */
    public record Tag(String text, int rgb) {}
    private static final Map<UUID, List<Tag>> TAGS = new ConcurrentHashMap<>();
    private static final int DEFAULT_TAG_RGB = 0xFFB43A;
    /** Solar club tag per player (lookup reply "clubs"), shown as [TAG] after the name. */
    private static final Map<UUID, dev.rclient.solar.ClubsJson.Tag> CLUBS = new ConcurrentHashMap<>();
    /** Players the server reports as Solar Client users (lookup reply "solar": [uuid without dashes, ...]). */
    private static final Set<UUID> SOLAR = ConcurrentHashMap.newKeySet();
    /** Role per player for the badge colour (lookup reply "badges": staff / creator / beta / plus; missing = grey). */
    private static final Map<UUID, String> BADGES = new ConcurrentHashMap<>();
    private static final Set<UUID> asked = ConcurrentHashMap.newKeySet();
    private static volatile boolean inFlight;
    private static long lastRefresh;
    private static boolean wasConnected;

    /** Dev/testing only: -Drclient.testCape=gold gives your own player that cape locally. */
    private static final String TEST_CAPE = System.getProperty("rclient.testCape");

    /** Wardrobe preview for your own player: slot (cape/hat/aura/boots) -> item id, or "none" to show nothing. */
    private static final Map<String, String> PREVIEW = new ConcurrentHashMap<>();

    /** Cape id for this player, or null. */
    public static String capeFor(UUID uuid) {
        String preview = isSelf(uuid) ? PREVIEW.get("cape") : null;
        if (preview != null) return "none".equals(preview) || !CapeCatalog.isKnown(preview) ? null : preview;
        return CAPES.get(uuid);
    }

    public static String hatFor(UUID uuid) { return testOr(uuid, "hat", "rclient.testHat", HATS); }

    /**
     * Tags of this player (empty if none). Dev/testing only: -Drclient.testTags=Owner:#FFB400,Beta Tester gives your
     * own player these tags locally (read on every call so a game test can change them).
     */
    public static List<Tag> tagsFor(UUID uuid) {
        if (uuid == null) return List.of();
        String test = System.getProperty("rclient.testTags");
        if (test != null && !test.isEmpty() && isSelf(uuid)) {
            List<Tag> out = new ArrayList<>();
            for (String part : test.split(",")) {
                String[] tc = part.split(":", 2);
                if (tc[0].isBlank()) continue;
                out.add(new Tag(tc[0].trim(), tc.length > 1 ? parseRgb(tc[1], DEFAULT_TAG_RGB) : DEFAULT_TAG_RGB));
            }
            return out;
        }
        return TAGS.getOrDefault(uuid, List.of());
    }
    /**
     * Club tag of this player, or null. Dev/testing only: -Drclient.testClub=SUN:#FF9A3A gives your own player that
     * tag locally (read on every call so a game test can change it).
     */
    public static dev.rclient.solar.ClubsJson.Tag clubFor(UUID uuid) {
        if (uuid == null) return null;
        String test = System.getProperty("rclient.testClub");
        if (test != null && !test.isEmpty() && isSelf(uuid)) {
            String[] tc = test.split(":", 2);
            return new dev.rclient.solar.ClubsJson.Tag(tc[0].trim().toUpperCase(Locale.ROOT),
                    tc.length > 1 ? dev.rclient.solar.ClubsJson.rgb(tc[1]) : dev.rclient.solar.ClubsJson.DEFAULT_RGB);
        }
        return CLUBS.get(uuid);
    }

    /** Clubs screen: your own club changed (joined, left, new tag/colour); show it right away. */
    public static void setSelfClub(dev.rclient.solar.ClubsJson.Tag tag) {
        UUID self = Minecraft.getInstance().getUser().getProfileId();
        if (self == null) return;
        if (tag == null) CLUBS.remove(self); else CLUBS.put(self, tag);
    }

    /** Badge role of this player, or null (grey). Dev/testing only: -Drclient.testBadge=plus for your own player. */
    public static String badgeFor(UUID uuid) { return testOr(uuid, "badge", "rclient.testBadge", BADGES); }

    public static String auraFor(UUID uuid) { return testOr(uuid, "aura", "rclient.testAura", AURAS); }
    public static String bootsFor(UUID uuid) { return testOr(uuid, "boots", "rclient.testBoots", BOOTS); }
    public static String backFor(UUID uuid) { return testOr(uuid, "back", "rclient.testBack", BACKS); }
    public static String faceFor(UUID uuid) { return testOr(uuid, "face", "rclient.testFace", FACES); }
    public static String petFor(UUID uuid) { return testOr(uuid, "pet", "rclient.testPet", PETS); }

    /** Wardrobe: show itemId ("none" = nothing) in slot on your own player until {@link #clearPreview()}. */
    public static void preview(String slot, String itemId) {
        PREVIEW.put(slot, itemId);
    }

    public static void clearPreview() {
        PREVIEW.clear();
    }

    /** Wardrobe: your own equipped item changed; show it right away instead of after the next lookup. */
    public static void setSelf(String slot, String itemId) {
        UUID self = Minecraft.getInstance().getUser().getProfileId();
        Map<UUID, String> map = switch (slot) {
            case "cape" -> CAPES;
            case "hat" -> HATS;
            case "aura" -> AURAS;
            case "boots" -> BOOTS;
            case "back" -> BACKS;
            case "face" -> FACES;
            case "pet" -> PETS;
            default -> null;
        };
        if (map == null) return;
        if (itemId == null || "none".equals(itemId)) map.remove(self); else map.put(self, itemId);
    }

    private static boolean isSelf(UUID uuid) {
        return uuid != null && uuid.equals(Minecraft.getInstance().getUser().getProfileId());
    }

    /**
     * True if this player uses Solar Client (shows the Solar badge next to their name). You always do; others when the
     * server lookup lists them. Dev/testing only: -Drclient.testSolar=uuid1,uuid2 marks extra players.
     */
    public static boolean isSolar(UUID uuid) {
        if (uuid == null) return false;
        var self = Minecraft.getInstance().player;
        if (self != null && self.getUUID().equals(uuid)) return true;
        if (SOLAR.contains(uuid)) return true;
        String test = System.getProperty("rclient.testSolar");
        return test != null && test.contains(uuid.toString());
    }

    /**
     * Dev/testing only: -Drclient.testHat=halo_sun / -Drclient.testAura=aura_enchant / -Drclient.testBoots=boots_flame
     * show that item on your own player locally (read on every call so a game test can switch items).
     */
    private static String testOr(UUID uuid, String slot, String property, Map<UUID, String> map) {
        String preview = isSelf(uuid) ? PREVIEW.get(slot) : null;
        if (preview != null) return "none".equals(preview) ? null : preview;
        String test = System.getProperty(property);
        if (test != null && !test.isEmpty()) {
            var self = Minecraft.getInstance().player;
            if (self != null && self.getUUID().equals(uuid)) return test;
        }
        return map.get(uuid);
    }

    /** Called every client tick while the "Rclient Capes" module is enabled. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        boolean connected = mc.getConnection() != null && mc.level != null && mc.player != null;
        if (!connected) {
            if (wasConnected) clear();
            wasConnected = false;
            return;
        }
        wasConnected = true;
        if (TEST_CAPE != null && CapeCatalog.isKnown(TEST_CAPE)) CAPES.put(mc.player.getUUID(), TEST_CAPE);

        Set<UUID> present = new HashSet<>();
        present.add(mc.player.getUUID());
        for (Player p : mc.level.players()) present.add(p.getUUID());

        long now = System.currentTimeMillis();
        boolean newcomer = !asked.containsAll(present);
        if (inFlight || (!newcomer && now - lastRefresh < REFRESH_MS)) return;
        lastRefresh = now;
        lookup(new ArrayList<>(present));
    }

    public static void clear() {
        CAPES.clear();
        HATS.clear();
        AURAS.clear();
        BOOTS.clear();
        BACKS.clear();
        FACES.clear();
        PETS.clear();
        SOLAR.clear();
        BADGES.clear();
        TAGS.clear();
        CLUBS.clear();
        asked.clear();
        lastRefresh = 0;
    }

    private static void lookup(List<UUID> uuids) {
        if (uuids.size() > MAX_PER_REQUEST) uuids = uuids.subList(0, MAX_PER_REQUEST);
        asked.addAll(uuids);
        JsonArray ids = new JsonArray();
        for (UUID u : uuids) ids.add(u.toString().replace("-", ""));
        JsonObject body = new JsonObject();
        body.addProperty("action", "lookup");
        body.add("uuids", ids);

        HttpRequest req = HttpRequest.newBuilder(URI.create(ENDPOINT))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        final List<UUID> requested = uuids;
        inFlight = true;
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
            inFlight = false;
            if (err != null || res.statusCode() != 200) {
                RClient.LOG.debug("Rclient cape lookup failed: {}", err != null ? err.toString() : "HTTP " + res.statusCode());
                return;
            }
            try {
                JsonObject capes = JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonObject("capes");
                Map<UUID, String> found = new HashMap<>();
                if (capes != null) {
                    for (Map.Entry<String, JsonElement> e : capes.entrySet()) {
                        String id = e.getValue().getAsString();
                        UUID u = parse(e.getKey());
                        if (u != null && CapeCatalog.isKnown(id)) found.put(u, id);
                    }
                }
                JsonObject root = JsonParser.parseString(res.body()).getAsJsonObject();
                Map<UUID, String> hats = readMap(root, "hats");
                Map<UUID, String> auras = readMap(root, "auras");
                Map<UUID, String> boots = readMap(root, "boots");
                Map<UUID, String> backs = readMap(root, "backs");
                Map<UUID, String> faces = readMap(root, "faces");
                Map<UUID, String> pets = readMap(root, "pets");
                Map<UUID, List<Tag>> tags = readTags(root);
                Map<UUID, String> badges = readMap(root, "badges");
                Map<UUID, dev.rclient.solar.ClubsJson.Tag> clubs = new HashMap<>();
                dev.rclient.solar.ClubsJson.lookupTags(root).forEach((k, v) -> {
                    UUID u = parse(k);
                    if (u != null) clubs.put(u, v);
                });
                Set<UUID> solar = new HashSet<>();
                if (root.has("solar") && root.get("solar").isJsonArray()) {
                    for (JsonElement e : root.getAsJsonArray("solar")) {
                        UUID u = e.isJsonPrimitive() ? parse(e.getAsString()) : null;
                        if (u != null) solar.add(u);
                    }
                }
                for (UUID u : requested) {
                    // anyone with a store item is a Solar user too (older servers without the "solar" field)
                    boolean isSolar = solar.contains(u) || found.containsKey(u) || hats.containsKey(u)
                            || auras.containsKey(u) || boots.containsKey(u)
                            || backs.containsKey(u) || faces.containsKey(u) || pets.containsKey(u);
                    if (isSolar) SOLAR.add(u); else SOLAR.remove(u);
                    put(HATS, u, hats.get(u));
                    put(AURAS, u, auras.get(u));
                    put(BOOTS, u, boots.get(u));
                    put(BACKS, u, backs.get(u));
                    put(FACES, u, faces.get(u));
                    put(PETS, u, pets.get(u));
                    put(BADGES, u, badges.get(u));
                    List<Tag> t = tags.get(u);
                    if (t == null || t.isEmpty()) TAGS.remove(u); else TAGS.put(u, t);
                    var club = clubs.get(u);
                    if (club == null) CLUBS.remove(u); else CLUBS.put(u, club);
                }
                // players we asked about but who are not in the reply have no Rclient cape (anymore)
                for (UUID u : requested) {
                    if (TEST_CAPE != null && Minecraft.getInstance().player != null && u.equals(Minecraft.getInstance().player.getUUID())) continue;
                    String id = found.get(u);
                    if (id == null) CAPES.remove(u); else CAPES.put(u, id);
                }
            } catch (Exception ex) {
                RClient.LOG.debug("Bad Rclient cape reply", ex);
            }
        });
    }

    private static Map<UUID, String> readMap(JsonObject root, String key) {
        Map<UUID, String> out = new HashMap<>();
        JsonObject obj = root.has(key) && root.get(key).isJsonObject() ? root.getAsJsonObject(key) : null;
        if (obj == null) return out;
        for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
            UUID u = parse(e.getKey());
            if (u != null && e.getValue().isJsonPrimitive()) out.put(u, e.getValue().getAsString());
        }
        return out;
    }

    /** "tags": {uuid: ["Owner", ...]} and (servers from 1.0.20) "tagColors": {"owner": "#FFB400", ...}. */
    private static Map<UUID, List<Tag>> readTags(JsonObject root) {
        Map<UUID, List<Tag>> out = new HashMap<>();
        JsonObject tags = root.has("tags") && root.get("tags").isJsonObject() ? root.getAsJsonObject("tags") : null;
        if (tags == null) return out;
        JsonObject colors = root.has("tagColors") && root.get("tagColors").isJsonObject() ? root.getAsJsonObject("tagColors") : new JsonObject();
        for (Map.Entry<String, JsonElement> e : tags.entrySet()) {
            UUID u = parse(e.getKey());
            if (u == null || !e.getValue().isJsonArray()) continue;
            List<Tag> list = new ArrayList<>();
            for (JsonElement t : e.getValue().getAsJsonArray()) {
                if (!t.isJsonPrimitive()) continue;
                String text = t.getAsString().trim();
                if (text.isEmpty()) continue;
                JsonElement c = colors.get(text.toLowerCase(Locale.ROOT));
                int rgb = c != null && c.isJsonPrimitive() ? parseRgb(c.getAsString(), DEFAULT_TAG_RGB) : DEFAULT_TAG_RGB;
                list.add(new Tag(text, rgb));
            }
            out.put(u, list);
        }
        return out;
    }

    private static int parseRgb(String s, int fallback) {
        try {
            String hex = s.trim().replace("#", "");
            return hex.length() == 6 ? Integer.parseInt(hex, 16) : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static void put(Map<UUID, String> map, UUID u, String id) {
        if (id == null) map.remove(u); else map.put(u, id);
    }

    private static UUID parse(String s) {
        try {
            if (s.length() == 32) s = s.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5");
            return UUID.fromString(s);
        } catch (Exception e) {
            return null;
        }
    }
}
