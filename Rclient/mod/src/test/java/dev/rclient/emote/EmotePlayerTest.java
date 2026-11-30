package dev.rclient.emote;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class EmotePlayerTest {
    private static final String WAVE = """
            {"id":"emote_wave","length":10,"loop":false,
             "tracks":{"rightArm":[{"t":0,"rot":[0,0,0]},{"t":10,"rot":[-160,0,20]}],
                       "head":[{"t":0,"rot":[0,0,0],"offset":[0,0,0]},{"t":10,"rot":[0,20,0],"offset":[0,-2,0]}]}}
            """;
    private static final String LOOP = WAVE.replace("\"emote_wave\"", "\"emote_loop\"").replace("\"loop\":false", "\"loop\":true");

    private static final UUID SELF = new UUID(1, 1);
    private static final UUID OTHER = new UUID(2, 2);

    private static EmotePlayer player() {
        Map<String, EmoteDef> defs = Map.of("emote_wave", EmoteParser.parse(WAVE), "emote_loop", EmoteParser.parse(LOOP));
        return new EmotePlayer(defs::get);
    }

    @Test
    void interpolatesMidway() {
        EmotePlayer p = player();
        p.start(OTHER, "emote_wave", 1000);
        EmotePlayer.BonePose b = p.sample(OTHER, "rightArm", 1000 + 5 * 50).orElseThrow();
        assertEquals(-80, b.rot()[0], 1e-3);
        assertEquals(10, b.rot()[2], 1e-3);
        assertEquals(-1, p.sample(OTHER, "head", 1000 + 5 * 50).orElseThrow().offset()[1], 1e-3);
        assertTrue(p.sample(OTHER, "leftLeg", 1100).isEmpty());
    }

    @Test
    void nonLoopEnds() {
        EmotePlayer p = player();
        p.start(OTHER, "emote_wave", 0);
        assertTrue(p.isPlaying(OTHER, 400));
        assertFalse(p.isPlaying(OTHER, 501));
        assertTrue(p.sample(OTHER, "rightArm", 501).isEmpty());
    }

    @Test
    void loopWraps() {
        EmotePlayer p = player();
        p.start(OTHER, "emote_loop", 0);
        assertTrue(p.isPlaying(OTHER, 10_000));
        assertEquals(-80, p.sample(OTHER, "rightArm", 10 * 50 + 5 * 50).orElseThrow().rot()[0], 1e-3);
    }

    @Test
    void remoteLoopEndsAfterTheCap() {
        EmotePlayer p = player();
        p.start(OTHER, "emote_loop", 0);
        assertTrue(p.isPlaying(OTHER, EmotePlayer.REMOTE_LOOP_MAX_MS - 1));
        assertFalse(p.isPlaying(OTHER, EmotePlayer.REMOTE_LOOP_MAX_MS + 1));
        AtomicInteger ended = new AtomicInteger();
        p.setSelf(SELF, ended::incrementAndGet);
        p.start(SELF, "emote_loop", 0);
        assertTrue(p.isPlaying(SELF, EmotePlayer.REMOTE_LOOP_MAX_MS * 5));
    }

    @Test
    void unknownEmoteIsIgnored() {
        EmotePlayer p = player();
        p.start(OTHER, "emote_nope", 0);
        assertFalse(p.isPlaying(OTHER, 0));
    }

    @Test
    void movementCancels() {
        EmotePlayer p = player();
        AtomicInteger ended = new AtomicInteger();
        p.setSelf(SELF, ended::incrementAndGet);
        p.start(SELF, "emote_loop", 0);
        p.onLocalInput(false, false, false, false);
        assertTrue(p.isPlaying(SELF, 100));
        p.onLocalInput(true, false, false, false);
        assertFalse(p.isPlaying(SELF, 100));
        p.onLocalInput(true, false, false, false);
        assertEquals(1, ended.get());
    }

    @Test
    void selfEndingNaturallyRestoresOnce() {
        EmotePlayer p = player();
        AtomicInteger ended = new AtomicInteger();
        p.setSelf(SELF, ended::incrementAndGet);
        p.start(SELF, "emote_wave", 0);
        p.tick(100);
        assertEquals(0, ended.get());
        p.tick(600);
        p.tick(700);
        assertEquals(1, ended.get());
    }

    @Test
    void badKeyframesRejected() {
        assertThrows(IllegalArgumentException.class, () -> EmoteParser.parse(WAVE.replace("rightArm", "tail")));
        assertThrows(IllegalArgumentException.class, () -> EmoteParser.parse(WAVE.replace("{\"t\":10,\"rot\":[-160", "{\"t\":-1,\"rot\":[-160")));
        assertThrows(IllegalArgumentException.class, () -> EmoteParser.parse(WAVE.replace("\"length\":10", "\"length\":0")));
    }
}
