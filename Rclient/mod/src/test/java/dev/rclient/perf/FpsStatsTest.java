package dev.rclient.perf;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FpsStatsTest {
    @Test
    void averageOnePercentLowAndLowest() {
        int[] fps = new int[200];
        for (int i = 0; i < fps.length; i++) fps[i] = 120;
        fps[10] = 30;
        fps[50] = 40;
        FpsStats s = FpsStats.of(fps);
        assertEquals(119, s.avg());
        assertEquals(35, s.low1());
        assertEquals(30, s.min());
        assertEquals(200, s.samples());
    }

    @Test
    void jsonHasEverythingTheLauncherReads() {
        String json = FpsStats.of(new int[]{60, 60, 90}).toJson(1L, 2L, "mc.hypixel.net");
        for (String key : new String[]{"\"start\":1", "\"end\":2", "\"avg\":70", "\"low1\":60", "\"min\":60", "\"server\":\"mc.hypixel.net\""}) {
            assertTrue(json.contains(key), json);
        }
    }
}
