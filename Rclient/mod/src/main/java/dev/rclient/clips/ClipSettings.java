package dev.rclient.clips;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Clip settings, saved in config/rclient-clips.json. Recording is off until the player turns it on. */
public final class ClipSettings {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final String[] QUALITIES = {"720p30", "1080p30", "1080p60"};
    public static final int[] LENGTHS = {15, 30, 60};

    public boolean enabled = false;
    public String quality = "720p30";
    public int lengthSeconds = 30;
    /** "auto", or an ffmpeg encoder name. */
    public String encoder = "auto";

    private transient Path file;

    /** Output height (the width follows the window's aspect ratio). */
    public int height() {
        return quality.startsWith("1080") ? 1080 : 720;
    }

    public int fps() {
        return quality.endsWith("60") ? 60 : 30;
    }

    /** H.264 bitrate in Mbit/s for the current quality. */
    public int bitrateMbps() {
        return switch (quality) {
            case "1080p60" -> 16;
            case "1080p30" -> 10;
            default -> 6;
        };
    }

    public int length() {
        for (int l : LENGTHS) if (l == lengthSeconds) return l;
        return 30;
    }

    public static ClipSettings load(Path file) {
        ClipSettings s = null;
        try {
            if (Files.isRegularFile(file)) s = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), ClipSettings.class);
        } catch (Exception ignored) {
            // broken file: defaults
        }
        if (s == null) s = new ClipSettings();
        boolean known = false;
        for (String q : QUALITIES) known |= q.equals(s.quality);
        if (!known) s.quality = "720p30";
        if (s.encoder == null || s.encoder.isBlank()) s.encoder = "auto";
        s.lengthSeconds = s.length();
        s.file = file;
        return s;
    }

    public void save() {
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // read-only config: keep the settings for this session
        }
    }
}
