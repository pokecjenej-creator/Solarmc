package dev.rclient.mods;

/** The Stopwatch mod's clock: start, pause, carry on, reset. Plain Java with the time passed in (unit-tested). */
public final class StopwatchTimer {
    private long startedAt = -1, banked;

    public boolean running() { return startedAt >= 0; }

    /** Starts, or pauses when running. */
    public void toggle(long now) {
        if (running()) {
            banked += Math.max(0, now - startedAt);
            startedAt = -1;
        } else {
            startedAt = now;
        }
    }

    public void reset() {
        startedAt = -1;
        banked = 0;
    }

    public long elapsed(long now) {
        return banked + (running() ? Math.max(0, now - startedAt) : 0);
    }
}
