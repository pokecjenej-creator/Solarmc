package dev.rclient.mods;

/**
 * Combo counter: melee hits you landed in a row. A hit counts when the server reports damage to an entity that your
 * player dealt directly (or, when the server doesn't say who did it, to the entity you just attacked). Taking damage
 * yourself or {@link #TIMEOUT_MS} without a hit ends the combo. Only counts what already happened; never changes input.
 */
public final class ComboTracker {
    public static final long TIMEOUT_MS = 2000;
    /** An unattributed damage event this soon after your attack on the same entity counts as your hit. */
    public static final long ATTACK_WINDOW_MS = 600;

    private int combo, lastTarget = -1;
    private long lastHit = Long.MIN_VALUE / 2, lastAttack = Long.MIN_VALUE / 2;

    /** You swung at an entity (not yet a hit: the server decides). */
    public void attacked(int targetId, long now) {
        lastTarget = targetId;
        lastAttack = now;
    }

    /**
     * The server reported damage to {@code entityId}. {@code causeId}/{@code directId}: who caused it and what hit it
     * (-1 when unknown); {@code selfId}: your player's entity id.
     */
    public void damaged(int entityId, int causeId, int directId, int selfId, long now) {
        if (entityId == selfId) {
            combo = 0;
            return;
        }
        boolean mine = directId == selfId
                || (directId < 0 && (causeId < 0 || causeId == selfId) && entityId == lastTarget && now - lastAttack <= ATTACK_WINDOW_MS);
        if (!mine) return;
        if (now - lastHit > TIMEOUT_MS) combo = 0;
        combo++;
        lastHit = now;
        lastTarget = -1; // one swing, one hit
    }

    /** The combo now (0 once it timed out). */
    public int combo(long now) {
        return now - lastHit > TIMEOUT_MS ? 0 : combo;
    }

    public void reset() {
        combo = 0;
        lastTarget = -1;
    }
}
