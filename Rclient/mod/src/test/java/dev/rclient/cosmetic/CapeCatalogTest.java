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
}
