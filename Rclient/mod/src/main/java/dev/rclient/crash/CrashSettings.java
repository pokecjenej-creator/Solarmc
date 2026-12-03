package dev.rclient.crash;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * config/solar-crash-reports.json: mode "ask" (default), "always" (send without asking) or "never" (don't ask),
 * and lastSeen, the newest crash report name already offered. Nothing is ever sent in "ask" mode without a click.
 */
public final class CrashSettings {
    public static final String ASK = "ask", ALWAYS = "always", NEVER = "never";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public String mode = ASK;
    public String lastSeen;

    private transient Path file;
    /** True when the file didn't exist yet (first start with this feature). */
    public transient boolean firstRun;

    public static CrashSettings parse(String json) {
        CrashSettings s = null;
        try {
            s = GSON.fromJson(json, CrashSettings.class);
        } catch (RuntimeException ignored) {
            // broken file: defaults
        }
        if (s == null) s = new CrashSettings();
        if (!ALWAYS.equals(s.mode) && !NEVER.equals(s.mode)) s.mode = ASK;
        if (s.lastSeen != null && !CrashReports.isReportName(s.lastSeen)) s.lastSeen = null;
        return s;
    }

    public static CrashSettings load(Path file) {
        CrashSettings s;
        boolean exists = Files.isRegularFile(file);
        try {
            s = exists ? parse(Files.readString(file, StandardCharsets.UTF_8)) : new CrashSettings();
        } catch (IOException e) {
            s = new CrashSettings();
        }
        s.file = file;
        s.firstRun = !exists;
        return s;
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    public void save() {
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, toJson(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // read-only config: we may ask again next start
        }
    }
}
