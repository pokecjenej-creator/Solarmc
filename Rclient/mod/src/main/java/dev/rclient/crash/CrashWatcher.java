package dev.rclient.crash;

import com.google.gson.JsonObject;
import dev.rclient.RClient;
import dev.rclient.compat.Toasts;
import dev.rclient.gui.solar.CrashReportScreen;
import dev.rclient.gui.solar.SolarTitleScreen;
import dev.rclient.solar.SolarApi;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/**
 * Opt-in crash reports. At start it looks for a crash report newer than the one seen last time; if there is one,
 * the first time the title screen shows it asks the player (CrashReportScreen). "Always send" sends it in the
 * background instead, "never ask" only remembers it. Nothing is sent unless the player chose to.
 */
public final class CrashWatcher {
    private CrashWatcher() {}

    private static CrashSettings settings;
    private static volatile Path pending;
    private static volatile boolean autoSend;
    private static boolean asked;

    private static Path reportsDir() {
        return FabricLoader.getInstance().getGameDir().resolve("crash-reports");
    }

    public static CrashSettings settings() {
        return settings;
    }

    /** Called once from the mod initializer; the folder scan runs off the main thread. */
    public static void init() {
        settings = CrashSettings.load(FabricLoader.getInstance().getConfigDir().resolve("solar-crash-reports.json"));
        CompletableFuture.runAsync(CrashWatcher::scan).exceptionally(e -> {
            RClient.LOG.debug("Crash report check failed: {}", e.toString());
            return null;
        });
    }

    private static void scan() {
        Path dir = reportsDir();
        List<String> names = new ArrayList<>();
        if (Files.isDirectory(dir)) {
            try (Stream<Path> s = Files.list(dir)) {
                s.forEach(p -> names.add(p.getFileName().toString()));
            } catch (IOException ignored) {
                return;
            }
        }
        String newest = CrashReports.newest(names);
        if (newest == null) {
            if (settings.firstRun) settings.save();
            return;
        }
        Path file = dir.resolve(newest);
        long modified;
        try {
            modified = Files.getLastModifiedTime(file).toMillis();
        } catch (IOException e) {
            return;
        }
        boolean isNew = CrashReports.isNew(settings.lastSeen, settings.firstRun, newest, modified, System.currentTimeMillis());
        if (!isNew || CrashSettings.NEVER.equals(settings.mode)) {
            markSeen(newest);
            return;
        }
        autoSend = CrashSettings.ALWAYS.equals(settings.mode);
        pending = file;
    }

    private static synchronized void markSeen(String name) {
        settings.lastSeen = name;
        settings.firstRun = false;
        settings.save();
    }

    /** Once the title screen shows: asks about a new crash report (or sends it if the player chose "always"). */
    public static void tick(Minecraft mc) {
        Path p = pending;
        if (p == null || asked) return;
        if (!(mc.screen instanceof TitleScreen) && !(mc.screen instanceof SolarTitleScreen)) return;
        asked = true;
        pending = null;
        if (autoSend) {
            markSeen(p.getFileName().toString());
            send(p);
            return;
        }
        mc.setScreen(new CrashReportScreen(mc.screen, p));
    }

    /** The player's answer. remember: "always send" (send=true) or "never ask" (send=false). */
    public static void answer(Path report, boolean send, boolean remember) {
        settings.mode = remember ? (send ? CrashSettings.ALWAYS : CrashSettings.NEVER) : CrashSettings.ASK;
        markSeen(report.getFileName().toString());
        if (send) send(report);
    }

    /** Reads, cleans and sends the report; tells the player how it went with a toast. */
    public static void send(Path report) {
        Minecraft mc = Minecraft.getInstance();
        String name = mc.getUser().getName();
        UUID id = mc.getUser().getProfileId();
        String token = mc.getUser().getAccessToken();
        CompletableFuture.supplyAsync(() -> {
            try {
                return body(Files.readString(report, StandardCharsets.UTF_8), name, id == null ? null : id.toString());
            } catch (IOException e) {
                try {
                    return body(new String(Files.readAllBytes(report), StandardCharsets.ISO_8859_1), name, id == null ? null : id.toString());
                } catch (IOException e2) {
                    throw new SolarApi.Error("Couldn't read the crash report.");
                }
            }
        }).thenCompose(json -> SolarApi.post(json, token != null && token.length() >= 20 ? token : null))
                .whenComplete((r, err) -> mc.execute(() -> {
                    if (err != null) Toasts.show("Crash report not sent", SolarApi.message(err));
                    else Toasts.show("Crash report sent", "Thanks for helping fix Solar Client!");
                }));
    }

    /** The JSON the server gets: the cleaned report, the mod list and the versions. */
    static String body(String raw, String playerName, String uuid) {
        String text = CrashReports.cap(CrashReports.redact(raw, playerName, uuid,
                System.getProperty("user.home"), System.getProperty("user.name")), CrashReports.MAX_BYTES);
        JsonObject o = new JsonObject();
        o.addProperty("action", "crash_report");
        o.addProperty("body", text);
        o.addProperty("mods", CrashReports.mods(text));
        o.addProperty("version", RClient.VERSION);
        o.addProperty("mc_version", FabricLoader.getInstance().getModContainer("minecraft")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("unknown"));
        return o.toString();
    }
}
