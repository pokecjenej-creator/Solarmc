package dev.rclient.media;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Base64;
import java.util.Locale;

/**
 * What the music player shows: the track the system media controls report (Spotify, a browser, ...), read from one
 * JSON line of smtc.ps1. Plain Java, unit-tested.
 *
 * @param positionMs where the track was when the line arrived, at {@code receivedAt} (System.currentTimeMillis)
 * @param art        the new cover as PNG bytes when the track changed (empty: no cover), or null when it didn't change
 */
public record MediaState(String app, String title, String artist, String album, boolean playing, long positionMs,
                         long durationMs, long receivedAt, byte[] art) {

    public static final MediaState NONE = new MediaState("", "", "", "", false, 0, 0, 0, null);

    /** Something is loaded in a player (playing or paused). */
    public boolean present() {
        return !title.isEmpty();
    }

    /** Where the track is at {@code now}: moves on while playing, never past the end. */
    public long positionAt(long now) {
        long p = positionMs + (playing ? Math.max(0, now - receivedAt) : 0);
        if (durationMs > 0) p = Math.min(p, durationMs);
        return Math.max(0, p);
    }

    /** 0..1 of the track played at {@code now} (0 when the player gives no length). */
    public float progressAt(long now) {
        return durationMs <= 0 ? 0f : Math.min(1f, (float) positionAt(now) / durationMs);
    }

    /** The player app's short name: "Spotify", "chrome", ... from its Windows app id. */
    public String appName() {
        String a = app;
        if (a.toLowerCase(Locale.ROOT).contains("spotify")) return "Spotify";
        int bang = a.lastIndexOf('!');
        if (bang >= 0) a = a.substring(0, bang);
        int slash = Math.max(a.lastIndexOf('\\'), a.lastIndexOf('/'));
        if (slash >= 0) a = a.substring(slash + 1);
        if (a.toLowerCase(Locale.ROOT).endsWith(".exe")) a = a.substring(0, a.length() - 4);
        int dot = a.lastIndexOf('.');
        if (dot >= 0 && dot < a.length() - 1 && a.contains("_")) a = a.substring(dot + 1); // Microsoft.ZuneMusic_8wekyb...
        int us = a.indexOf('_');
        if (us > 0) a = a.substring(0, us);
        return a;
    }

    /** "3:07", or "1:02:03" past an hour. */
    public static String time(long ms) {
        long s = Math.max(0, ms) / 1000;
        long h = s / 3600, m = s / 60 % 60, sec = s % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec) : String.format(Locale.ROOT, "%d:%02d", m, sec);
    }

    /**
     * One line of smtc.ps1. Null for a line that isn't a state (an error report, garbage); {@link #NONE} when nothing
     * plays. Never throws.
     */
    public static MediaState parse(String line, long now) {
        if (line == null || line.isBlank()) return null;
        try {
            JsonElement e = JsonParser.parseString(line.trim());
            if (!e.isJsonObject()) return null;
            JsonObject o = e.getAsJsonObject();
            if (o.has("error")) return null;
            String title = str(o, "title");
            if (title.isEmpty()) return NONE;
            byte[] art = null;
            if (o.has("art")) {
                String a = str(o, "art");
                art = a.isEmpty() ? new byte[0] : Base64.getDecoder().decode(a);
            }
            return new MediaState(str(o, "app"), title, str(o, "artist"), str(o, "album"),
                    o.has("playing") && o.get("playing").isJsonPrimitive() && o.get("playing").getAsBoolean(),
                    num(o, "position"), num(o, "duration"), now, art);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String str(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e == null || e.isJsonNull() || !e.isJsonPrimitive() ? "" : e.getAsString();
    }

    private static long num(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? Math.max(0, e.getAsLong()) : 0;
    }
}
