package dev.rclient.emote;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DuoEmotesTest {
    private static final UUID A = new UUID(0, 1), B = new UUID(0, 2), C = new UUID(0, 3);

    private static DuoEmotes.Actor at(UUID who, double x, String emote) {
        return new DuoEmotes.Actor(who, x, 64, 0, emote);
    }

    @Test
    void namesTheTogetherAnimation() {
        assertTrue(DuoEmotes.isInvite("duo_gift"));
        assertFalse(DuoEmotes.isInvite("duo_gift_go"));
        assertFalse(DuoEmotes.isInvite("emote_wave"));
        assertFalse(DuoEmotes.isInvite(null));
        assertEquals("duo_gift_go", DuoEmotes.together("duo_gift"));
    }

    @Test
    void twoPlayersCloseTogetherWithTheSameDuoEmotePair() {
        List<DuoEmotes.Pair> pairs = DuoEmotes.pairs(List.of(at(A, 0, "duo_gift"), at(B, 2.5, "duo_gift")));
        assertEquals(List.of(new DuoEmotes.Pair(A, B, "duo_gift_go")), pairs);
    }

    @Test
    void differentEmotesOrTooFarApartDoNotPair() {
        assertTrue(DuoEmotes.pairs(List.of(at(A, 0, "duo_gift"), at(B, 2, "duo_hug"))).isEmpty());
        assertTrue(DuoEmotes.pairs(List.of(at(A, 0, "duo_gift"), at(B, DuoEmotes.REACH + 0.5, "duo_gift"))).isEmpty());
        assertTrue(DuoEmotes.pairs(List.of(at(A, 0, "emote_wave"), at(B, 1, "emote_wave"))).isEmpty());
    }

    @Test
    void theSameOrderOnEveryClient() {
        // every client must pick the same pairs, whatever order it sees the players in
        List<DuoEmotes.Pair> one = DuoEmotes.pairs(List.of(at(B, 2, "duo_gift"), at(A, 0, "duo_gift")));
        List<DuoEmotes.Pair> two = DuoEmotes.pairs(List.of(at(A, 0, "duo_gift"), at(B, 2, "duo_gift")));
        assertEquals(one, two);
    }

    @Test
    void aThirdPlayerWaitsForTheirOwnPartner() {
        // A and B are closest; C is left over and keeps inviting
        List<DuoEmotes.Pair> pairs = DuoEmotes.pairs(List.of(at(A, 0, "duo_hug"), at(B, 1, "duo_hug"), at(C, 3, "duo_hug")));
        assertEquals(1, pairs.size());
        assertEquals(new DuoEmotes.Pair(A, B, "duo_hug_go"), pairs.get(0));
    }

    @Test
    void everyDuoHasBothAnimationsInTheJar() throws Exception {
        for (String id : DuoEmotes.IDS) {
            for (String file : List.of(id, DuoEmotes.together(id))) {
                try (var in = DuoEmotes.class.getResourceAsStream("/assets/rclient/emotes/" + file + ".json")) {
                    assertNotNull(in, file);
                    EmoteDef d = EmoteParser.parse(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                    assertEquals(file, d.id());
                    // the invitation waits for a partner; the together part plays once
                    assertEquals(file.equals(id), d.loop(), file);
                }
            }
        }
    }

    @Test
    void particlesForEveryDuo() {
        for (String id : DuoEmotes.IDS) {
            assertNotNull(DuoEmotes.burst(id), id);
            assertFalse(DuoEmotes.burst(id).ticks().length == 0, id);
        }
        assertEquals(DuoEmotes.Particle.HEART, DuoEmotes.burst("duo_hug").particle());
    }
}
