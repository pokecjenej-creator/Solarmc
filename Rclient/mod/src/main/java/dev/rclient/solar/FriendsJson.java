package dev.rclient.solar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The friends/party state every friends action of the Solar server returns (plain Java, no Minecraft classes).
 * Missing or null fields become empty values, never exceptions.
 */
public final class FriendsJson {
    private FriendsJson() {}

    public record Me(String uuid, String name, boolean hideServer) {}

    /** where: menu, singleplayer, multiplayer, realms, private, hidden or offline; server only for multiplayer. */
    public record Friend(String uuid, String name, boolean online, String where, String server, String lastSeen) {
        public boolean canJoin() {
            return online && "multiplayer".equals(where) && server != null && !server.isEmpty();
        }

        /** "on mc.hypixel.net", "in singleplayer", "offline · 2 h ago", ... */
        public String status(long nowMillis) {
            if (!online) {
                String ago = ago(lastSeen, nowMillis);
                return ago == null ? "offline" : "offline · " + ago;
            }
            return switch (where == null ? "" : where) {
                case "multiplayer" -> server != null && !server.isEmpty() ? "on " + server : "on a server";
                case "singleplayer" -> "in singleplayer";
                case "realms" -> "on Realms";
                case "private" -> "on a private server";
                case "hidden" -> "on a server";
                default -> "in the menus";
            };
        }
    }

    public record Request(String uuid, String name, String at) {}

    public record Member(String uuid, String name, boolean online) {}

    public record Party(long id, String leader, String server, String serverAt, List<Member> members, List<Request> invited) {
        public boolean isLeader(String uuid) {
            return leader.equals(uuid);
        }

        public String leaderName() {
            for (Member m : members) if (m.uuid().equals(leader)) return m.name();
            return "The leader";
        }
    }

    public record Invite(long party, String from, String fromName, String at) {}

    public record State(Me me, List<Friend> friends, List<Request> incoming, List<Request> outgoing, Party party, List<Invite> invites) {}

    public static final State EMPTY = new State(new Me("", "", false), List.of(), List.of(), List.of(), null, List.of());

    public static State parse(String body) {
        JsonObject o = JsonParser.parseString(body).getAsJsonObject();
        JsonObject me = obj(o, "me");
        return new State(
                new Me(str(me, "uuid"), str(me, "name"), bool(me, "hideServer")),
                list(o, "friends", f -> new Friend(str(f, "uuid"), str(f, "name"), bool(f, "online"),
                        str(f, "where"), nullable(f, "server"), nullable(f, "lastSeen"))),
                list(o, "incoming", FriendsJson::request),
                list(o, "outgoing", FriendsJson::request),
                party(o),
                list(o, "invites", i -> new Invite(num(i, "party"), str(i, "from"), str(i, "fromName"), str(i, "at"))));
    }

    private static Party party(JsonObject o) {
        if (!o.has("party") || !o.get("party").isJsonObject()) return null;
        JsonObject p = o.getAsJsonObject("party");
        return new Party(num(p, "id"), str(p, "leader"), nullable(p, "server"), nullable(p, "serverAt"),
                list(p, "members", m -> new Member(str(m, "uuid"), str(m, "name"), bool(m, "online"))),
                list(p, "invited", FriendsJson::request));
    }

    private static Request request(JsonObject r) {
        return new Request(str(r, "uuid"), str(r, "name"), str(r, "at"));
    }

    /** "5 min ago", "2 h ago", "3 d ago", or null if the time is unknown. */
    static String ago(String iso, long nowMillis) {
        if (iso == null || iso.isEmpty()) return null;
        long then;
        try {
            then = Instant.parse(iso).toEpochMilli();
        } catch (RuntimeException e) {
            return null;
        }
        long min = Math.max(0, (nowMillis - then) / 60_000);
        if (min < 1) return "just now";
        if (min < 60) return min + " min ago";
        if (min < 48 * 60) return (min / 60) + " h ago";
        return (min / (24 * 60)) + " d ago";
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

    private static String nullable(JsonObject o, String key) {
        String s = str(o, key);
        return s.isEmpty() ? null : s;
    }

    private static boolean bool(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsBoolean();
    }

    private static long num(JsonObject o, String key) {
        try {
            return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsLong() : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
