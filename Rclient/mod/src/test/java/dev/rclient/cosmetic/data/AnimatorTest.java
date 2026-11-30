package dev.rclient.cosmetic.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnimatorTest {
    private static CosmeticDef.Anim anim(String type, float... args) {
        return new CosmeticDef.Anim(type, null, args);
    }

    @Test
    void flapFasterWhenMoving() {
        CosmeticDef.Anim flap = anim("flap", 0, 40, 0.1f, 0.3f);
        float idle = Math.abs(Animator.apply(flap, 1, false).ry() - Animator.apply(flap, 0, false).ry());
        float moving = Math.abs(Animator.apply(flap, 1, true).ry() - Animator.apply(flap, 0, true).ry());
        assertTrue(moving > idle, "moving " + moving + " idle " + idle);
    }

    @Test
    void flapStaysInRange() {
        CosmeticDef.Anim flap = anim("flap", 0, 40, 0.1f, 0.3f);
        for (int t = 0; t < 1000; t++) {
            float a = Animator.apply(flap, t * 0.37f, t % 2 == 0).ry();
            assertTrue(a >= -1e-3 && a <= 40 + 1e-3, "angle " + a);
        }
    }

    @Test
    void pulseRange() {
        CosmeticDef.Anim pulse = anim("pulse", 0.4f, 1f, 0.2f);
        for (int t = 0; t < 500; t++) {
            float b = Animator.apply(pulse, t, false).bright();
            assertTrue(b >= 0.4f - 1e-4 && b <= 1f + 1e-4, "bright " + b);
        }
    }

    @Test
    void spinTurnsAboutTheGivenAxis() {
        Animator.Pose p = Animator.apply(anim("spin", 3, 1), 10, false);
        assertEquals(30, p.ry(), 1e-4);
        assertEquals(0, p.rx(), 1e-4);
    }

    @Test
    void noAnimationIsIdentity() {
        Animator.Pose p = Animator.Pose.IDENTITY;
        assertEquals(1f, p.bright());
        assertEquals(0f, p.dy());
    }

    @Test
    void followLagsBehind() {
        Animator.Follower f = new Animator.Follower();
        f.update(0, 8, 1);
        float after1 = f.update(90, 8, 1);
        assertTrue(after1 > 0 && after1 < 90, "after 1 tick " + after1);
        float yaw = after1;
        for (int i = 1; i < 40; i++) yaw = f.update(90, 8, 1);
        assertEquals(90, yaw, 1f);
    }
}
