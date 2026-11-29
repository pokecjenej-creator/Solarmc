package dev.rclient.mods;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Locale;

/** One option of a Solar mod. A JSON value of the wrong type is ignored and the current value kept. */
public abstract class Setting<T> {
    private final String id, label;
    private final T def;
    protected T value;

    protected Setting(String id, String label, T def) {
        this.id = id;
        this.label = label;
        this.def = def;
        this.value = def;
    }

    public String id() { return id; }
    public String label() { return label; }
    public T get() { return value; }
    public T def() { return def; }
    public void set(T v) { if (v != null) value = v; }
    public void reset() { value = def; }
    public abstract JsonElement toJson();
    /** Never throws: a value of the wrong type is ignored. */
    public abstract void fromJson(JsonElement e);

    static boolean isNumber(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber();
    }

    static boolean isString(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString();
    }

    public static final class Bool extends Setting<Boolean> {
        public Bool(String id, String label, boolean def) { super(id, label, def); }
        public void toggle() { value = !value; }
        @Override public JsonElement toJson() { return new JsonPrimitive(value); }
        @Override public void fromJson(JsonElement e) {
            if (e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean()) value = e.getAsBoolean();
        }
    }

    public static final class Int extends Setting<Integer> {
        public final int min, max;
        public Int(String id, String label, int def, int min, int max) { super(id, label, def); this.min = min; this.max = max; }
        @Override public void set(Integer v) { if (v != null) value = Math.max(min, Math.min(max, v)); }
        @Override public JsonElement toJson() { return new JsonPrimitive(value); }
        @Override public void fromJson(JsonElement e) { if (isNumber(e)) set((int) Math.round(e.getAsDouble())); }
    }

    public static final class Float extends Setting<java.lang.Float> {
        public final float min, max;
        public Float(String id, String label, float def, float min, float max) { super(id, label, def); this.min = min; this.max = max; }
        @Override public void set(java.lang.Float v) { if (v != null && !v.isNaN()) value = Math.max(min, Math.min(max, v)); }
        @Override public JsonElement toJson() { return new JsonPrimitive(value); }
        @Override public void fromJson(JsonElement e) { if (isNumber(e)) set(e.getAsFloat()); }
    }

    /** ARGB colour, stored as "#AARRGGBB". */
    public static final class Color extends Setting<Integer> {
        public Color(String id, String label, int defArgb) { super(id, label, defArgb); }
        @Override public JsonElement toJson() { return new JsonPrimitive(hex(value)); }
        @Override public void fromJson(JsonElement e) {
            if (!isString(e)) return;
            Integer c = parse(e.getAsString());
            if (c != null) value = c;
        }
        public static String hex(int argb) { return String.format(Locale.ROOT, "#%08X", argb); }
        /** "#AARRGGBB" or "#RRGGBB" (opaque); null if it isn't a colour. */
        public static Integer parse(String s) {
            if (s == null) return null;
            String h = s.trim();
            if (h.startsWith("#")) h = h.substring(1);
            if (h.length() != 6 && h.length() != 8) return null;
            try {
                long v = Long.parseLong(h, 16);
                return (int) (h.length() == 6 ? v | 0xFF000000L : v);
            } catch (NumberFormatException ex) {
                return null;
            }
        }
    }

    public static final class Choice<E extends Enum<E>> extends Setting<E> {
        private final Class<E> type;
        public Choice(String id, String label, E def) { super(id, label, def); this.type = def.getDeclaringClass(); }
        public E[] values() { return type.getEnumConstants(); }
        public void next() { E[] all = values(); value = all[(value.ordinal() + 1) % all.length]; }
        @Override public JsonElement toJson() { return new JsonPrimitive(value.name()); }
        @Override public void fromJson(JsonElement e) {
            if (!isString(e)) return;
            for (E c : values()) if (c.name().equals(e.getAsString())) { value = c; return; }
        }
    }
}
