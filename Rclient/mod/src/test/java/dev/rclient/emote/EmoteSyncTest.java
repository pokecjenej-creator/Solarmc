package dev.rclient.emote;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class EmoteSyncTest {
    private static final UUID SELF = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String OTHER = "0000000000000000000000000000000a";
    private static final UUID OTHER_ID = UUID.fromString("00000000-0000-0000-0000-00000000000a");

    private final AtomicLong clock = new AtomicLong(100_000);
    private final List<String> bodies = new ArrayList<>();
    private final List<CompletableFuture<String>> pending = new ArrayList<>();
    private final List<String> started = new ArrayList<>();

    private EmoteSync sync() {
        return new EmoteSync(clock::get, body -> {
            bodies.add(body);
            CompletableFuture<String> f = new CompletableFuture<>();
            pending.add(f);
            return f;
        }, (uuid, id, at) -> started.add(uuid + " " + id + " " + at), () -> SELF);
    }

    private static String reply(String now, String startedAt) {
        return "{\"now\":\"" + now + "\",\"emotes\":[{\"uuid\":\"" + OTHER + "\",\"emote\":\"emote_wave\",\"startedAt\":\"" + startedAt + "\"}]}";
    }

    @Test
    void pollerSkipsWhileInFlight() {
        EmoteSync s = sync();
        s.tick("play.example.com", true);
        clock.addAndGet(5000);
        s.tick("play.example.com", true);
        assertEquals(1, bodies.size());
        pending.get(0).complete("{\"now\":\"2026-11-27T12:00:00Z\",\"emotes\":[]}");
        s.tick("play.example.com", true);
        assertEquals(2, bodies.size());
        assertTrue(bodies.get(0).contains("\"action\":\"emotes\"") && bodies.get(0).contains("play.example.com"));
    }

    @Test
    void pollsEvery1500msOnly() {
        EmoteSync s = sync();
        s.tick("h", true);
        pending.get(0).complete("{\"now\":\"2026-11-27T12:00:00Z\",\"emotes\":[]}");
        clock.addAndGet(1000);
        s.tick("h", true);
        assertEquals(1, bodies.size());
        clock.addAndGet(600);
        s.tick("h", true);
        assertEquals(2, bodies.size());
    }

    @Test
    void pollsOnlyWithOtherSolarPlayers() {
        EmoteSync s = sync();
        s.tick("h", false);
        s.tick(null, true);
        assertEquals(0, bodies.size());
    }

    @Test
    void playsNewEmoteAtLocalTime() {
        EmoteSync s = sync();
        s.tick("h", true);
        // the server says it started 2 s ago
        pending.get(0).complete(reply("2026-11-27T12:00:02Z", "2026-11-27T12:00:00Z"));
        assertEquals(List.of(OTHER_ID + " emote_wave " + (100_000 - 2000)), started);
    }

    @Test
    void duplicateEmoteIgnored() {
        EmoteSync s = sync();
        s.tick("h", true);
        pending.get(0).complete(reply("2026-11-27T12:00:02Z", "2026-11-27T12:00:00Z"));
        clock.addAndGet(2000);
        s.tick("h", true);
        pending.get(1).complete(reply("2026-11-27T12:00:04Z", "2026-11-27T12:00:00Z"));
        assertEquals(1, started.size());
    }

    @Test
    void oldEmoteIgnored() {
        EmoteSync s = sync();
        s.tick("h", true);
        pending.get(0).complete(reply("2026-11-27T12:00:15Z", "2026-11-27T12:00:00Z"));
        assertTrue(started.isEmpty());
    }

    @Test
    void ownEmotesFromTheServerAreSkipped() {
        EmoteSync s = sync();
        s.tick("h", true);
        pending.get(0).complete(reply("2026-11-27T12:00:01Z", "2026-11-27T12:00:00Z").replace(OTHER, "00000000000000000000000000000001"));
        assertTrue(started.isEmpty());
    }

    @Test
    void badReplyIsIgnored() {
        EmoteSync s = sync();
        s.tick("h", true);
        pending.get(0).complete("not json");
        clock.addAndGet(2000);
        s.tick("h", true);
        assertEquals(2, bodies.size());
    }

    @Test
    void stopReachesOtherPlayers() {
        EmoteSync s = sync();
        s.tick("h", true);
        pending.get(0).complete(reply("2026-11-27T12:00:03Z", "2026-11-27T12:00:02Z").replace("emote_wave", "none"));
        assertEquals(List.of(OTHER_ID + " none " + (100_000 - 1000)), started);
    }

    @Test
    void pollAsksOnlyAboutPlayersInView() {
        EmoteSync s = sync();
        s.tick("h", List.of(OTHER_ID));
        assertTrue(bodies.get(0).contains(OTHER), bodies.get(0));
    }

    @Test
    void syncThrowDoesNotStopPolling() {
        int[] calls = {0};
        EmoteSync s = new EmoteSync(clock::get, body -> {
            calls[0]++;
            throw new IllegalStateException("no user");
        }, (u, i, a) -> {}, () -> SELF);
        s.tick("h", true);
        clock.addAndGet(2000);
        s.tick("h", true);
        assertEquals(2, calls[0]);
    }

    @Test
    void sendPostsEmoteWithServer() {
        EmoteSync s = sync();
        s.send("h", "emote_wave");
        assertEquals(1, bodies.size());
        assertTrue(bodies.get(0).contains("\"action\":\"emote\"") && bodies.get(0).contains("\"emote\":\"emote_wave\""));
        s.send(null, "emote_wave");
        assertEquals(1, bodies.size());
    }
}
