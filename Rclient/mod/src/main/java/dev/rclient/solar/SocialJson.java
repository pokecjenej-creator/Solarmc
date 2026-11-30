package dev.rclient.solar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Outfits, gifts and leaderboard replies of the Solar server (plain Java, no Minecraft classes). Missing or null
 * fields become empty values, never exceptions.
 */
public final class SocialJson {
    private SocialJson() {}

    public static final List<String> SLOTS = List.of("cape", "hat", "aura", "boots", "back", "face", "pet");

    // ---- outfits ("outfits", "outfit_save", "outfit_apply", "outfit_delete") ----

    /** items: slot -> item id or "none" for every slot in {@link #SLOTS}. */
    public record Outfit(long id, String name, Map<String, String> items) {}

    /** applied: what outfit_apply put on (slot -> id); skipped: names of items you can't wear any more. */
    public record Outfits(int max, List<Outfit> outfits, Map<String, String> applied, List<String> skipped) {}

    public static Outfits parseOutfits(String body) {
        JsonObject o = JsonParser.parseString(body).getAsJsonObject();
        List<Outfit> outfits = new ArrayList<>();
        for (JsonElement e : array(o, "outfits")) {
            if (!e.isJsonObject()) continue;
            JsonObject f = e.getAsJsonObject();
            JsonObject items = obj(f, "items");
            Map<String, String> map = new LinkedHashMap<>();
            for (String s : SLOTS) map.put(s, str(items, s).isEmpty() ? "none" : str(items, s));
            outfits.add(new Outfit(lng(f, "id"), str(f, "name"), map));
        }
        Map<String, String> applied = new LinkedHashMap<>();
        JsonObject a = obj(o, "applied");
        for (String s : SLOTS) if (!str(a, s).isEmpty()) applied.put(s, str(a, s));
        List<String> skipped = new ArrayList<>();
        for (JsonElement e : array(o, "skipped")) if (e.isJsonPrimitive()) skipped.add(e.getAsString());
        int max = num(o, "max");
        return new Outfits(max > 0 ? max : 10, outfits, applied, skipped);
    }

    // ---- gifts ("gift", "gifts_pending", "gifts_seen") ----

    public record GiftSent(String to, String item, long coins) {}

    /** A gift you got and haven't been shown yet. */
    public record Gift(long id, String from, String item, String itemName) {
        /** "Steve sent you Aurora!" */
        public String message() {
            return (from.isEmpty() ? "A friend" : from) + " sent you " + (itemName.isEmpty() ? item : itemName) + "!";
        }
    }

    public static GiftSent parseGiftSent(String body) {
        JsonObject o = JsonParser.parseString(body).getAsJsonObject();
        return new GiftSent(str(o, "to"), str(o, "item"), lng(o, "coins"));
    }

    public static List<Gift> parseGifts(String body) {
        List<Gift> out = new ArrayList<>();
        for (JsonElement e : array(JsonParser.parseString(body).getAsJsonObject(), "gifts")) {
            if (!e.isJsonObject()) continue;
            JsonObject g = e.getAsJsonObject();
            long id = lng(g, "id");
            if (id > 0) out.add(new Gift(id, str(g, "from"), str(g, "item"), str(g, "itemName")));
        }
        return out;
    }

    // ---- leaderboard ----

    /** value: hours (one decimal), streak days or invites, depending on the board. */
    public record Entry(String name, double value) {}

    public record Mine(String name, double hours, int streak, int invites, int rankHours, int rankStreak, int rankInvites) {}

    public record Leaderboard(List<Entry> byHours, List<Entry> byStreak, List<Entry> byInvites, Mine me) {}

    public static Leaderboard parseLeaderboard(String body) {
        JsonObject o = JsonParser.parseString(body).getAsJsonObject();
        JsonObject m = obj(o, "me");
        Mine me = new Mine(str(m, "name"), dbl(m, "hours"), num(m, "streak"), num(m, "invites"),
                num(m, "rankHours"), num(m, "rankStreak"), num(m, "rankInvites"));
        return new Leaderboard(entries(o, "byHours", "hours"), entries(o, "byStreak", "streak"),
                entries(o, "byInvites", "invites"), me);
    }

    private static List<Entry> entries(JsonObject o, String key, String field) {
        List<Entry> out = new ArrayList<>();
        for (JsonElement e : array(o, key)) {
            if (!e.isJsonObject()) continue;
            JsonObject r = e.getAsJsonObject();
            out.add(new Entry(str(r, "name"), dbl(r, field)));
        }
        return out;
    }

    // ---- helpers ----

    private static JsonArray array(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonArray() ? o.getAsJsonArray(key) : new JsonArray();
    }

    private static JsonObject obj(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : new JsonObject();
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }

    private static int num(JsonObject o, String key) {
        return (int) dbl(o, key);
    }

    private static long lng(JsonObject o, String key) {
        try {
            return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsLong() : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static double dbl(JsonObject o, String key) {
        try {
            return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsDouble() : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
