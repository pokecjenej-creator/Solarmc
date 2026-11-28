package dev.rclient.clips;

import com.mojang.blaze3d.pipeline.RenderTarget;

import java.nio.ByteBuffer;

/** Downscales finished frames on the GPU and reads them back without stalling. All methods: render thread. */
interface FrameGrabber {
    /** Receives a mapped frame; returns false to drop it. {@code release} may be called from any thread. */
    interface Sink {
        boolean offer(ByteBuffer frame, Runnable release);
    }

    /** Starts reading this frame back into a free slot (skipped if all slots are busy). */
    void grab(RenderTarget source);

    /** Delivers finished readbacks to the sink and recycles released slots. Call once per frame. */
    void pump();

    void close();

    static FrameGrabber create(int width, int height, Sink sink) {
        //? if >=1.21.6 {
        /*return new GpuGrabber(width, height, sink);
        *///?} else {
        return new GlGrabber(width, height, sink);
        //?}
    }
}
