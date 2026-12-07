package dev.rclient.solar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Solar server reply types and their parsing (plain Java, no Minecraft classes). Unknown fields are ignored. */
public final class Json {
    private Json() {}

    public record NewsItem(long id, String title, String body, String author, String createdAt) {}

    public record StoreItem(String id, String slot, String name, int price, String description, boolean owned) {}

    /** A Solar partner server (edge function "featured", kind "server"). */
    public record FeaturedServer(String title, String address, String description) {}

    public record Cape(String id, String name, String requirement, boolean unlocked) {}

    /** equipped: slot ("cape", "hat", "aura", "boots", "back", "face", "pet") -> item id or "none". */
    public record Wardrobe(long coins, Map<String, String> equipped, List<StoreItem> items, List<Cape> solarCapes) {}

    public static List<NewsItem> parseNews(String body) {
        List<NewsItem> out = new ArrayList<>();
        for (JsonElement e : array(JsonParser.parseString(body).getAsJsonObject(), "news")) {
            JsonObject o = e.getAsJsonObject();
            out.add(new NewsItem(o.has("id") ? o.get("id").getAsLong() : 0, str(o, "title"), str(o, "body"),
                    str(o, "author"), str(o, "createdAt")));
        }
        // ISO-8601 timestamps sort as text
        out.sort(Comparator.comparing(NewsItem::createdAt).reversed());
        return out;
    }

    /** The partner servers of a "featured" reply, in server order; modpacks and rows without an address are skipped. */
    public static List<FeaturedServer> parseFeaturedServers(String body) {
        List<FeaturedServer> out = new ArrayList<>();
        for (JsonElement e : array(JsonParser.parseString(body).getAsJsonObject(), "featured")) {
            if (!e.isJsonObject()) continue;
            JsonObject o = e.getAsJsonObject();
            String address = str(o, "value").trim();
            if (!"server".equals(str(o, "kind")) || address.isEmpty()) continue;
            String title = str(o, "title").trim();
            out.add(new FeaturedServer(title.isEmpty() ? address : title, address, str(o, "description").trim()));
        }
        return out;
    }

    public static Wardrobe parseWardrobe(String storeBody, String cosmeticsBody) {
        JsonObject store = JsonParser.parseString(storeBody).getAsJsonObject();
        JsonObject cosmetics = JsonParser.parseString(cosmeticsBody).getAsJsonObject();

        Map<String, String> equipped = new LinkedHashMap<>();
        JsonObject eq = store.has("equipped") && store.get("equipped").isJsonObject() ? store.getAsJsonObject("equipped") : new JsonObject();
        for (String slot : List.of("cape", "hat", "aura", "boots", "back", "face", "pet")) {
            String v = str(eq, slot);
            equipped.put(slot, v.isEmpty() ? "none" : v);
        }

        List<StoreItem> items = new ArrayList<>();
        for (JsonElement e : array(store, "items")) {
            JsonObject o = e.getAsJsonObject();
            items.add(new StoreItem(str(o, "id"), str(o, "slot"), str(o, "name"),
                    o.has("price") ? o.get("price").getAsInt() : 0, str(o, "description"), bool(o, "owned")));
        }

        List<Cape> capes = new ArrayList<>();
        for (JsonElement e : array(cosmetics, "capes")) {
            JsonObject o = e.getAsJsonObject();
            capes.add(new Cape(str(o, "id"), str(o, "name"), str(o, "requirement"), bool(o, "unlocked")));
        }
        long coins = store.has("coins") ? store.get("coins").getAsLong() : 0;
        return new Wardrobe(coins, equipped, items, capes);
    }

    // ---- daily rewards ("daily" / "daily_claim") ----

    /** rewards: coins for streak day 1..7 (day 7 and later pay the last one); reward: what the next claim pays. */
    public record Login(int streak, boolean claimable, boolean claimedToday, int needMinutes, int reward, List<Integer> rewards) {}

    /** progress/goal: minutes for playtime quests, joins for the partner quest. */
    public record Quest(String id, String name, String description, int progress, int goal, int coins, boolean done) {}

