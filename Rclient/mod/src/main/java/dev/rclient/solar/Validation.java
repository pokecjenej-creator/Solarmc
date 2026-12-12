package dev.rclient.solar;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rclient.RClient;
import net.minecraft.client.Minecraft;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Solar Client attestation: proves to the Deno server that the player is running the genuine
 * Solar Client mod, and obtains a one-time validation key that a Minecraft server can verify.
 *
 * <p>Flow:
 * <ol>
 *   <li>{@link #refresh(Minecraft)} asks the Deno server for a one-time challenge nonce.</li>
 *   <li>The client signs {@code nonce:uuid} with HMAC-SHA256 using the embedded {@code SOLAR_CLIENT_SECRET}.</li>
 *   <li>The signature, nonce and Minecraft access token are sent to {@code /verification/client}.</li>
 *   <li>The Deno server verifies the HMAC and returns a one-time validation key bound to the player's UUID.</li>
 *   <li>The key is stored in {@link #key()} and can be sent to the Minecraft server (e.g. via chat or a custom plugin channel).</li>
 * </ol>
 *
 * <p>The secret is read from the {@code solarclient.solarSecret} system property. It is never committed to the repo
 * and never sent over the network; only the HMAC signature is transmitted. If the property is unset, attestation
 * is silently disabled.
 */
public final class Validation {
    private Validation() {}

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    /** The endpoint of the Solar Client Deno server. */
    private static final String ENDPOINT = "https://api.solarmc.fun";

    /** Embedded secret shared only between Solar Client and the Deno server. */
    private static final String SECRET = System.getProperty("solarclient.solarSecret", "");

    /** The last validation key obtained, or null if none has been obtained yet. */
    private static volatile String key;

    /** Whether a validation request is currently in flight. */
    private static volatile boolean inFlight;

    /** The last error message meant for the player, or null. */
    private static volatile String error;

    /** The last obtained validation key, or null. */
    public static String key() { return key; }

    /** The last error, or null. */
    public static String error() { return error; }

    /** Whether attestation is configured (the secret is set). */
    public static boolean isEnabled() { return !SECRET.isEmpty(); }

    /** Fetch a fresh validation key for the current player. Safe to call repeatedly; in-flight calls are ignored. */
    public static void refresh(Minecraft mc) {
        if (!isEnabled()) {
            error = "Solar Client attestation not configured (set -Dsolarclient.solarSecret).";
            return;
        }
        String token = mc.getUser().getAccessToken();
        if (token == null || token.length() < 20) {
            error = "Sign in with a Minecraft account to use Solar Client validation.";
            return;
        }
        UUID uuid = mc.getUser().getProfileId();
        if (uuid == null) {
            error = "Unable to determine your Minecraft UUID.";
            return;
        }
        if (inFlight) return;
        inFlight = true;

        String uuidHex = uuid.toString().replace("-", "");

        CompletableFuture.supplyAsync(() -> {
            try {
                // Step 1: get a one-time challenge nonce from the Deno server
                HttpRequest challengeReq = HttpRequest.newBuilder()
                        .uri(URI.create(ENDPOINT + "/verification/challenge"))
                        .timeout(Duration.ofSeconds(10))
                        .GET()
                        .build();
                HttpResponse<String> challengeRes = HTTP.send(challengeReq, HttpResponse.BodyHandlers.ofString());
                if (challengeRes.statusCode() < 200 || challengeRes.statusCode() >= 300) {
                    throw new RuntimeException("Challenge failed: HTTP " + challengeRes.statusCode());
                }
                JsonObject challengeJson = JsonParser.parseString(challengeRes.body()).getAsJsonObject();
                String nonce = challengeJson.get("nonce").getAsString();
                if (nonce.isEmpty()) {
                    throw new RuntimeException("Challenge response missing nonce.");
                }

                // Step 2: sign nonce:uuid with the embedded secret (HMAC never leaves the client)
                String message = nonce + ":" + uuidHex;
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
                byte[] sigBytes = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
                String signature = Base64.getEncoder().encodeToString(sigBytes);

                // Step 3: exchange proof for a validation key
                HttpRequest keyReq = HttpRequest.newBuilder()
                        .uri(URI.create(ENDPOINT + "/verification/client"))
                        .timeout(Duration.ofSeconds(10))
                        .header("X-MC-Token", token)
                        .header("X-Solar-Nonce", nonce)
                        .header("X-Solar-Signature", signature)
                        .GET()
                        .build();
                HttpResponse<String> keyRes = HTTP.send(keyReq, HttpResponse.BodyHandlers.ofString());
                if (keyRes.statusCode() < 200 || keyRes.statusCode() >= 300) {
                    throw new RuntimeException("Validation key failed: HTTP " + keyRes.statusCode());
                }
                JsonObject keyJson = JsonParser.parseString(keyRes.body()).getAsJsonObject();
                String k = keyJson.get("key").getAsString();
                if (k.isEmpty()) {
                    throw new RuntimeException("Validation key missing from response.");
                }
                return k;
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }).thenAccept(k -> {
            key = k;
            error = null;
            RClient.LOG.info("Solar Client validation key obtained for player {}.", uuidHex);
        }).exceptionally(ex -> {
            String msg = ex.getMessage() != null ? ex.getMessage() : "Attestation failed.";
            error = msg;
            RClient.LOG.warn("Solar Client validation failed: {}", msg);
            return null;
        }).whenComplete((v, ex) -> inFlight = false);
    }

    /** Call this when the player joins a server to obtain a fresh validation key. */
    public static void onJoinServer(Minecraft mc) {
        refresh(mc);
    }
}
