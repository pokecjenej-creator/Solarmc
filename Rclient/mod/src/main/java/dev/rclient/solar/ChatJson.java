package dev.rclient.solar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Solar Chat replies (chat_* actions and the "chat" part of friends_sync) and channel-id helpers (plain Java, no
 * Minecraft classes). Missing or null fields become empty values, never exceptions.
 * Channel ids: "dm:&lt;uuidA&gt;:&lt;uuidB&gt;" (32-hex uuids, sorted), "party:&lt;id&gt;", "club:&lt;id&gt;".
 */
public final class ChatJson {
    private ChatJson() {}

    public static final int MAX_BODY = 256;

    /** mine: sent by the caller (history only). */
    public record Message(long id, String channel, String sender, String name, String body, String at, boolean mine) {}

    /** kind: dm, party or club; with: the friend's uuid for a DM, else null; last: newest message or null. */
    public record Channel(String channel, String kind, String title, String with, int unread, Message last) {
        public boolean isDm() {
            return "dm".equals(kind);
        }
    }

    /** messages: oldest first; more: older messages exist (ask with before = messages[0].id). */
    public record History(String channel, boolean more, List<Message> messages) {
        public long newestId() {
            return messages.isEmpty() ? 0 : messages.get(messages.size() - 1).id();
        }
    }

    /** unread: total over all your channels; recent: newest unread DMs from others, newest first. */
    public record Summary(int unread, List<Message> recent) {
        public long newestId() {
            long max = 0;
            for (Message m : recent) max = Math.max(max, m.id());
            return max;
        }
    }

    public static final Summary NO_SUMMARY = new Summary(0, List.of());

    // ---- channel ids ----

    /** A uuid as the server stores it: 32 lower-case hex digits without dashes, or "" if it isn't one. */
    public static String normalizeUuid(String uuid) {
        if (uuid == null) return "";
        String s = uuid.replace("-", "").toLowerCase(Locale.ROOT);
        return s.matches("[0-9a-f]{32}") ? s : "";
    }

    /** The DM channel between two players (order doesn't matter), or null if a uuid is malformed or both are the same. */
    public static String dmChannel(String x, String y) {
        String a = normalizeUuid(x), b = normalizeUuid(y);
        if (a.isEmpty() || b.isEmpty() || a.equals(b)) return null;
        return a.compareTo(b) < 0 ? "dm:" + a + ":" + b : "dm:" + b + ":" + a;
    }

    public static String partyChannel(long id) {
        return "party:" + id;
    }

    public static String clubChannel(long id) {
        return "club:" + id;
    }

    public static boolean isDm(String channel) {
        return channel != null && channel.startsWith("dm:");
    }

    /** The other player of a DM channel, or null when it isn't a DM you're in. */
    public static String dmPartner(String channel, String me) {
        if (!isDm(channel)) return null;
        String[] p = channel.split(":");
        if (p.length != 3) return null;
        String m = normalizeUuid(me);
        if (p[1].equals(m)) return p[2];
        if (p[2].equals(m)) return p[1];
        return null;
    }

    // ---- parsing ----

    public static List<Channel> parseChannels(String body) {
        return list(JsonParser.parseString(body).getAsJsonObject(), "channels", c -> new Channel(
                str(c, "channel"), str(c, "kind"), str(c, "title"), nullable(c, "with"), (int) num(c, "unread"),
                c.has("last") && c.get("last").isJsonObject() ? message(c.getAsJsonObject("last"), str(c, "channel")) : null));
    }

    public static History parseHistory(String body) {
        JsonObject o = JsonParser.parseString(body).getAsJsonObject();
        String channel = str(o, "channel");
        return new History(channel, bool(o, "more"), list(o, "messages", m -> message(m, channel)));
    }

    /** A chat_unread / chat_read reply. */
    public static Summary parseSummary(String body) {
        return summary(JsonParser.parseString(body).getAsJsonObject());
    }

    /** The "chat" part of a friends_sync reply; null when it's missing (older server, or the chat query failed). */
    public static Summary summaryOfSync(String body) {
        try {
            JsonObject o = JsonParser.parseString(body).getAsJsonObject();
            return o.has("chat") && o.get("chat").isJsonObject() ? summary(o.getAsJsonObject("chat")) : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Summary summary(JsonObject o) {
        return new Summary((int) num(o, "unread"), list(o, "recent", m -> message(m, str(m, "channel"))));
    }

    private static Message message(JsonObject m, String channel) {
        String ch = str(m, "channel");
        return new Message(num(m, "id"), ch.isEmpty() ? channel : ch, str(m, "sender"), str(m, "name"),
                str(m, "body"), str(m, "at"), bool(m, "mine"));
    }

    /** DMs to toast: those newer than seenId, oldest first, at most max (the newest ones). */
    public static List<Message> newDms(Summary s, long seenId, int max) {
        List<Message> out = new ArrayList<>();
        for (Message m : s.recent()) if (m.id() > seenId && isDm(m.channel())) out.add(m);
        out.sort((x, y) -> Long.compare(x.id(), y.id()));
        return out.size() > max ? List.copyOf(out.subList(out.size() - max, out.size())) : List.copyOf(out);
    }

    /** "14:05" for today, "Nov 28 14:05" for older messages, "" if unknown; in the given time zone. */
    public static String time(String iso, long nowMillis, ZoneId zone) {
        if (iso == null || iso.isEmpty()) return "";
        ZonedDateTime t;
        try {
            t = Instant.parse(iso).atZone(zone);
        } catch (RuntimeException e) {
            return "";
        }
        LocalDate today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate();
        String hm = t.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT));
        if (t.toLocalDate().equals(today)) return hm;
        return t.format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)) + " " + hm;
    }

    /** Text as the server will store it (to show the length limit before sending): no formatting codes or control characters. */
    public static String clean(String raw) {
        if (raw == null) return "";
        return raw.replaceAll("[\\r\\n\\t]+", " ")
                .replaceAll("\u00a7.", "")
                .replaceAll("[\\u0000-\\u001f\\u007f-\\u009f\\u200b-\\u200f\\u202a-\\u202e\\u2066-\\u2069\\ufeff\u00a7]", "")
                .trim();
    }

    private static <T> List<T> list(JsonObject o, String key, Function<JsonObject, T> map) {
        List<T> out = new ArrayList<>();
        JsonArray a = o.has(key) && o.get(key).isJsonArray() ? o.getAsJsonArray(key) : new JsonArray();
        for (JsonElement e : a) if (e.isJsonObject()) out.add(map.apply(e.getAsJsonObject()));
        return List.copyOf(out);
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
