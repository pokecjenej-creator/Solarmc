package dev.rclient.mods;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class HudExtrasTest {
    @Test
    void reachIsTheDistanceToTheClosestPointOfTheHitBox() {
        // eye at x=0, box from x=3 to 3.6: 3 blocks
        assertEquals(3.0, HudExtras.reach(0, 1.62, 0, 3, 0, -0.3, 3.6, 1.8, 0.3), 1e-9);
        // diagonal: 3 along x, 4 along z
        assertEquals(5.0, HudExtras.reach(0, 1, 0, 3, 0, 4, 4, 2, 5), 1e-9);
        // inside the box
        assertEquals(0.0, HudExtras.reach(1, 1, 1, 0, 0, 0, 2, 2, 2), 1e-9);
        assertEquals("3.00 blocks", HudExtras.reachText(3));
        assertEquals("2.87 blocks", HudExtras.reachText(2.8666));
    }

    @Test
    void biomeNamesReadLikeWords() {
        assertEquals("Dark Forest", HudExtras.biomeName("minecraft:dark_forest"));
        assertEquals("Plains", HudExtras.biomeName("plains"));
        assertEquals("Unknown", HudExtras.biomeName(null));
    }

    @Test
    void calendarDate() {
        assertEquals("Wed 9 Dec 2026", HudExtras.calendar(LocalDate.of(2026, 12, 9)));
    }

    @Test
    void christmasCountdown() {
        assertEquals("15 days to Christmas", HudExtras.christmas(LocalDate.of(2026, 12, 9)));
        assertEquals("1 day to Christmas", HudExtras.christmas(LocalDate.of(2026, 12, 23)));
        assertEquals("Merry Christmas!", HudExtras.christmas(LocalDate.of(2026, 12, 24)));
        assertEquals("Merry Christmas!", HudExtras.christmas(LocalDate.of(2026, 12, 26)));
        // after Christmas it counts to the next one
        assertEquals("362 days to Christmas", HudExtras.christmas(LocalDate.of(2026, 12, 27)));
    }

    @Test
    void chunkAndPositionInside() {
        assertEquals("Chunk 12, -4 (3, 9)", HudExtras.chunk(195, -55));
        assertEquals("Chunk -1, 0 (15, 0)", HudExtras.chunk(-1, 0));
    }

    @Test
    void worldTimeStartsAtSixInTheMorning() {
        assertEquals("06:00", HudExtras.worldTime(0, false));
        assertEquals("12:00", HudExtras.worldTime(6000, false));
        assertEquals("00:00", HudExtras.worldTime(18000, false));
        assertEquals("06:30", HudExtras.worldTime(24000 * 3 + 500, false));
        assertEquals("6:00 PM", HudExtras.worldTime(12000, true));
    }

    @Test
    void snowflakesStayOnScreenAndKeepFalling() {
        for (int i = 0; i < 50; i++) {
            for (long t : new long[]{0, 1234, 99_999}) {
                float[] p = HudExtras.flake(i, t, 400, 240);
                assertTrue(p[0] >= -4 && p[0] <= 404, "x " + p[0]);
                assertTrue(p[1] >= -4 && p[1] <= 244, "y " + p[1]);
            }
        }
        // a little later the same flake is lower (or wrapped back to the top)
        float a = HudExtras.flake(3, 1000, 400, 240)[1], b = HudExtras.flake(3, 1100, 400, 240)[1];
        assertTrue(b > a || b < 10);
    }
}
