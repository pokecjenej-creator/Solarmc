package dev.rclient.mods;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ZoomMathTest {
    @Test
    void scrollZoomsInAndOutWithinLimits() {
        float m = ZoomMath.scroll(4f, 1f, 1);
        assertEquals(1.25f, m, 1e-5);
        assertEquals(1f, ZoomMath.scroll(4f, m, -1), 1e-5);
        float in = 1f;
        for (int i = 0; i < 50; i++) in = ZoomMath.scroll(4f, in, 1);
        assertEquals(ZoomMath.MAX, 4f * in, 1e-3);
        float out = 1f;
        for (int i = 0; i < 50; i++) out = ZoomMath.scroll(4f, out, -1);
        assertEquals(ZoomMath.MIN, 4f * out, 1e-3);
        assertEquals(1.5f, ZoomMath.scroll(4f, 1.5f, 0), 0);
    }

    @Test
    void approachReachesTarget() {
        float c = 1f;
        for (int i = 0; i < 60; i++) c = ZoomMath.approach(c, 4f, 1 / 60f);
        assertEquals(4f, c, 0);
        assertEquals(1f, ZoomMath.approach(1f, 4f, 0), 0);
        float half = ZoomMath.approach(1f, 4f, 1 / 60f);
        assertTrue(half > 1f && half < 4f);
    }

    @Test
    void firstRunTurnsOffClashingMods() {
        SolarMod zoom = new SolarMod("zoom", "Zoom", Category.MECHANIC, true, true) {};
        SolarMod sprint = new SolarMod("togglesprint", "Toggle Sprint", Category.MECHANIC, true, true) {};
        SolarMod other = new SolarMod("fps", "FPS", Category.HUD, false, true) {};
        Set<String> loaded = Set.of("zoomify");
        FirstRun.apply(List.of(zoom, sprint, other), loaded::contains);
        assertFalse(zoom.enabled());
        assertTrue(sprint.enabled());
        assertTrue(other.enabled());
        FirstRun.apply(List.of(sprint), Set.of("polysprint")::contains);
        assertFalse(sprint.enabled());
    }
}
