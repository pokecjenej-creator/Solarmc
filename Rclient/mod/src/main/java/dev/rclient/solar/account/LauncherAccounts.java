package dev.rclient.solar.account;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Reads the Solar launcher's saved accounts (its auth.json) for the in-game account switcher. Read-only: this class
 * never writes the file, and token fields are never logged or shown.
 */
public final class LauncherAccounts {
    private LauncherAccounts() {}

    /** One launcher account. kind is the launcher's value: "microsoft" or "offline". */
    public record Account(UUID id, String username, String accessToken, String refreshToken, Instant expires,
                          String kind, boolean signedOut, boolean demo) {
        public boolean switchable() {
            return notSwitchableReason() == null;
        }

        /** Why this account can't be switched to, or null if it can. */
        public String notSwitchableReason() {
            if (!"microsoft".equals(kind)) return "Offline account";
            if (signedOut) return "Signed out in the launcher";
            if (demo) return "Demo account";
            return null;
        }

        @Override
        public String toString() { // keep tokens out of logs
            return "Account[" + username + ", " + id + ", " + kind + "]";
        }
    }

    /** Accounts sorted by username (case-insensitive); empty if the file is missing or unreadable. */
    public static List<Account> load(Path authJson) {
        List<Account> out = new ArrayList<>();
        try {
            if (!Files.isRegularFile(authJson)) return out;
            JsonObject root = JsonParser.parseString(Files.readString(authJson)).getAsJsonObject();
            if (!root.has("users") || !root.get("users").isJsonObject()) return out;
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("users").entrySet()) {
                try {
                    JsonObject o = e.getValue().getAsJsonObject();
                    out.add(new Account(UUID.fromString(str(o, "id")), str(o, "username"), str(o, "access_token"),
                            str(o, "refresh_token"), instant(str(o, "expires")),
                            o.has("kind") ? str(o, "kind") : "microsoft", bool(o, "signed_out"), bool(o, "demo")));
                } catch (RuntimeException skip) {
                    // a broken entry doesn't hide the others
                }
            }
        } catch (IOException | RuntimeException e) {
            return new ArrayList<>();
        }
        out.sort(Comparator.comparing(a -> a.username().toLowerCase()));
        return out;
    }

    /**
     * The launcher's auth.json: -Dsolar.launcherDir (passed by the launcher) first, then the default Solar launcher
     * folder, then any app-data folder holding an auth.json with "users" next to a settings.json.
     */
    public static Optional<Path> locate() {
        return locate(System.getProperty("solar.launcherDir"), appDataDirs());
    }

    /** {@link #locate()} with the launcher dir and app-data folders given (for tests). */
    static Optional<Path> locate(String dir, List<Path> bases) {
        if (dir != null && !dir.isBlank()) {
            Path p = Path.of(dir, "auth.json");
            if (Files.isRegularFile(p)) return Optional.of(p);
        }
        for (Path base : bases) {
            for (Path p : List.of(base.resolve("LilReaper6").resolve("Rclient").resolve("auth.json"),
                    base.resolve("com.solara.v3").resolve("auth.json"))) {
                if (Files.isRegularFile(p)) return Optional.of(p);
            }
        }
        for (Path base : bases) {
            if (!Files.isDirectory(base)) continue;
            try (DirectoryStream<Path> dirs = Files.newDirectoryStream(base, Files::isDirectory)) {
                for (Path d : dirs) {
                    Path p = d.resolve("auth.json");
                    if (Files.isRegularFile(p) && Files.isRegularFile(d.resolve("settings.json")) && hasUsers(p)) return Optional.of(p);
                }
            } catch (IOException | RuntimeException ignored) {
                // keep looking
            }
        }
        return Optional.empty();
    }

    private static List<Path> appDataDirs() {
        List<Path> dirs = new ArrayList<>();
        String appData = System.getenv("APPDATA");
        if (appData != null) dirs.add(Path.of(appData));
        String xdg = System.getenv("XDG_CONFIG_HOME");
        if (xdg != null) dirs.add(Path.of(xdg));
        dirs.add(Path.of(System.getProperty("user.home"), ".config"));
        dirs.add(Path.of(System.getProperty("user.home"), "Library", "Application Support"));
        return dirs;
    }

    private static boolean hasUsers(Path p) {
        try {
            JsonObject root = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
            return root.has("users") && root.get("users").isJsonObject();
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static Instant instant(String s) {
        try {
            return Instant.parse(s);
        } catch (RuntimeException e) {
            return OffsetDateTime.parse(s).toInstant();
        }
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }

    private static boolean bool(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsBoolean();
    }
}
