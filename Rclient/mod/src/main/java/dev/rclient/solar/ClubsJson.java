package dev.rclient.solar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The Solar Clubs state every club action of the Solar server returns, plus the "clubs" part of the public lookup
 * (plain Java, no Minecraft classes). Missing or null fields become empty values, never exceptions.
 */
public final class ClubsJson {
    private ClubsJson() {}

    public static final int DEFAULT_RGB = 0xFFC400;
    public static final int MAX_MEMBERS = 50;

    public record Me(String uuid, String name) {}

    /** role: owner, officer or member. */
    public record Member(String uuid, String name, String role, boolean online, String joinedAt, double hours) {
        public boolean isOwner() { return "owner".equals(role); }
        public boolean isOfficer() { return "officer".equals(role); }
    }

    public record Invited(String uuid, String name, String at) {}

    public record Club(long id, String name, String tag, int rgb, String owner, String description, boolean open,
                       String createdAt, String role, List<Member> members, List<Invited> invited) {
        public boolean isOwner() { return "owner".equals(role); }
        /** Owner or officer: may invite and remove members. */
        public boolean canManage() { return "owner".equals(role) || "officer".equals(role); }
    }

    public record Invite(long club, String name, String tag, int rgb, String from, String fromName, String at) {}

    public record TopClub(long id, String name, String tag, int rgb, boolean open, String description, int members, double hours) {}

    /** top and openClubs are only filled by club_top. */
    public record State(Me me, Club club, List<Invite> invites, List<TopClub> top, List<TopClub> openClubs) {}

    /** A club tag shown after a player's name. */
    public record Tag(String tag, int rgb) {}

    public static State parse(String body) {
        JsonObject o = JsonParser.parseString(body).getAsJsonObject();
        JsonObject me = obj(o, "me");
        return new State(
                new Me(str(me, "uuid"), str(me, "name")),
                club(o),
                list(o, "invites", i -> new Invite(num(i, "club"), str(i, "name"), str(i, "tag"), rgb(str(i, "color")),
                        str(i, "from"), str(i, "fromName"), str(i, "at"))),
                list(o, "top", ClubsJson::topClub),
                list(o, "openClubs", ClubsJson::topClub));
    }

    private static Club club(JsonObject o) {
        if (!o.has("club") || !o.get("club").isJsonObject()) return null;
        JsonObject c = o.getAsJsonObject("club");
        return new Club(num(c, "id"), str(c, "name"), str(c, "tag"), rgb(str(c, "color")), str(c, "owner"),
                str(c, "description"), bool(c, "open"), str(c, "createdAt"), orDefault(str(c, "role"), "member"),
                list(c, "members", m -> new Member(str(m, "uuid"), str(m, "name"), orDefault(str(m, "role"), "member"),
                        bool(m, "online"), str(m, "joinedAt"), dbl(m, "hours"))),
                list(c, "invited", i -> new Invited(str(i, "uuid"), str(i, "name"), str(i, "at"))));
    }

    private static TopClub topClub(JsonObject t) {
        return new TopClub(num(t, "id"), str(t, "name"), str(t, "tag"), rgb(str(t, "color")), bool(t, "open"),
                str(t, "description"), (int) num(t, "members"), dbl(t, "hours"));
    }

    /**
     * The lookup reply's "clubs": {uuid: {"tag": "SUN", "color": "#FF9A3A"}} -> uuid (as sent) -> tag. Entries without
     * a valid 2-5 character tag are skipped; older servers without "clubs" give an empty map.
     */
    public static Map<String, Tag> lookupTags(JsonObject root) {
        Map<String, Tag> out = new HashMap<>();
        JsonObject clubs = root != null && root.has("clubs") && root.get("clubs").isJsonObject() ? root.getAsJsonObject("clubs") : null;
        if (clubs == null) return out;
        for (Map.Entry<String, JsonElement> e : clubs.entrySet()) {
            if (!e.getValue().isJsonObject()) continue;
            JsonObject c = e.getValue().getAsJsonObject();
            String tag = str(c, "tag").trim();
            if (!tag.matches("[A-Za-z0-9]{2,5}")) continue;
            out.put(e.getKey(), new Tag(tag.toUpperCase(java.util.Locale.ROOT), rgb(str(c, "color"))));
        }
        return out;
    }

    /** "#RRGGBB" -> 0xRRGGBB, the Solar yellow if missing or malformed. */
    public static int rgb(String s) {
        if (s == null) return DEFAULT_RGB;
        String hex = s.trim().replace("#", "");
        if (!hex.matches("[0-9A-Fa-f]{6}")) return DEFAULT_RGB;
        return Integer.parseInt(hex, 16);
    }

    /** 0xRRGGBB -> "#RRGGBB". */
    public static String hex(int rgb) {
        return String.format("#%06X", rgb & 0xFFFFFF);
    }

    /** Client-side check before sending: same rules as the server (2-5 letters/digits). Returns the upper-case tag or null. */
    public static String cleanTag(String raw) {
        String t = raw == null ? "" : raw.trim().toUpperCase(java.util.Locale.ROOT);
        return t.matches("[A-Z0-9]{2,5}") ? t : null;
    }

    /** Club name 3-24 characters of letters, digits, spaces, _ - '; returns the trimmed name or null. */
    public static String cleanName(String raw) {
        String n = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
        return n.length() >= 3 && n.length() <= 24 && n.matches("[A-Za-z0-9 _'\\-]+") ? n : null;
    }

    private static String orDefault(String s, String fallback) {
        return s.isEmpty() ? fallback : s;
    }

    private static <T> List<T> list(JsonObject o, String key, Function<JsonObject, T> map) {
        List<T> out = new ArrayList<>();
        JsonArray a = o.has(key) && o.get(key).isJsonArray() ? o.getAsJsonArray(key) : new JsonArray();
        for (JsonElement e : a) if (e.isJsonObject()) out.add(map.apply(e.getAsJsonObject()));
        return List.copyOf(out);
    }

    private static JsonObject obj(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : new JsonObject();
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }

    private static boolean bool(JsonObject o, String key) {
        try {
            return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsBoolean();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static long num(JsonObject o, String key) {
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
