package dev.rclient.emote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reads {@link EmoteDef}s; throws IllegalArgumentException with a reason for a malformed file. */
public final class EmoteParser {
    private EmoteParser() {}

    public static EmoteDef parse(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            String id = o.get("id").getAsString();
            float length = o.get("length").getAsFloat();
            if (!(length > 0)) throw new IllegalArgumentException(id + ": length must be above 0");
            boolean loop = o.has("loop") && o.get("loop").getAsBoolean();
            Map<String, List<EmoteDef.Key>> tracks = new HashMap<>();
            for (Map.Entry<String, JsonElement> tr : o.getAsJsonObject("tracks").entrySet()) {
                if (!EmoteDef.BONES.contains(tr.getKey())) throw new IllegalArgumentException(id + ": unknown bone " + tr.getKey());
                List<EmoteDef.Key> keys = new ArrayList<>();
                float last = -1;
                for (JsonElement el : tr.getValue().getAsJsonArray()) {
                    JsonObject k = el.getAsJsonObject();
                    float t = k.get("t").getAsFloat();
                    if (t < 0 || t > length || t <= last) throw new IllegalArgumentException(id + ": keys of " + tr.getKey() + " out of order");
                    last = t;
                    keys.add(new EmoteDef.Key(t, vec(k, "rot"), vec(k, "offset")));
                }
                if (keys.isEmpty()) throw new IllegalArgumentException(id + ": empty track " + tr.getKey());
                tracks.put(tr.getKey(), List.copyOf(keys));
            }
            return new EmoteDef(id, length, loop, Map.copyOf(tracks));
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("malformed emote: " + e.getMessage(), e);
        }
    }

    private static float[] vec(JsonObject k, String key) {
        if (!k.has(key)) return new float[3];
        JsonArray a = k.getAsJsonArray(key);
        if (a.size() != 3) throw new IllegalArgumentException(key + " needs 3 numbers");
        return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }
}
