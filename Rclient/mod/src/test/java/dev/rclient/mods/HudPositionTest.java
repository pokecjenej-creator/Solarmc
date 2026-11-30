package dev.rclient.mods;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HudPositionTest {
    @Test
    void topRightStaysTopRightAfterResize() {
        HudPosition p = HudPosition.fromPixel(900, 4, 96, 10, 1000, 500, 1f);
        assertEquals(HudPosition.Anchor.TOP_RIGHT, p.anchor);
        int[] xy = p.resolve(800, 400, 96, 10);
        assertEquals(800 - 96 - 4, xy[0]);
        assertEquals(4, xy[1]);
    }

    @Test
    void centreBoxStaysCentred() {
        HudPosition p = HudPosition.fromPixel(450, 245, 100, 10, 1000, 500, 1f);
        assertEquals(HudPosition.Anchor.CENTER, p.anchor);
        int[] xy = p.resolve(600, 300, 100, 10);
        assertEquals(250, xy[0]);
        assertEquals(145, xy[1]);
    }

    @Test
    void bottomLeftAnchor() {
        HudPosition p = HudPosition.fromPixel(4, 480, 50, 16, 1000, 500, 1f);
        assertEquals(HudPosition.Anchor.BOTTOM_LEFT, p.anchor);
        assertArrayEquals(new int[] {4, 300 - 16 - 4}, p.resolve(600, 300, 50, 16));
    }

    @Test
    void resolveClampsOnScreen() {
        HudPosition p = new HudPosition(HudPosition.Anchor.TOP_LEFT, 5000, -40, 1f);
        int[] xy = p.resolve(800, 400, 96, 10);
        assertEquals(800 - 96, xy[0]);
        assertEquals(0, xy[1]);
    }

    @Test
    void scaleClamped() {
        assertEquals(3f, new HudPosition(HudPosition.Anchor.TOP_LEFT, 0, 0, 9f).scale);
        assertEquals(0.5f, new HudPosition(HudPosition.Anchor.TOP_LEFT, 0, 0, 0.1f).scale);
    }

    @Test
    void snapToFourPixelGrid() {
        assertEquals(8, HudPosition.snap(6));
        assertEquals(4, HudPosition.snap(5));
        assertEquals(0, HudPosition.snap(1));
    }
}
