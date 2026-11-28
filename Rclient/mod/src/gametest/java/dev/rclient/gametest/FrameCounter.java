package dev.rclient.gametest;

/** Frames the client has started (counted by FrameCounterMixin), for the clips FPS measurement. */
public final class FrameCounter {
    private FrameCounter() {}

    public static volatile int frames;
}
