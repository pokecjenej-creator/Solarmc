package dev.rclient.mods;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SurvivalInfoTest {
    @Test
    void moonPhaseFollowsTheDayNumber() {
        assertEquals("Full Moon", SurvivalInfo.moonPhase(0));
        assertEquals("Waning Gibbous", SurvivalInfo.moonPhase(24_000));
        assertEquals("New Moon", SurvivalInfo.moonPhase(4 * 24_000 + 13_000));
        assertEquals("Waxing Gibbous", SurvivalInfo.moonPhase(7 * 24_000));
        assertEquals("Full Moon", SurvivalInfo.moonPhase(8 * 24_000));
    }

    @Test
    void dayNightCountsDownToTheNextChange() {
        assertEquals("Night in 10:50", SurvivalInfo.dayNight(0));           // 13000 ticks = 650 s
        assertEquals("Night in 0:05", SurvivalInfo.dayNight(12_900));
        assertEquals("Day in 8:20", SurvivalInfo.dayNight(13_000));         // 10000 ticks to 23000
        assertEquals("Night in 11:40", SurvivalInfo.dayNight(23_000 + 24_000)); // dawn of the next day
        assertEquals("Day in 0:00", SurvivalInfo.dayNight(22_999));
    }

    @Test
    void lowDurabilityUsesThePercentLeft() {
        assertTrue(SurvivalInfo.lowDurability(100, 90, 10));   // 10 % left
        assertFalse(SurvivalInfo.lowDurability(100, 89, 10));  // 11 % left
        assertFalse(SurvivalInfo.lowDurability(0, 0, 10));     // not damageable
        assertTrue(SurvivalInfo.lowDurability(1561, 1500, 5));
    }

    @Test
    void deathPointNamesTheDimension() {
        assertEquals("Death: 12 64 -30", SurvivalInfo.deathText(12.7, 64.2, -29.5, "minecraft:overworld"));
        assertEquals("Death: -3 40 8 (Nether)", SurvivalInfo.deathText(-2.5, 40, 8, "minecraft:the_nether"));
        assertEquals("Death: 0 70 0 (End)", SurvivalInfo.deathText(0, 70, 0, "minecraft:the_end"));
        assertEquals("Death: 1 2 3 (Mining World)", SurvivalInfo.deathText(1, 2, 3, "custom:mining_world"));
    }

    @Test
    void breakReminderShowsForTenSecondsEachPeriod() {
        long min = 60_000;
        assertFalse(SurvivalInfo.breakDue(59 * min, 60));
        assertTrue(SurvivalInfo.breakDue(60 * min, 60));
        assertTrue(SurvivalInfo.breakDue(60 * min + 9_999, 60));
        assertFalse(SurvivalInfo.breakDue(60 * min + 10_000, 60));
        assertTrue(SurvivalInfo.breakDue(120 * min + 1, 60));
        assertFalse(SurvivalInfo.breakDue(120 * min, 0));      // off
    }
}
