package dev.rclient.clips;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * One running ffmpeg process plus the writer thread that feeds it. The render thread {@link #offer}s mapped GPU
 * memory and never waits: the writer copies the frame into its own buffer, hands the memory back through the
 * release callback, and writes frames at the clip's real-time rate (repeating the last one when the game is
 * slower than the clip fps).
 */
public final class EncoderSession implements AutoCloseable {
    private record Pending(ByteBuffer data, Runnable release) {}

    public final int width, height, fps;
    private final int frameBytes;
    private final Process process;
    private final WritableByteChannel stdin;
    private final AtomicReference<Pending> slot = new AtomicReference<>();
    private final Thread writer;
    private final Consumer<String> onFailure;
    private volatile boolean running = true;
    private volatile long framesWritten;

    public EncoderSession(List<String> cmd, int width, int height, int fps, Path log, Consumer<String> onFailure) throws IOException {
        this.width = width;
        this.height = height;
        this.fps = fps;
        this.frameBytes = width * height * 4;
        this.onFailure = onFailure;
        ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(log.toFile());
        this.process = pb.start();
        OutputStream out = process.getOutputStream();
        this.stdin = Channels.newChannel(out);
        this.writer = new Thread(this::writeLoop, "Solar clips writer");
        writer.setDaemon(true);
        writer.setPriority(Thread.NORM_PRIORITY - 1);
        writer.start();
    }

    /** Hands a frame (exactly width*height*4 bytes) to the writer. False if it is still busy: drop the frame. */
    public boolean offer(ByteBuffer data, Runnable release) {
        if (!running || data.remaining() < frameBytes) return false;
        return slot.compareAndSet(null, new Pending(data, release));
    }

    public boolean alive() {
        return running && process.isAlive();
    }

    public long framesWritten() {
        return framesWritten;
    }

    private void writeLoop() {
        ByteBuffer last = ByteBuffer.allocateDirect(frameBytes);
        boolean haveFrame = false;
        FrameClock clock = new FrameClock(fps);
        try {
            while (running) {
                Pending p = slot.getAndSet(null);
                if (p != null) {
                    try {
                        ByteBuffer src = p.data().duplicate();
                        src.limit(src.position() + frameBytes);
                        last.clear();
                        last.put(src);
                        last.flip();
                        haveFrame = true;
                    } finally {
                        p.release().run();
                    }
                }
                if (haveFrame) {
                    int n = clock.framesToWrite(System.nanoTime());
                    for (int i = 0; i < n; i++) {
                        last.rewind();
                        while (last.hasRemaining()) stdin.write(last);
                        framesWritten++;
                    }
                }
                if (!process.isAlive()) throw new IOException("ffmpeg exited with code " + process.exitValue());
                // wake a few times per frame so a new frame is picked up quickly
                Thread.sleep(Math.max(1, clock.periodNanos() / 4_000_000L));
            }
        } catch (InterruptedException ignored) {
            // closing
        } catch (IOException e) {
            if (running) {
                running = false;
                onFailure.accept(e.getMessage());
            }
        } finally {
            Pending p = slot.getAndSet(null);
            if (p != null) p.release().run();
        }
    }

    /** Stops the writer thread (quick). After this no mapped frame is read any more, so the GPU side may unmap. */
    public void stopWriter() {
        running = false;
        writer.interrupt();
        try {
            writer.join(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        Pending p = slot.getAndSet(null);
        if (p != null) p.release().run();
    }

    /** Stops the writer and lets ffmpeg finish the current segment (can take a moment: not on the render thread). */
    @Override
    public void close() {
        stopWriter();
        try {
            stdin.close();
        } catch (IOException ignored) {
            // already gone
        }
        try {
            if (!process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) process.destroyForcibly();
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
        }
    }
}
