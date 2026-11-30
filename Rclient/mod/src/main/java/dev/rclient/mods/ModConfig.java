package dev.rclient.mods;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.List;
import java.util.Map;

/**
 * solar-mods.json: {"global":{...}, "mods":{"id":{"enabled":true, "settings":{...}, "hud":{anchor,dx,dy,scale}}}}.
 * Reading never throws; anything missing, unknown or of the wrong type keeps its default.
 */
public final class ModConfig {
    private ModConfig() {}

    public static String write(List<? extends SolarMod> mods, Map<String, HudPosition> positions, JsonObject global) {
        JsonObject root = new JsonObject(), all = new JsonObject();
        root.add("global", global == null ? new JsonObject() : global.deepCopy());
        for (SolarMod m : mods) {
            JsonObject o = new JsonObject(), s = new JsonObject();
            o.addProperty("enabled", m.enabled());
            for (Setting<?> st : m.settings()) s.add(st.id(), st.toJson());
            o.add("settings", s);
            HudPosition p = positions.get(m.id);
            if (p != null) {
                JsonObject h = new JsonObject();
                h.addProperty("anchor", p.anchor.name());
                h.addProperty("dx", p.dx);
                h.addProperty("dy", p.dy);
                h.addProperty("scale", p.scale);
                o.add("hud", h);
            }
            all.add(m.id, o);
        }
        root.add("mods", all);
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    public static void read(String json, List<? extends SolarMod> mods, Map<String, HudPosition> positions, JsonObject global) {
        JsonObject root;
        try {
            JsonElement e = JsonParser.parseString(json);
            if (e == null || !e.isJsonObject()) return;
            root = e.getAsJsonObject();
        } catch (RuntimeException ex) {
            return;
        }
        JsonObject g = obj(root, "global");
        if (g != null && global != null) for (var en : g.entrySet()) global.add(en.getKey(), en.getValue());
        JsonObject all = obj(root, "mods");
        if (all == null) return;
        for (SolarMod m : mods) {
            JsonObject o = obj(all, m.id);
            if (o == null) continue;
            JsonElement en = o.get("enabled");
            if (en != null && en.isJsonPrimitive() && en.getAsJsonPrimitive().isBoolean()) m.setEnabled(en.getAsBoolean());
            JsonObject s = obj(o, "settings");
            if (s != null) for (Setting<?> st : m.settings()) st.fromJson(s.get(st.id()));
            HudPosition p = position(obj(o, "hud"));
            if (p != null) positions.put(m.id, p);
        }
    }

    private static HudPosition position(JsonObject h) {
        if (h == null || !Setting.isString(h.get("anchor"))) return null;
        if (!Setting.isNumber(h.get("dx")) || !Setting.isNumber(h.get("dy"))) return null;
        HudPosition.Anchor a;
        try {
            a = HudPosition.Anchor.valueOf(h.get("anchor").getAsString());
        } catch (IllegalArgumentException ex) {
            return null;
        }
        float scale = Setting.isNumber(h.get("scale")) ? h.get("scale").getAsFloat() : 1f;
        return new HudPosition(a, h.get("dx").getAsInt(), h.get("dy").getAsInt(), scale);
    }

    private static JsonObject obj(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }
}
