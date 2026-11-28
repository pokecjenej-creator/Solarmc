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
