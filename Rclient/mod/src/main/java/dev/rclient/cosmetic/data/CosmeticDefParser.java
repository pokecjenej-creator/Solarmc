package dev.rclient.cosmetic.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Reads {@link CosmeticDef}s from JSON. A bad file is reported and skipped; the others still load. */
public final class CosmeticDefParser {
    private CosmeticDefParser() {}

    private static final Map<String, Integer> ANIM_ARGS = Map.of(
            "spin", 2, "bob", 2, "flap", 4, "sway", 2, "pulse", 3, "orbit", 4, "follow", 1);

    /** Parses one model; throws IllegalArgumentException with a readable reason if it is malformed. */
    public static CosmeticDef parse(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            String id = str(o, "id");
            String slot = str(o, "slot");
            CosmeticDef.Attach attach;
            try {
                attach = CosmeticDef.Attach.valueOf(str(o, "attach").toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(id + ": unknown attach " + str(o, "attach"));
            }
            List<CosmeticDef.PartDef> parts = new ArrayList<>();
            Set<String> names = new HashSet<>();
            for (JsonElement el : arr(o, "parts")) {
                JsonObject p = el.getAsJsonObject();
                String name = str(p, "name");
                String parent = p.has("parent") ? p.get("parent").getAsString() : null;
                if (parent != null && !names.contains(parent))
                    throw new IllegalArgumentException(id + ": part " + name + " has unknown or later parent " + parent);
                if (!names.add(name)) throw new IllegalArgumentException(id + ": duplicate part " + name);
                int swatch = p.has("swatch") ? p.get("swatch").getAsInt() : 0;
                if (swatch < 0 || swatch > 7) throw new IllegalArgumentException(id + ": swatch must be 0-7");
                parts.add(new CosmeticDef.PartDef(name, parent, vec(p, "origin", true), vec(p, "size", true),
                        vec(p, "pivot", false), vec(p, "rot", false), swatch,
                        p.has("glow") && p.get("glow").getAsBoolean(),
                        p.has("inflate") ? p.get("inflate").getAsFloat() : 0f));
            }
            if (parts.isEmpty()) throw new IllegalArgumentException(id + ": no parts");
            List<CosmeticDef.Anim> anims = new ArrayList<>();
            if (o.has("anims")) {
                for (JsonElement el : arr(o, "anims")) {
                    JsonObject a = el.getAsJsonObject();
                    String type = str(a, "type");
                    Integer n = ANIM_ARGS.get(type);
                    if (n == null) throw new IllegalArgumentException(id + ": unknown animation " + type);
                    String part = a.has("part") ? a.get("part").getAsString() : null;
                    if (part != null && !names.contains(part))
                        throw new IllegalArgumentException(id + ": animation on unknown part " + part);
                    float[] args = floats(arr(a, "args"));
                    if (args.length != n) throw new IllegalArgumentException(id + ": " + type + " takes " + n + " args");
                    anims.add(new CosmeticDef.Anim(type, part, args));
                }
            }
            return new CosmeticDef(id, slot, attach, List.copyOf(parts), List.copyOf(anims));
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("malformed cosmetic: " + e.getMessage(), e);
        }
    }

    /** Parses every file (name -> JSON); bad ones go to onError as "file: reason" and are left out. */
    public static Map<String, CosmeticDef> loadAll(Map<String, String> files, Consumer<String> onError) {
        Map<String, CosmeticDef> out = new HashMap<>();
        for (Map.Entry<String, String> f : files.entrySet()) {
            try {
                CosmeticDef d = parse(f.getValue());
                out.put(d.id(), d);
            } catch (IllegalArgumentException e) {
                onError.accept(f.getKey() + ": " + e.getMessage());
            }
        }
        return out;
    }

    private static String str(JsonObject o, String key) {
        if (!o.has(key)) throw new IllegalArgumentException("missing " + key);
        return o.get(key).getAsString();
    }

    private static JsonArray arr(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonArray()) throw new IllegalArgumentException("missing list " + key);
        return o.getAsJsonArray(key);
    }

    private static float[] vec(JsonObject o, String key, boolean required) {
        if (!o.has(key)) {
            if (required) throw new IllegalArgumentException("missing " + key);
            return new float[3];
        }
        float[] v = floats(o.getAsJsonArray(key));
        if (v.length != 3) throw new IllegalArgumentException(key + " needs 3 numbers");
        return v;
    }

    private static float[] floats(JsonArray a) {
        float[] v = new float[a.size()];
        for (int i = 0; i < v.length; i++) v[i] = a.get(i).getAsFloat();
        return v;
    }
}
