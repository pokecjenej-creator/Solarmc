package dev.rclient.mods;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ComboTrackerTest {
    private static final int ME = 1, ZOMBIE = 7, OTHER = 9;

    @Test
    void directHitsCountUp() {
        ComboTracker t = new ComboTracker();
        t.damaged(ZOMBIE, ME, ME, ME, 1000);
        t.damaged(ZOMBIE, ME, ME, ME, 1500);
        t.damaged(OTHER, ME, ME, ME, 2000);
        assertEquals(3, t.combo(2000));
    }

    @Test
    void endsAfterTimeout() {
        ComboTracker t = new ComboTracker();
        t.damaged(ZOMBIE, ME, ME, ME, 1000);
        assertEquals(1, t.combo(1000 + ComboTracker.TIMEOUT_MS));
        assertEquals(0, t.combo(1001 + ComboTracker.TIMEOUT_MS));
        t.damaged(ZOMBIE, ME, ME, ME, 5000);
        assertEquals(1, t.combo(5000));
    }

    @Test
    void gettingHitEndsIt() {
        ComboTracker t = new ComboTracker();
        t.damaged(ZOMBIE, ME, ME, ME, 1000);
        t.damaged(ZOMBIE, ME, ME, ME, 1200);
        t.damaged(ME, ZOMBIE, ZOMBIE, ME, 1300);
        assertEquals(0, t.combo(1300));
    }

    @Test
    void othersHitsAndArrowsDontCount() {
        ComboTracker t = new ComboTracker();
        t.damaged(ZOMBIE, OTHER, OTHER, ME, 1000);
        t.damaged(ZOMBIE, ME, 55, ME, 1100); // your arrow: not melee
        assertEquals(0, t.combo(1100));
    }

    @Test
    void unattributedDamageCountsRightAfterYourAttack() {
        ComboTracker t = new ComboTracker();
        t.attacked(ZOMBIE, 1000);
        t.damaged(ZOMBIE, -1, -1, ME, 1100);
        assertEquals(1, t.combo(1100));
        // the same swing can't count twice
        t.damaged(ZOMBIE, -1, -1, ME, 1150);
        assertEquals(1, t.combo(1150));
        // too long after the swing, or another entity
        t.attacked(ZOMBIE, 2000);
        t.damaged(ZOMBIE, -1, -1, ME, 2000 + ComboTracker.ATTACK_WINDOW_MS + 1);
        t.attacked(ZOMBIE, 3000);
        t.damaged(OTHER, -1, -1, ME, 3010);
        assertEquals(1, t.combo(3010));
    }
}
