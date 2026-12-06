package dev.rclient.mods;

import dev.rclient.mods.CrosshairShape.Style;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CrosshairShapeTest {
    private static boolean covers(List<int[]> rects, int x, int y) {
        for (int[] r : rects) if (x >= r[0] && x < r[2] && y >= r[1] && y < r[3]) return true;
        return false;
    }

    @Test
    void plusGapHasFourArmsWithGap() {
        List<int[]> r = CrosshairShape.rects(Style.PLUS_GAP, 5, 2, 1, false);
        assertEquals(4, r.size());
        assertFalse(covers(r, 0, 0));
        assertFalse(covers(r, 2, 0));
        assertTrue(covers(r, 3, 0));
        assertTrue(covers(r, 7, 0));
        assertFalse(covers(r, 8, 0));
        assertTrue(covers(r, 0, -3));
    }

    @Test
    void crossHasNoGap() {
        assertTrue(covers(CrosshairShape.rects(Style.CROSS, 5, 0, 1, false), 0, 0));
    }

    @Test
    void dotIsOneSquare() {
        List<int[]> r = CrosshairShape.rects(Style.DOT, 2, 0, 1, false);
        assertEquals(1, r.size());
        assertTrue(covers(r, 0, 0));
    }

    @Test
    void tHasNoTopArm() {
        List<int[]> r = CrosshairShape.rects(Style.T, 5, 2, 1, false);
        assertEquals(3, r.size());
        assertFalse(covers(r, 0, -4));
        assertTrue(covers(r, 0, 4));
    }

    @Test
    void centreDotAddsOneRect() {
        List<int[]> r = CrosshairShape.rects(Style.PLUS_GAP, 5, 2, 1, true);
        assertEquals(5, r.size());
        assertTrue(covers(r, 0, 0));
    }

    @Test
    void circleRingAtRadius() {
        List<int[]> r = CrosshairShape.rects(Style.CIRCLE, 6, 0, 1, false);
        assertTrue(covers(r, 6, 0) || covers(r, 5, 0));
        assertTrue(covers(r, 0, -6) || covers(r, 0, -5));
        assertFalse(covers(r, 0, 0));
        assertFalse(covers(r, 3, 0));
    }

    @Test
    void squareOutlineHollow() {
        List<int[]> r = CrosshairShape.rects(Style.SQUARE, 4, 0, 1, false);
        assertTrue(covers(r, -4, -4));
        assertTrue(covers(r, 4, 4));
        assertFalse(covers(r, 0, 0));
    }

    @Test
    void thickerArmsAreCentred() {
        List<int[]> r = CrosshairShape.rects(Style.CROSS, 5, 0, 3, false);
        assertTrue(covers(r, 4, -1));
        assertTrue(covers(r, 4, 1));
        assertFalse(covers(r, 4, 2));
    }

    @Test
    void xHasFourDiagonalArmsWithGap() {
        List<int[]> r = CrosshairShape.rects(Style.X, 3, 1, 1, false);
        assertFalse(covers(r, 0, 0));
        assertFalse(covers(r, 1, 1));
        assertTrue(covers(r, 2, 2));
        assertTrue(covers(r, -4, 4));
        assertTrue(covers(r, 4, -4));
        assertTrue(covers(r, -2, -2));
        assertFalse(covers(r, 5, 5));
        assertFalse(covers(r, 2, 0));
    }

    @Test
    void arrowPointsUpBelowTheCentre() {
        List<int[]> r = CrosshairShape.rects(Style.ARROW, 3, 1, 1, false);
        assertFalse(covers(r, 0, 0));
        assertTrue(covers(r, 0, 2));  // tip
        assertTrue(covers(r, 3, 5));
        assertTrue(covers(r, -3, 5));
        assertFalse(covers(r, 0, -2));
    }

    @Test
    void rainbowKeepsAlphaAndCycles() {
        assertEquals(0x80FF0000, CrosshairShape.rainbow(0, 0x80FFFFFF));
        assertEquals(0xFF00FF00 & 0xFF00FF00, CrosshairShape.rainbow(1000, 0xFF000000) & 0xFF00FF00);
        assertEquals(CrosshairShape.rainbow(0, 0xFF000000), CrosshairShape.rainbow(3000, 0xFF000000));
    }

    @Test
    void colorModesHaveReadableLabels() {
        assertEquals("Change on target", CrosshairShape.ColorMode.TARGET.toString());
    }
}
