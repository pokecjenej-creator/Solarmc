package dev.rclient.emote;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

class EmoteWheelArtTest {
    @Test
    void pointingUpRightDownLeftPicksTheSlicesClockwiseFromTheTop() {
        assertEquals(0, EmoteWheelArt.sliceAt(0, -50, 8, 10));
        assertEquals(2, EmoteWheelArt.sliceAt(50, 0, 8, 10));
        assertEquals(4, EmoteWheelArt.sliceAt(0, 50, 8, 10));
        assertEquals(6, EmoteWheelArt.sliceAt(-50, 0, 8, 10));
        assertEquals(7, EmoteWheelArt.sliceAt(-30, -40, 8, 10));
    }

    @Test
    void theCentreIsADeadZone() {
        assertEquals(-1, EmoteWheelArt.sliceAt(3, 4, 8, 10));
        assertEquals(-1, EmoteWheelArt.sliceAt(0, -50, 0, 10));
    }

    @Test
    void pointingFarOutsideTheRingStillPicksThatSlice() {
        assertEquals(1, EmoteWheelArt.sliceAt(400, -400, 4, 10));
    }

    @Test
    void sliceBoundariesFallHalfwayBetweenSliceMiddles() {
        // 4 slices: top covers -45..45 degrees around the top
        assertEquals(0, EmoteWheelArt.sliceAt(40, -50, 4, 10));
        assertEquals(1, EmoteWheelArt.sliceAt(50, -40, 4, 10));
    }

    @Test
    void theLitSliceIsWhereThePointerPicksIt() {
        int px = EmoteWheelArt.SIZE;
        BufferedImage lit = EmoteWheelArt.lit(2, 8, px);
        int c = px / 2, r = (EmoteWheelArt.OUTER + EmoteWheelArt.INNER) / 2;
        assertTrue((lit.getRGB(c + r, c) >>> 24) > 200, "slice 2 (right) is lit");
        assertEquals(0, lit.getRGB(c, c - r) >>> 24, "slice 0 (top) is not");
        BufferedImage base = EmoteWheelArt.base(8, px);
        assertTrue((base.getRGB(c, c - r) >>> 24) > 150, "the ring is drawn");
        assertEquals(0, base.getRGB(0, 0) >>> 24, "corners stay see-through");
    }
}