    /** day: UTC date; resetAt: ISO time of the next reset; claimed: coins just paid by daily_claim (else 0). */
    public record Daily(String day, String resetAt, int playMinutes, long coins, Login login, List<Quest> quests, int claimed) {}

    public static Daily parseDaily(String body) {
        JsonObject o = JsonParser.parseString(body).getAsJsonObject();
        JsonObject l = o.has("login") && o.get("login").isJsonObject() ? o.getAsJsonObject("login") : new JsonObject();
        List<Integer> rewards = new ArrayList<>();
        for (JsonElement e : array(l, "rewards")) rewards.add(e.getAsInt());
        Login login = new Login(num(l, "streak"), bool(l, "claimable"), bool(l, "claimedToday"), num(l, "needMinutes"),
                num(l, "reward"), rewards);
        List<Quest> quests = new ArrayList<>();
        for (JsonElement e : array(o, "quests")) {
            JsonObject q = e.getAsJsonObject();
            quests.add(new Quest(str(q, "id"), str(q, "name"), str(q, "description"), num(q, "progress"),
                    num(q, "goal"), num(q, "coins"), bool(q, "done")));
        }
        long coins = o.has("coins") ? o.get("coins").getAsLong() : 0;
        return new Daily(str(o, "day"), str(o, "resetAt"), num(o, "playMinutes"), coins, login, quests, num(o, "claimed"));
    }

    // ---- advent calendar ("advent" / "advent_claim") ----

    /** One door: coins, or a winter cosmetic (itemId non-empty). openable = the server lets you open it now. */
    public record AdventDoor(int day, int coins, String itemId, String itemName, String itemSlot, boolean claimed, boolean openable) {
        public boolean hasItem() { return !itemId.isEmpty(); }
    }

    /**
     * today: UTC date; open: doors that have come (catch-up included); active: doors can be opened at all;
     * needMinutes: playtime still needed today before any door opens; claimed: the door advent_claim just opened, or null.
     */
    public record Advent(int year, String today, int open, boolean active, String lastDay, String resetAt, int needMinutes,
                         long coins, List<AdventDoor> doors, AdventDoor claimed) {}

    public static Advent parseAdvent(String body) {
        JsonObject o = JsonParser.parseString(body).getAsJsonObject();
        List<AdventDoor> doors = new ArrayList<>();
        for (JsonElement e : array(o, "doors")) {
            if (e.isJsonObject()) doors.add(door(e.getAsJsonObject(), false));
        }
        AdventDoor claimed = o.has("claimed") && o.get("claimed").isJsonObject() ? door(o.getAsJsonObject("claimed"), true) : null;
        long coins = o.has("coins") && o.get("coins").isJsonPrimitive() ? o.get("coins").getAsLong() : 0;
        return new Advent(num(o, "year"), str(o, "today"), num(o, "open"), bool(o, "active"), str(o, "lastDay"),
                str(o, "resetAt"), num(o, "needMinutes"), coins, doors, claimed);
    }

    private static AdventDoor door(JsonObject d, boolean claimed) {
        JsonObject item = d.has("item") && d.get("item").isJsonObject() ? d.getAsJsonObject("item") : new JsonObject();
        return new AdventDoor(num(d, "day"), num(d, "coins"), str(item, "id"), str(item, "name"), str(item, "slot"),
                claimed || bool(d, "claimed"), !claimed && bool(d, "openable"));
    }

    /** Addresses of the pinned partner servers from the public "featured" reply (daily "join a partner server" quest). */
    public static List<String> parsePartnerAddresses(String body) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : array(JsonParser.parseString(body).getAsJsonObject(), "featured")) {
            JsonObject o = e.getAsJsonObject();
            if ("server".equals(str(o, "kind")) && bool(o, "pinned") && !str(o, "value").isEmpty()) out.add(str(o, "value"));
        }
        return out;
    }

    private static int num(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsInt() : 0;
    }

    /** The server's {"error": "..."} message, or null. */
    static String error(String body) {
        try {
            JsonObject o = JsonParser.parseString(body).getAsJsonObject();
            String e = str(o, "error");
            return e.isEmpty() ? null : e;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static JsonArray array(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonArray() ? o.getAsJsonArray(key) : new JsonArray();
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }

    private static boolean bool(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsBoolean();
    }
}
