package dev.rclient.mods;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class HudFormatTest {
    @Test
    void compassFromYaw() {
        assertEquals("South", HudFormat.compass(0));
        assertEquals("West", HudFormat.compass(90));
        assertEquals("North", HudFormat.compass(180));
        assertEquals("North", HudFormat.compass(-180));
        assertEquals("East", HudFormat.compass(-90));
        assertEquals("North East", HudFormat.compass(-135));
        assertEquals("South", HudFormat.compass(720));
    }

    @Test
    void shortCompass() {
        assertEquals("N", HudFormat.compassShort(180));
        assertEquals("SW", HudFormat.compassShort(45));
    }

    @Test
    void axisTowardsFacing() {
        assertEquals("-Z", HudFormat.axis(180));
        assertEquals("+X", HudFormat.axis(-90));
        assertEquals("+Z", HudFormat.axis(10));
        assertEquals("-X", HudFormat.axis(95));
    }

    @Test
    void coordsWithDecimals() {
        assertEquals("12 / 64 / -7", HudFormat.coords(12.7, 64.2, -6.5, 0));
        assertEquals("12.7 / 64.2 / -6.5", HudFormat.coords(12.7, 64.2, -6.5, 1));
        assertEquals("-0.25 / 0.00 / 3.10", HudFormat.coords(-0.25, 0, 3.1, 2));
    }

    @Test
    void wholeCoordsUseBlockPosition() {
        // a player standing at x=-6.5 is in block -7, as F3 shows
        assertEquals("-1 / 0 / 0", HudFormat.coords(-0.25, 0.9, 0.1, 0));
    }

    @Test
    void degreesWrapped() {
        assertEquals(180, HudFormat.degrees(-180));
        assertEquals(270, HudFormat.degrees(-90));
        assertEquals(0, HudFormat.degrees(360));
    }

    @Test
    void memoryLine() {
        assertEquals("Mem: 512/2048 MB (25%)", HudFormat.memory(512L << 20, 2048L << 20));
    }

    @Test
    void clockFormats() {
        assertEquals("21:05", HudFormat.clock(LocalTime.of(21, 5), false));
        assertEquals("9:05 PM", HudFormat.clock(LocalTime.of(21, 5), true));
        assertEquals("12:00 AM", HudFormat.clock(LocalTime.MIDNIGHT, true));
    }
}
