package dev.rclient.clips;

import com.mojang.blaze3d.pipeline.RenderTarget;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * 1.21.6+: Blaze3D (or renderpearl) readback, like vanilla's TracyFrameCapture: TRACY_BLIT into our texture, an
 * async copy into one of three buffers, mapped once the GPU signals it is done. The mapped memory goes straight to
 * the encoder's writer thread; it is unmapped here after the writer released it.
 */
final class GpuGrabber implements FrameGrabber {
    private static final int FREE = 0, COPYING = 1, MAPPED = 2;

    private static final class Slot {
        final Object buffer;
        int state = FREE;
        GpuApi.Mapped mapped;

        Slot(Object buffer) { this.buffer = buffer; }
    }

    private final Sink sink;
    private final Object texture, view;
    private final Slot[] slots = new Slot[3];
    private final ConcurrentLinkedQueue<Slot> released = new ConcurrentLinkedQueue<>();
    private boolean closed;

    GpuGrabber(int width, int height, Sink sink) {
        this.sink = sink;
        this.texture = GpuApi.createTexture(width, height);
        this.view = GpuApi.createView(texture);
        for (int i = 0; i < slots.length; i++) slots[i] = new Slot(GpuApi.createBuffer(width * height * 4));
    }

    @Override
    public void grab(RenderTarget source) {
        if (closed) return;
        for (Slot s : slots) {
            if (s.state == FREE) {
                s.state = COPYING;
                long t0 = System.nanoTime();
                GpuApi.blit(source, view);
                long t1 = System.nanoTime();
                GpuApi.copyToBuffer(texture, s.buffer, () -> copied(s));
                Clips.profile[0] += t1 - t0;
                Clips.profile[1] += System.nanoTime() - t1;
                return;
            }
        }
    }

    private void copied(Slot s) {
        if (closed) {
            s.state = FREE;
            return;
        }
        long t0 = System.nanoTime();
        s.mapped = GpuApi.map(s.buffer);
        Clips.profile[2] += System.nanoTime() - t0;
        s.state = MAPPED;
        if (!sink.offer(s.mapped.data(), () -> released.add(s))) unmap(s);
    }

    private void unmap(Slot s) {
        if (s.mapped != null) GpuApi.close(s.mapped.view());
        s.mapped = null;
        s.state = FREE;
    }

    @Override
    public void pump() {
        for (Slot s; (s = released.poll()) != null; ) unmap(s);
    }

    /** Only call after the encoder's writer stopped (it may be reading mapped memory). */
    @Override
    public void close() {
        if (closed) return;
        closed = true;
        released.clear();
        for (Slot s : slots) {
            unmap(s);
            GpuApi.close(s.buffer);
        }
        GpuApi.close(view);
        GpuApi.close(texture);
    }
}
