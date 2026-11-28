package dev.rclient.clips;

/**
 * Real-time pacing for a constant-frame-rate stream. The capture side asks {@link #due} (capture at most fps
 * frames a second); the writer side asks {@link #framesToWrite} how many frames the stream needs now, so a game
 * running below the clip fps repeats frames and the clip still plays at real speed.
 */
public final class FrameClock {
    private final long period;
    private final int fps;
    private long start = -1;
    private long written;
    private long nextCapture = Long.MIN_VALUE;

    public FrameClock(int fps) {
        this.fps = fps;
        this.period = 1_000_000_000L / fps;
    }

    public long periodNanos() {
        return period;
    }

    /** True when the game should capture a frame now (render thread). */
    public boolean due(long now) {
        if (nextCapture == Long.MIN_VALUE || now >= nextCapture) {
            // don't build up a backlog after a stall: the next one is one period from now at the latest
            nextCapture = Math.max(nextCapture == Long.MIN_VALUE ? now : nextCapture, now - period) + period;
            return true;
        }
        return false;
    }

    /** Frames the stream should get now to stay real-time (writer thread). Never more than one second's worth. */
    public int framesToWrite(long now) {
        if (start < 0) {
            start = now;
            written = 0;
        }
        long target = (now - start) / period + 1;
        long n = target - written;
        if (n > fps) {
            // long stall (e.g. a loading screen froze the writer): skip ahead instead of a burst of repeats
            written = target - 1;
            n = 1;
        }
        if (n <= 0) return 0;
        written += n;
        return (int) n;
    }
}
