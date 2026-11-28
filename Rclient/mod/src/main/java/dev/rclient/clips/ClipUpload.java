package dev.rclient.clips;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import dev.rclient.solar.SolarApi;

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
 * Uploads a clip for sharing: the Solar server (action clip_upload, signed in with the game's token like the rest
 * of the Solar menu) checks the size and the player's quota and hands out a one-time upload URL into the private
 * "clips" bucket plus the share link. Links are remembered in solar-clips/uploads.json.
 */
public final class ClipUpload {
    private ClipUpload() {}

    public static final long MAX_BYTES = 100L * 1024 * 1024;
    public record Shared(String id, String url) {}

    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private static Map<String, Shared> uploads;

    private static Path file() {
        return Clips.clipsDir().resolve("uploads.json");
    }

    public static synchronized Shared shared(Path clip) {
        return uploads().get(clip.getFileName().toString());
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

    private static synchronized void remember(Path clip, Shared s) {
        if (s == null) uploads().remove(clip.getFileName().toString());
        else uploads().put(clip.getFileName().toString(), s);
        try {
            Files.writeString(file(), GSON.toJson(uploads()), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // the link still works, it just isn't remembered
        }
    }

    /** Uploads the clip; completes with the share link or fails with a {@link SolarApi.Error} message. */
    public static CompletableFuture<Shared> upload(Path clip, String mcToken) {
        long size;
        try {
            size = Files.size(clip);
        } catch (IOException e) {
            return CompletableFuture.failedFuture(new SolarApi.Error("The clip file is gone."));
        }
        if (size > MAX_BYTES) return CompletableFuture.failedFuture(new SolarApi.Error("Clips over 100 MB can't be shared."));
        JsonObject body = new JsonObject();
        body.addProperty("action", "clip_upload");
        body.addProperty("name", clip.getFileName().toString());
        body.addProperty("size", size);
        return SolarApi.post(body.toString(), mcToken).thenCompose(reply -> {
            JsonObject o = JsonParser.parseString(reply).getAsJsonObject();
            String id = o.get("id").getAsString();
            String url = o.get("url").getAsString();
            HttpRequest put;
            try {
                put = HttpRequest.newBuilder(URI.create(o.get("uploadUrl").getAsString()))
                        .timeout(Duration.ofMinutes(10))
                        .header("Content-Type", "video/mp4")
                        .PUT(HttpRequest.BodyPublishers.ofFile(clip))
                        .build();
            } catch (IOException e) {
                throw new SolarApi.Error("The clip file is gone.");
            }
            return HTTP.sendAsync(put, HttpResponse.BodyHandlers.ofString()).handle((res, err) -> {
                if (err != null || res.statusCode() / 100 != 2) {
                    // free the quota slot the server reserved for this clip
                    JsonObject undo = new JsonObject();
                    undo.addProperty("action", "clip_delete");
                    undo.addProperty("id", id);
                    SolarApi.post(undo.toString(), mcToken);
                    throw new SolarApi.Error(err != null ? "Upload failed: can't reach the server."
                            : "Upload failed (" + res.statusCode() + ").");
                }
                Shared s = new Shared(id, url);
                remember(clip, s);
                return s;
            });
        });
    }

    /** Removes the uploaded copy (the share link stops working). */
    public static CompletableFuture<Void> unshare(Path clip, String mcToken) {
        Shared s = shared(clip);
        if (s == null) return CompletableFuture.completedFuture(null);
        JsonObject body = new JsonObject();
        body.addProperty("action", "clip_delete");
        body.addProperty("id", s.id());
        return SolarApi.post(body.toString(), mcToken).thenAccept(r -> remember(clip, null));
    }
}
