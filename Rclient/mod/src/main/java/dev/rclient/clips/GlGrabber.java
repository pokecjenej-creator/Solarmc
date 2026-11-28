//? if <26.2 {
package dev.rclient.clips;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL32;

import java.nio.ByteBuffer;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Up to 26.1 (OpenGL only): scaled glBlitFramebuffer into our own framebuffer, glReadPixels into one of three
 * pixel-pack buffers, mapped once its fence has signalled; never waits on the GPU. Also used on 1.21.6-26.1 instead of Blaze3D's
 * copyTextureToBuffer, which checks glGetError around the read and cost ~2.4 ms of render thread per capture.
 */
final class GlGrabber implements FrameGrabber {
    private static final int FREE = 0, COPYING = 1, MAPPED = 2;

    private final int width, height, bytes;
    private final Sink sink;
    private final int readFbo, drawFbo, texture;
    private final int[] pbo = new int[3];
    private final long[] fence = new long[3];
    private final int[] state = new int[3];
    private final ConcurrentLinkedQueue<Integer> released = new ConcurrentLinkedQueue<>();
    private int attachedSource = -1;
    private long frame;
    private final long[] order = new long[3];
    private boolean closed;

    GlGrabber(int width, int height, Sink sink) {
        this.width = width;
        this.height = height;
        this.bytes = width * height * 4;
        this.sink = sink;
        int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevPack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
        texture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
        readFbo = GL30.glGenFramebuffers();
        drawFbo = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
        GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
        for (int i = 0; i < 3; i++) {
            pbo[i] = GL15.glGenBuffers();
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[i]);
            GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER, bytes, GL15.GL_STREAM_READ);
        }
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, prevPack);
    }

    /**
     * No glGet/glIsEnabled here: with NVIDIA's threaded driver every query waits for the driver thread (measured:
     * ~0.3 ms per capture). Framebuffers are bound through Minecraft's state cache; the pack buffer is left at 0,
     * which is what Minecraft expects (it binds its own before every readback). The scissor test is switched off
     * through Minecraft's cache too.
     */
    @Override
    public void grab(RenderTarget source) {
        if (closed) return;
        int slot = -1;
        for (int i = 0; i < 3; i++) if (state[i] == FREE) { slot = i; break; }
        if (slot < 0) return;
        int srcTex = GpuApi.colorTextureId(source);
        long t0 = System.nanoTime();
        GpuApi.disableScissor(); // left on by the last GUI pass; it would clip the blit
        GpuApi.bindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
        if (srcTex != attachedSource) {
            GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, srcTex, 0);
            attachedSource = srcTex;
        }
        GpuApi.bindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
        GL30.glBlitFramebuffer(0, 0, source.width, source.height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        Clips.profile[0] += System.nanoTime() - t0;
        t0 = System.nanoTime();
        GpuApi.bindFramebuffer(GL30.GL_READ_FRAMEBUFFER, drawFbo);
        // Minecraft leaves PACK_ROW_LENGTH at its last readback's width (it sets all of these before each of its own)
        GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[slot]);
        GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
        fence[slot] = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        GpuApi.bindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
        GpuApi.bindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);
        state[slot] = COPYING;
        order[slot] = frame;
        Clips.profile[1] += System.nanoTime() - t0;
    }

    @Override
    public void pump() {
        if (closed) return;
        frame++;
        for (Integer i; (i = released.poll()) != null; ) unmap(i);
        // only look at the oldest readback, and only once it is a few frames old (a fence query is a driver round
        // trip too, so not every frame for every slot)
        int slot = -1;
        for (int i = 0; i < 3; i++) {
            if (state[i] == COPYING && (slot < 0 || order[i] < order[slot])) slot = i;
        }
        if (slot < 0 || frame - order[slot] < 2) return;
        int r = GL32.glClientWaitSync(fence[slot], 0, 0L);
        if (r != GL32.GL_ALREADY_SIGNALED && r != GL32.GL_CONDITION_SATISFIED) return;
        GL32.glDeleteSync(fence[slot]);
        fence[slot] = 0;
        long m0 = System.nanoTime();
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[slot]);
        ByteBuffer data = GL30.glMapBufferRange(GL21.GL_PIXEL_PACK_BUFFER, 0, bytes, GL30.GL_MAP_READ_BIT);
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
        Clips.profile[2] += System.nanoTime() - m0;
        if (data == null) {
            state[slot] = FREE;
            return;
        }
        state[slot] = MAPPED;
        int s = slot;
        if (!sink.offer(data, () -> released.add(s))) unmap(slot);
    }

    private void drop(int slot) {
        if (fence[slot] != 0) GL32.glDeleteSync(fence[slot]);
        fence[slot] = 0;
        state[slot] = FREE;
    }

    private void unmap(int slot) {
        if (state[slot] == MAPPED) {
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[slot]);
            GL15.glUnmapBuffer(GL21.GL_PIXEL_PACK_BUFFER);
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
        }
        state[slot] = FREE;
    }

    /** Only call after the encoder's writer stopped (it may be reading mapped memory). */
    @Override
    public void close() {
        if (closed) return;
        released.clear();
        for (int i = 0; i < 3; i++) {
            if (state[i] == MAPPED) unmap(i);
            else drop(i);
            GL15.glDeleteBuffers(pbo[i]);
        }
        closed = true;
        GL30.glDeleteFramebuffers(readFbo);
        GL30.glDeleteFramebuffers(drawFbo);
        GL11.glDeleteTextures(texture);
    }
}
//?}
