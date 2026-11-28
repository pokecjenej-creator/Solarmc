package dev.rclient.mods;

import java.util.ArrayDeque;

/** Clicks in the last second, for the CPS and Keystrokes widgets. Counting only: input is never changed. */
public final class ClickCounter {
    public static final ClickCounter LEFT = new ClickCounter(), RIGHT = new ClickCounter();

    private final ArrayDeque<Long> times = new ArrayDeque<>();

    public synchronized void click(long nowMs) {
        times.addLast(nowMs);
        prune(nowMs);
    }

    public synchronized int cps(long nowMs) {
        prune(nowMs);
        return times.size();
    }

    private void prune(long nowMs) {
        while (!times.isEmpty() && times.peekFirst() <= nowMs - 1000) times.removeFirst();
    }
}
