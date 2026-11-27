package dev.rclient.emote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rclient.cosmetic.CapeManager;
import dev.rclient.solar.SolarApi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.world.entity.player.Player;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Shares emotes with other Solar players on the same game server. Your emote is posted to the Solar server
 * ("emote", and "none" when you stop); while another Solar player is in view the mod asks every 1.5 s which of the
 * Solar players in view started an emote on this server in the last 10 s ("emotes", signed in) and plays new ones.
 * The server is sent as a SHA-256 of its address: that keeps the address out of logs and requests, but a known
 * address can be hashed to match, so it is not a secret. At most one request is in flight; errors are ignored.
 */
public final class EmoteSync {
    /** Starts an emote on a player at a local time (ms). */
    public interface Starter { void start(UUID who, String emote, long localStartMs); }

    static final long POLL_MS = 1500;
    static final long MAX_AGE_MS = 10_000;
    private static final int SEEN_MAX = 256;

    private final LongSupplier clock;
    private final Function<String, CompletableFuture<String>> http;
    private final Starter starter;
    private final Supplier<UUID> self;
    private volatile boolean inFlight;
    private long lastPoll = Long.MIN_VALUE / 2;
    private final Set<String> seen = new LinkedHashSet<>();

    EmoteSync(LongSupplier clock, Function<String, CompletableFuture<String>> http, Starter starter, Supplier<UUID> self) {
        this.clock = clock;
        this.http = http;
        this.starter = starter;
        this.self = self;
    }

    /** Test helper: someone (or nobody) in view. */
    void tick(String server, boolean otherSolarInView) {
        tick(server, otherSolarInView ? List.of(new UUID(0, 0)) : List.of());
    }

    /** server = hashed server id (null in single player); inView = the other Solar players you can see. */
    void tick(String server, List<UUID> inView) {
        long now = clock.getAsLong();
        if (server == null || inView.isEmpty() || inFlight || now - lastPoll < POLL_MS) return;
        lastPoll = now;
        inFlight = true;
        JsonObject body = new JsonObject();
        body.addProperty("action", "emotes");
        body.addProperty("server", server);
        JsonArray uuids = new JsonArray();
        for (UUID u : inView.subList(0, Math.min(inView.size(), 100))) uuids.add(u.toString().replace("-", ""));
        body.add("uuids", uuids);
        CompletableFuture<String> request;
        try {
            request = http.apply(body.toString());
        } catch (RuntimeException e) {
            inFlight = false;
            return;
        }
        request.whenComplete((reply, err) -> {
            try {
                if (err == null && reply != null) handle(reply);
            } catch (RuntimeException ignored) {
                // bad reply: try again next poll
            } finally {
                inFlight = false;
            }
        });
    }

    private void handle(String reply) {
        JsonObject o = JsonParser.parseString(reply).getAsJsonObject();
        long serverNow = Instant.parse(o.get("now").getAsString()).toEpochMilli();
        long localNow = clock.getAsLong();
        UUID me = self.get();
        for (JsonElement e : o.getAsJsonArray("emotes")) {
            JsonObject em = e.getAsJsonObject();
            String raw = em.get("uuid").getAsString().replace("-", "");
            if (raw.length() != 32) continue;
            UUID who = new UUID(Long.parseUnsignedLong(raw.substring(0, 16), 16), Long.parseUnsignedLong(raw.substring(16), 16));
            long started = Instant.parse(em.get("startedAt").getAsString()).toEpochMilli();
            long age = serverNow - started;
            if (age > MAX_AGE_MS || who.equals(me)) continue;
            String key = who + "@" + started;
            synchronized (seen) {
                if (!seen.add(key)) continue;
                if (seen.size() > SEEN_MAX) seen.remove(seen.iterator().next());
            }
            starter.start(who, em.get("emote").getAsString(), localNow - Math.max(0, age));
        }
    }

    /** Tells the Solar server you started an emote on this (hashed) server; nothing in single player. */
    void send(String server, String emote) {
        if (server == null) return;
        JsonObject body = new JsonObject();
        body.addProperty("action", "emote");
        body.addProperty("emote", emote);
        body.addProperty("server", server);
        try {
            http.apply(body.toString()).exceptionally(t -> null);
        } catch (RuntimeException ignored) {
            // no player / not signed in: nothing to share
        }
    }

    // ---------------------------------------------------------------- game wiring

    private static final EmoteSync INSTANCE = new EmoteSync(System::currentTimeMillis,
            body -> SolarApi.post(body, Minecraft.getInstance().getUser().getAccessToken()),
            (who, id, at) -> Minecraft.getInstance().execute(() -> {
                if ("none".equals(id)) Emotes.PLAYER.cancel(who); else Emotes.PLAYER.start(who, id, at);
            }),
            () -> Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID());

    public static void send(String emote) {
        INSTANCE.send(serverId(Minecraft.getInstance()), emote);
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        List<UUID> inView = new ArrayList<>();
        for (Player p : mc.level.players()) {
            if (p != mc.player && CapeManager.isSolar(p.getUUID())) inView.add(p.getUUID());
        }
        INSTANCE.tick(serverId(mc), inView);
    }

    /** SHA-256 of the server address (lower case, no port), or null in single player. */
    static String serverId(Minecraft mc) {
        ServerData server = mc.getCurrentServer();
        if (server == null || mc.isLocalServer() || mc.getConnection() == null) return null;
        return hashHost(server.ip);
    }

    static String hashHost(String address) {
        String host = address.trim().toLowerCase(Locale.ROOT);
        int colon = host.lastIndexOf(':');
        if (colon > 0 && host.indexOf(':') == colon) host = host.substring(0, colon);
        while (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(host.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return null;
        }
    }
}
