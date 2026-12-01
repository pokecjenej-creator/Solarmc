package dev.rclient.screenshots;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import dev.rclient.solar.SolarApi;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Share link for a screenshot: the Solar server (action screenshot_upload, signed in with the game's token) checks
 * the size and the daily limit and hands out a one-time upload URL into the public "screenshots" bucket plus the
 * public link. Links are remembered in config/solar-screenshot-links.json (by file name).
 */
public final class ScreenshotUpload {
    private ScreenshotUpload() {}

    public static final long MAX_BYTES = 8L * 1024 * 1024;
    public record Shared(String id, String url) {}

    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private static Map<String, Shared> uploads;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("solar-screenshot-links.json");
    }

    public static synchronized Shared shared(Path shot) {
        return uploads().get(shot.getFileName().toString());
    }

    private static Map<String, Shared> uploads() {
        if (uploads == null) {
            uploads = new HashMap<>();
            try {
                if (Files.isRegularFile(file())) {
                    Map<String, Shared> m = GSON.fromJson(Files.readString(file(), StandardCharsets.UTF_8),
                            new TypeToken<Map<String, Shared>>() {}.getType());
                    if (m != null) uploads.putAll(m);
                }
            } catch (Exception ignored) {
                // broken file: start empty
            }
        }
        return uploads;
    }

    private static synchronized void remember(Path shot, Shared s) {
        if (s == null) uploads().remove(shot.getFileName().toString());
        else uploads().put(shot.getFileName().toString(), s);
        try {
            Files.writeString(file(), GSON.toJson(uploads()), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // the link still works, it just isn't remembered
        }
    }

    /** Uploads the PNG; completes with the public link or fails with a {@link SolarApi.Error} message. */
    public static CompletableFuture<Shared> upload(Path shot, String mcToken) {
        long size;
        try {
            size = Files.size(shot);
        } catch (IOException e) {
            return CompletableFuture.failedFuture(new SolarApi.Error("The screenshot file is gone."));
        }
        if (size > MAX_BYTES) return CompletableFuture.failedFuture(new SolarApi.Error("Screenshots over 8 MB can't be shared."));
        JsonObject body = new JsonObject();
        body.addProperty("action", "screenshot_upload");
        body.addProperty("size", size);
        return SolarApi.post(body.toString(), mcToken).thenCompose(reply -> {
            JsonObject o = JsonParser.parseString(reply).getAsJsonObject();
            String id = o.get("id").getAsString();
            String url = o.get("url").getAsString();
            HttpRequest put;
            try {
                put = HttpRequest.newBuilder(URI.create(o.get("uploadUrl").getAsString()))
                        .timeout(Duration.ofMinutes(2))
                        .header("Content-Type", "image/png")
                        .PUT(HttpRequest.BodyPublishers.ofFile(shot))
                        .build();
            } catch (IOException e) {
                throw new SolarApi.Error("The screenshot file is gone.");
            }
            return HTTP.sendAsync(put, HttpResponse.BodyHandlers.ofString()).handle((res, err) -> {
                if (err != null || res.statusCode() / 100 != 2) {
                    JsonObject undo = new JsonObject();
                    undo.addProperty("action", "screenshot_delete");
                    undo.addProperty("id", id);
                    SolarApi.post(undo.toString(), mcToken);
                    throw new SolarApi.Error(err != null ? "Upload failed: can't reach the server."
                            : "Upload failed (" + res.statusCode() + ").");
                }
                Shared s = new Shared(id, url);
                remember(shot, s);
                return s;
            });
        });
    }

    /** Removes the uploaded copy (the link stops working). */
    public static CompletableFuture<Void> unshare(Path shot, String mcToken) {
        Shared s = shared(shot);
        if (s == null) return CompletableFuture.completedFuture(null);
        JsonObject body = new JsonObject();
        body.addProperty("action", "screenshot_delete");
        body.addProperty("id", s.id());
        return SolarApi.post(body.toString(), mcToken).thenAccept(r -> remember(shot, null));
    }

    /** Forgets the link without asking the server (the server already says it's gone). */
    public static void forget(Path shot) {
        remember(shot, null);
    }
}
