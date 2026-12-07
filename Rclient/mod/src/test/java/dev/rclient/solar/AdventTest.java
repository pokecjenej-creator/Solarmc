package dev.rclient.solar;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class AdventTest {
    static final String SAMPLE = """
            {"year":2026,"today":"2026-12-06","open":6,"active":true,"lastDay":"2027-01-06",
             "resetAt":"2026-12-07T00:00:00.000Z","needMinutes":0,"coins":410,
             "doors":[
               {"day":1,"coins":25,"item":null,"claimed":true,"openable":false},
               {"day":6,"coins":0,"item":{"id":"xmas_scarf","slot":"face","name":"Frost Scarf","description":"d"},
                "claimed":false,"openable":true},
               {"day":7,"coins":30,"item":null,"claimed":false,"openable":false}],
             "claimed":{"day":1,"coins":25,"item":null}}""";

    @Test
    void parsesDoorsAndTheOpenedOne() {
        Json.Advent a = Json.parseAdvent(SAMPLE);
        assertEquals(2026, a.year());
        assertEquals("2026-12-06", a.today());
        assertEquals(6, a.open());
        assertTrue(a.active());
        assertEquals(410, a.coins());
        assertEquals(3, a.doors().size());
        Json.AdventDoor one = a.doors().get(0);
        assertTrue(one.claimed());
        assertFalse(one.openable());
        assertFalse(one.hasItem());
        assertEquals(25, one.coins());
        Json.AdventDoor six = a.doors().get(1);
        assertTrue(six.hasItem());
        assertEquals("Frost Scarf", six.itemName());
        assertEquals("face", six.itemSlot());
        assertTrue(six.openable());
        assertNotNull(a.claimed());
        assertEquals(1, a.claimed().day());
        assertTrue(a.claimed().claimed());
        assertFalse(a.claimed().openable());
    }

    @Test
    void missingFieldsDefault() {
        Json.Advent a = Json.parseAdvent("{}");
        assertEquals(0, a.open());
        assertFalse(a.active());
        assertTrue(a.doors().isEmpty());
        assertNull(a.claimed());
    }

    @Test
    void winterSeasonIsFirstOfDecemberToSixthOfJanuary() {
        assertFalse(Winter.season(LocalDate.of(2026, 11, 30)));
        assertTrue(Winter.season(LocalDate.of(2026, 12, 1)));
        assertTrue(Winter.season(LocalDate.of(2026, 12, 31)));
        assertTrue(Winter.season(LocalDate.of(2027, 1, 6)));
        assertFalse(Winter.season(LocalDate.of(2027, 1, 7)));
        assertFalse(Winter.season(LocalDate.of(2027, 7, 1)));
    }
}
