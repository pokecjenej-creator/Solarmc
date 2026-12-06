package dev.rclient.cosmetic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CapeCatalogTest {
    @Test
    void knowsStoreAndEventCapes() {
        assertTrue(CapeCatalog.isKnown("gold"));
        assertTrue(CapeCatalog.isKnown("anim_swirl"));
        assertFalse(CapeCatalog.isKnown("lunar_cape"));
    }

    @Test
    void staticCapeUsesItsOwnTexture() {
        assertEquals("gold", CapeCatalog.frameTexture("gold", 123_456));
    }

    @Test
    void animatedCapeStepsThroughEightFramesEvery125ms() {
        assertEquals("anim_rain_0", CapeCatalog.frameTexture("anim_rain", 0));
        assertEquals("anim_rain_1", CapeCatalog.frameTexture("anim_rain", 125));
        assertEquals("anim_rain_7", CapeCatalog.frameTexture("anim_rain", 7 * 125));
        assertEquals("anim_rain_0", CapeCatalog.frameTexture("anim_rain", 8 * 125));
    }

    @Test
    void everyAnimatedCapeIsKnown() {
        for (String id : CapeCatalog.ANIMATED.keySet()) assertTrue(CapeCatalog.isKnown(id), id);
    }

    @Test
    void wexrosCapeIsAStillTexture() {
        assertTrue(CapeCatalog.isKnown("cape_wexro"));
        assertEquals("cape_wexro", CapeCatalog.frameTexture("cape_wexro", 5000));
    }

    @Test
    void specialCapesHaveSixteenFrames() {
        for (String id : new String[]{"cape_beta", "cape_admin", "cape_owner", "cape_myval"}) {
            assertTrue(CapeCatalog.isKnown(id), id);
            assertEquals(id + "_15", CapeCatalog.frameTexture(id, 15 * 125), id);
            assertEquals(id + "_0", CapeCatalog.frameTexture(id, 16 * 125), id);
        }
    }

    @Test
    void snowmanCapeIsATwelveSecondStoryAt200msAFrame() {
        assertTrue(CapeCatalog.isKnown("cape_snowman"));
        assertEquals("cape_snowman_0", CapeCatalog.frameTexture("cape_snowman", 199));
        assertEquals("cape_snowman_1", CapeCatalog.frameTexture("cape_snowman", 200));
        assertEquals("cape_snowman_59", CapeCatalog.frameTexture("cape_snowman", 59 * 200));
        assertEquals("cape_snowman_0", CapeCatalog.frameTexture("cape_snowman", 60 * 200));
    }

    @Test
    void solarPlusCapeIsATwoSecondLoopOfSixteenFrames() {
        assertTrue(CapeCatalog.isKnown("cape_solar_plus"));
        assertEquals("cape_solar_plus_1", CapeCatalog.frameTexture("cape_solar_plus", 125));
        assertEquals("cape_solar_plus_15", CapeCatalog.frameTexture("cape_solar_plus", 15 * 125));
        assertEquals("cape_solar_plus_0", CapeCatalog.frameTexture("cape_solar_plus", 16 * 125));
    }
}
