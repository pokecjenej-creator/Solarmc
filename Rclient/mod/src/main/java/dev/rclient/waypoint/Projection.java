package dev.rclient.waypoint;

/**
 * Projects a world point onto the screen from the camera position, yaw/pitch (Minecraft degrees: yaw 0 looks to +Z,
 * pitch positive looks down) and vertical field of view. Plain math so it is unit-tested and works the same on every
 * Minecraft version.
 */
public final class Projection {
    private Projection() {}

    /**
     * Screen position {x, y} on a w x h screen, or null when the point is behind the camera (or too close to the
     * camera plane to place).
     */
    public static double[] project(double camX, double camY, double camZ, float yawDeg, float pitchDeg, double fovDeg,
                                   double px, double py, double pz, double w, double h) {
        double dx = px - camX, dy = py - camY, dz = pz - camZ;
        double yaw = Math.toRadians(yawDeg), pitch = Math.toRadians(pitchDeg);
        double sy = Math.sin(yaw), cy = Math.cos(yaw), sp = Math.sin(pitch), cp = Math.cos(pitch);
        // camera basis
        double fx = -sy * cp, fy = -sp, fz = cy * cp;  // forward
        double rx = -cy, ry = 0, rz = -sy;              // right
        double ux = ry * fz - rz * fy, uy = rz * fx - rx * fz, uz = rx * fy - ry * fx; // up = right x forward
        double depth = dx * fx + dy * fy + dz * fz;
        if (depth < 0.05) return null;
        double right = dx * rx + dy * ry + dz * rz, up = dx * ux + dy * uy + dz * uz;
        double f = (h / 2) / Math.tan(Math.toRadians(fovDeg) / 2);
        return new double[] {w / 2 + right / depth * f, h / 2 - up / depth * f};
    }

    /** "12m", "1.2km" (from 1000 blocks), "999km" at most digits. */
    public static String distance(double blocks) {
        if (blocks < 1000) return Math.round(blocks) + "m";
        return String.format(java.util.Locale.ROOT, "%.1fkm", blocks / 1000);
    }
}
