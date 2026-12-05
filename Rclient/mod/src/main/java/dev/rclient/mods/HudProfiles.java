package dev.rclient.mods;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A Solar HUD layout per server (config/solar-hud-profiles.json): where the widgets sit and which are on. Joining a
 * server switches to its layout; one you haven't played on starts as a copy of the layout you had, so nothing moves
 * until you change it there. Singleplayer, LAN and the menus use the "default" layout. Servers are grouped by their
 * domain, so mc.hypixel.net and hypixel.net share one.
 */
public final class HudProfiles {
    public static final String DEFAULT = "default";

    /** One layout: widget positions and on/off by mod id. */
    record Layout(Map<String, HudPosition> positions, Map<String, Boolean> enabled) {}

    private final Map<String, Layout> layouts = new HashMap<>();
    private String current = DEFAULT;

    /** The layout in use now ("default" or a server domain). */
    public String current() { return current; }

    /** The layout key of a server address: its domain without subdomains and port, an IP as it is, else default. */
    public static String key(String address) {
        if (address == null) return DEFAULT;
        String a = address.trim().toLowerCase(Locale.ROOT);
        if (a.isEmpty()) return DEFAULT;
        if (a.startsWith("[")) { // [IPv6]:port
            int end = a.indexOf(']');
            return end > 0 ? a.substring(0, end + 1) : a;
        }
        int colon = a.indexOf(':');
        if (colon >= 0 && a.indexOf(':', colon + 1) < 0) a = a.substring(0, colon); // host:port (not bare IPv6)
        if (a.endsWith(".")) a = a.substring(0, a.length() - 1);
        if (a.isEmpty() || a.equals("localhost")) return DEFAULT;
        if (a.matches("[0-9.]+") || a.contains(":")) return a;
        String[] parts = a.split("[.]");
        if (parts.length <= 2) return a;
        // keep three labels for two-part endings like play.server.co.uk -> server.co.uk
        String last2 = parts[parts.length - 2] + "." + parts[parts.length - 1];
        boolean shortSecond = parts[parts.length - 2].length() <= 3 && parts[parts.length - 1].length() == 2;
        return shortSecond ? parts[parts.length - 3] + "." + last2 : last2;
    }

    /**
     * Switches to the layout of key: the live layout is kept as the current one's, then key's is put live (a key with
     * no layout yet keeps the live one). Returns true when something live changed.
     */
    public boolean switchTo(String key, Map<String, HudPosition> live, List<? extends SolarMod> hudMods) {
        layouts.put(current, snapshot(live, hudMods));
        current = key;
        Layout l = layouts.get(key);
        if (l == null) {
            layouts.put(key, snapshot(live, hudMods));
            return false;
        }
        live.clear();
        live.putAll(l.positions());
        for (SolarMod m : hudMods) {
            Boolean on = l.enabled().get(m.id);
            if (on != null) m.setEnabled(on);
        }
        return true;
    }

    private static Layout snapshot(Map<String, HudPosition> live, List<? extends SolarMod> hudMods) {
        Map<String, Boolean> on = new HashMap<>();
        for (SolarMod m : hudMods) on.put(m.id, m.enabled());
        return new Layout(new HashMap<>(live), on);
    }

    public String toJson() {
        JsonObject root = new JsonObject(), all = new JsonObject();
        root.addProperty("current", current);
        for (var e : layouts.entrySet()) {
            JsonObject l = new JsonObject(), pos = new JsonObject(), on = new JsonObject();
            for (var p : e.getValue().positions().entrySet()) {
                HudPosition h = p.getValue();
                JsonObject o = new JsonObject();
                o.addProperty("anchor", h.anchor.name());
                o.addProperty("dx", h.dx);
                o.addProperty("dy", h.dy);
                o.addProperty("scale", h.scale);
                pos.add(p.getKey(), o);
            }
            for (var b : e.getValue().enabled().entrySet()) on.addProperty(b.getKey(), b.getValue());
            l.add("positions", pos);
            l.add("enabled", on);
            all.add(e.getKey(), l);
        }
        root.add("layouts", all);
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    public static HudProfiles parse(String json) {
        HudProfiles p = new HudProfiles();
        try {
            JsonElement e = JsonParser.parseString(json);
            if (e == null || !e.isJsonObject()) return p;
            JsonObject root = e.getAsJsonObject();
            if (Setting.isString(root.get("current"))) p.current = root.get("current").getAsString();
            JsonElement all = root.get("layouts");
            if (all == null || !all.isJsonObject()) return p;
            for (var en : all.getAsJsonObject().entrySet()) {
                if (!en.getValue().isJsonObject()) continue;
                JsonObject l = en.getValue().getAsJsonObject();
                Map<String, HudPosition> pos = new HashMap<>();
                Map<String, Boolean> on = new HashMap<>();
                if (l.get("positions") instanceof JsonObject po) {
                    for (var pe : po.entrySet()) {
                        if (!(pe.getValue() instanceof JsonObject h)) continue;
                        HudPosition hp = position(h);
                        if (hp != null) pos.put(pe.getKey(), hp);
                    }
                }
                if (l.get("enabled") instanceof JsonObject eo) {
                    for (var b : eo.entrySet()) {
                        if (b.getValue().isJsonPrimitive() && b.getValue().getAsJsonPrimitive().isBoolean()) on.put(b.getKey(), b.getValue().getAsBoolean());
                    }
                }
                p.layouts.put(en.getKey(), new Layout(pos, on));
            }
        } catch (RuntimeException ignored) {
            // broken file: no layouts
        }
        return p;
    }

    private static HudPosition position(JsonObject h) {
        if (!Setting.isString(h.get("anchor")) || !Setting.isNumber(h.get("dx")) || !Setting.isNumber(h.get("dy"))) return null;
        try {
            float scale = Setting.isNumber(h.get("scale")) ? h.get("scale").getAsFloat() : 1f;
            return new HudPosition(HudPosition.Anchor.valueOf(h.get("anchor").getAsString()), h.get("dx").getAsInt(), h.get("dy").getAsInt(), scale);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
