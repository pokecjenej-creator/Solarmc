package dev.rclient.mods;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClickCounterTest {
    @Test
    void countsClicksInLastSecond() {
        ClickCounter c = new ClickCounter();
        c.click(0);
        c.click(100);
        c.click(900);
        assertEquals(3, c.cps(950));
        assertEquals(2, c.cps(1050));
        assertEquals(0, c.cps(5000));
    }

    @Test
    void manyClicksDontGrowWithoutBound() {
        ClickCounter c = new ClickCounter();
        for (int i = 0; i < 10_000; i++) c.click(i);
        assertEquals(1000, c.cps(9_999));
    }
}
