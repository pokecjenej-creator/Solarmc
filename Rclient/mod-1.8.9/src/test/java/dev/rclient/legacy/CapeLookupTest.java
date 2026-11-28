package dev.rclient.legacy;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CapeLookupTest {
    private static final UUID A = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID B = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");

    @Test
    void readsKnownCapesByDashlessUuid() {
        Map<UUID, String> capes = CapeLookup.parseCapes(
                "{\"capes\":{\"11111111222233334444555555555555\":\"gold\",\"aaaaaaaabbbbccccddddeeeeeeeeeeee\":\"anim_rain\"}}");
        assertEquals("gold", capes.get(A));
        assertEquals("anim_rain", capes.get(B));
    }

    @Test
    void ignoresUnknownCapesAndBadUuids() {
        Map<UUID, String> capes = CapeLookup.parseCapes(
                "{\"capes\":{\"11111111222233334444555555555555\":\"not_a_cape\",\"xyz\":\"gold\"},\"hats\":{}}");
        assertTrue(capes.isEmpty());
    }

    @Test
    void noCapesFieldMeansNoCapes() {
        assertTrue(CapeLookup.parseCapes("{\"solar\":[]}").isEmpty());
        assertTrue(CapeLookup.parseCapes("not json").isEmpty());
    }

    @Test
    void requestBodyListsDashlessUuids() {
        assertEquals("{\"action\":\"lookup\",\"uuids\":[\"11111111222233334444555555555555\"]}",
                CapeLookup.requestBody(List.of(A)));
    }

    @Test
    void capeTexturePath() {
        assertEquals("textures/capes/gold.png", CapeLookup.texturePath("gold", 0));
        assertEquals("textures/capes/anim_rain_1.png", CapeLookup.texturePath("anim_rain", 130));
    }
}
