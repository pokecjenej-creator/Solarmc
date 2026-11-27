package dev.rclient.cosmetic.data;

/** Turns a {@link CosmeticDef.Anim} and the time into a pose. Pure math, no Minecraft classes. */
public final class Animator {
    private Animator() {}

    private static final float TAU = (float) (Math.PI * 2);

    /** Extra rotation (degrees), offset (model px) and brightness (0-1, multiplies the colour) for one part. */
    public record Pose(float rx, float ry, float rz, float dx, float dy, float dz, float bright) {
        public static final Pose IDENTITY = new Pose(0, 0, 0, 0, 0, 0, 1);
    }

    /**
     * Pose of one animation at time t (ticks). moving = the player walks (wings flap faster).
     * orbit and follow are not poses: see {@link #orbitOffset} and {@link Follower}.
     */
    public static Pose apply(CosmeticDef.Anim a, float t, boolean moving) {
        float[] g = a.args();
        return switch (a.type()) {
            case "spin" -> {
                float deg = t * g[0];
                int axis = (int) g[1];
                yield new Pose(axis == 0 ? deg : 0, axis == 1 ? deg : 0, axis == 2 ? deg : 0, 0, 0, 0, 1);
            }
            case "bob" -> new Pose(0, 0, 0, 0, g[0] * (float) Math.sin(t * g[1]), 0, 1);
            case "flap" -> {
                float speed = moving ? g[3] : g[2];
                float k = 0.5f + 0.5f * (float) Math.sin(t * speed * TAU);
                yield new Pose(0, g[0] + (g[1] - g[0]) * k, 0, 0, 0, 0, 1);
            }
            case "sway" -> new Pose(0, 0, g[0] * (float) Math.sin(t * g[1]), 0, 0, 0, 1);
            case "pulse" -> {
                float k = 0.5f + 0.5f * (float) Math.sin(t * g[2]);
                yield new Pose(0, 0, 0, 0, 0, 0, g[0] + (g[1] - g[0]) * k);
            }
            default -> Pose.IDENTITY;
        };
    }

    /** Adds two poses (rotations and offsets add, brightness multiplies). */
    public static Pose combine(Pose a, Pose b) {
        return new Pose(a.rx + b.rx, a.ry + b.ry, a.rz + b.rz, a.dx + b.dx, a.dy + b.dy, a.dz + b.dz, a.bright * b.bright);
    }

    /** orbit [radiusPx, count, speed, yPx]: where copy `index` of the orbiting part is at time t (model px). */
    public static float[] orbitOffset(float[] g, float t, int index) {
        double angle = t * g[2] + index * (Math.PI * 2 / Math.max(1, g[1]));
        return new float[]{(float) Math.cos(angle) * g[0], g[3], (float) Math.sin(angle) * g[0]};
    }

    /** Smoothly turns towards a target yaw (degrees) with a lag in ticks: pets look where the player looks. */
    public static final class Follower {
        private float yaw;
        private boolean started;

        /** Moves dtTicks towards target and returns the new yaw. */
        public float update(float target, float lagTicks, float dtTicks) {
            if (!started) {
                started = true;
                yaw = target;
                return yaw;
            }
            float diff = ((target - yaw) % 360 + 540) % 360 - 180;
            yaw += diff * (1 - (float) Math.exp(-dtTicks / Math.max(0.01f, lagTicks)));
            return yaw;
        }
    }
}
