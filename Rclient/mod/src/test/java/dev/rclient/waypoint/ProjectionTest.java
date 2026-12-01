package dev.rclient.waypoint;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProjectionTest {
    private static final double W = 400, H = 200;

    @Test
    void pointStraightAheadIsCentred() {
        double[] p = Projection.project(0, 0, 0, 0, 0, 70, 0, 0, 10, W, H); // yaw 0 looks to +Z
        assertNotNull(p);
        assertEquals(200, p[0], 1e-6);
        assertEquals(100, p[1], 1e-6);
    }

    @Test
    void behindIsNull() {
        assertNull(Projection.project(0, 0, 0, 0, 0, 70, 0, 0, -10, W, H));
    }

    @Test
    void sidesAndHeight() {
        // looking +Z, -X is to the right (east is to the left when facing south)
        double[] right = Projection.project(0, 0, 0, 0, 0, 70, -5, 0, 10, W, H);
        assertTrue(right[0] > 200);
        double[] above = Projection.project(0, 0, 0, 0, 0, 70, 0, 5, 10, W, H);
        assertTrue(above[1] < 100);
        // yaw 90 looks to -X
        double[] west = Projection.project(0, 0, 0, 90, 0, 70, -10, 0, 0, W, H);
        assertEquals(200, west[0], 1e-6);
        // pitch 90 looks straight down
        double[] down = Projection.project(0, 0, 0, 0, 90, 70, 0, -10, 0, W, H);
        assertEquals(100, down[1], 1e-6);
    }

    @Test
    void edgeOfVerticalFov() {
        // 90 degree vertical FOV: a point 45 degrees up lands on the top edge
        double[] p = Projection.project(0, 0, 0, 0, 0, 90, 0, 10, 10, W, H);
        assertEquals(0, p[1], 1e-6);
    }

    @Test
    void distanceText() {
        assertEquals("12m", Projection.distance(12.4));
        assertEquals("1.5km", Projection.distance(1500));
    }
}
