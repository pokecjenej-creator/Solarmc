package dev.rclient.mods;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StopwatchTimerTest {
    @Test
    void startsPausesCarriesOnAndResets() {
        StopwatchTimer t = new StopwatchTimer();
        assertFalse(t.running());
        assertEquals(0, t.elapsed(500));
        t.toggle(1000);
        assertTrue(t.running());
        assertEquals(2500, t.elapsed(3500));
        t.toggle(4000);
        assertFalse(t.running());
        assertEquals(3000, t.elapsed(99_000));
        t.toggle(10_000);
        assertEquals(4000, t.elapsed(11_000));
        t.reset();
        assertFalse(t.running());
        assertEquals(0, t.elapsed(20_000));
    }

    @Test
    void clockGoingBackwardsNeverGivesNegativeTime() {
        StopwatchTimer t = new StopwatchTimer();
        t.toggle(5000);
        assertEquals(0, t.elapsed(4000));
    }

    @Test
    void formats() {
        assertEquals("0:00.0", HudFormat.stopwatch(0));
        assertEquals("1:23.4", HudFormat.stopwatch(83_400));
        assertEquals("1:02:03.4", HudFormat.stopwatch(3_723_400));
        assertEquals("25:47", HudFormat.duration(1_547_000));
        assertEquals("1:00:00", HudFormat.duration(3_600_000));
        assertEquals("5.61 m/s", HudFormat.speed(0.2806, 0, false));
        assertEquals("20.2 km/h", HudFormat.speed(0.2806, 0, true));
        assertEquals("0.00 m/s", HudFormat.speed(0, 0, false));
        assertEquals("Day 1", HudFormat.day(0));
        assertEquals("Day 12", HudFormat.day(24000L * 11 + 6000));
        assertEquals("Day 0", HudFormat.day(-1));
    }
}
