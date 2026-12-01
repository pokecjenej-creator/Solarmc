package dev.rclient.waypoint;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rclient.mods.Setting;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Waypoint files (config/solar/waypoints/&lt;world&gt;.json): {"version":1,"waypoints":[{name,x,y,z,dimension,color,visible}]}.
 * Plain Java (no Minecraft classes) so it is unit-tested. Reading never throws: a broken entry is skipped.
 */
public final class WaypointStore {
    public static final int MAX_WAYPOINTS = 500;
    /** Colours a new waypoint cycles through, and the presets in the waypoints screen. */
    public static final int[] COLORS = {0xFFFFC400, 0xFFFF5555, 0xFF55FF55, 0xFF55FFFF, 0xFF5599FF, 0xFFFF77DD, 0xFFFFFFFF, 0xFFFF9933};
    private static final int MAX_COORD = 30_000_000;

    private WaypointStore() {}

    public static String write(List<Waypoint> list) {
        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        JsonArray arr = new JsonArray();
        for (Waypoint w : list) {
            JsonObject o = new JsonObject();
            o.addProperty("name", w.name());
            o.addProperty("x", w.x);
            o.addProperty("y", w.y);
            o.addProperty("z", w.z);
            o.addProperty("dimension", w.dimension);
            o.addProperty("color", Setting.Color.hex(w.color()));
            o.addProperty("visible", w.visible());
            arr.add(o);
        }
        root.add("waypoints", arr);
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    public static List<Waypoint> read(String json) {
        List<Waypoint> out = new ArrayList<>();
        if (json == null) return out;
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (RuntimeException e) {
            return out;
        }
        if (root == null || !root.isJsonObject()) return out;
        JsonElement arr = root.getAsJsonObject().get("waypoints");
        if (arr == null || !arr.isJsonArray()) return out;
        for (JsonElement e : arr.getAsJsonArray()) {
            if (out.size() >= MAX_WAYPOINTS) break;
            Waypoint w = entry(e);
            if (w != null) out.add(w);
        }
        return out;
    }

    private static Waypoint entry(JsonElement e) {
        if (e == null || !e.isJsonObject()) return null;
        JsonObject o = e.getAsJsonObject();
        Integer x = coord(o.get("x")), y = coord(o.get("y")), z = coord(o.get("z"));
        if (x == null || y == null || z == null) return null;
        String name = str(o.get("name"));
        String dim = str(o.get("dimension"));
        if (dim != null && !validDimension(dim)) return null;
        Integer color = str(o.get("color")) == null ? null : Setting.Color.parse(str(o.get("color")));
        JsonElement v = o.get("visible");
        boolean visible = v == null || !v.isJsonPrimitive() || !v.getAsJsonPrimitive().isBoolean() || v.getAsBoolean();
        return new Waypoint(name, x, y, z, dim, color == null ? COLORS[0] : color, visible);
    }

    private static Integer coord(JsonElement e) {
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) return null;
        double d = e.getAsDouble();
        if (Double.isNaN(d) || Math.abs(d) > MAX_COORD) return null;
        return (int) Math.floor(d);
    }

    private static String str(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : null;
    }

    /** "namespace:path" with the characters Minecraft allows in ids. */
    static boolean validDimension(String d) {
        return d.length() <= 128 && d.matches("[a-z0-9_.-]+:[a-z0-9_./-]+");
    }

    /**
     * File name (without folder) for a world: "server_&lt;address&gt;.json" or "sp_&lt;world folder&gt;.json". Anything but
     * letters, digits, '.', '-' and '_' becomes '_' (so "play.example.net:25565" -> "server_play.example.net_25565.json").
     */
    public static String fileName(boolean singleplayer, String id) {
        String s = id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) b.append((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '.' || c == '-' || c == '_' ? c : '_');
        String clean = b.toString().replaceAll("^\\.+", "");
        if (clean.length() > 80) clean = clean.substring(0, 80);
        if (clean.isEmpty()) clean = "unknown";
        return (singleplayer ? "sp_" : "server_") + clean + ".json";
    }

    /** Default name for a new waypoint: "Waypoint 1", "Waypoint 2", ... (first number not in use). */
    public static String nextName(List<Waypoint> list) {
        for (int i = 1; ; i++) {
            String n = "Waypoint " + i;
            if (list.stream().noneMatch(w -> w.name().equalsIgnoreCase(n))) return n;
        }
    }

    /** Colour for the next new waypoint (cycles through {@link #COLORS}). */
    public static int nextColor(List<Waypoint> list) {
        return COLORS[list.size() % COLORS.length];
    }
}
