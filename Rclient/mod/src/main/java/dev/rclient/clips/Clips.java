package dev.rclient.clips;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.InputConstants;
import dev.rclient.RClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Solar Clips: instant replay. While recording is on, finished frames are downscaled and read back on the GPU
 * (FrameGrabber), encoded by an external ffmpeg into 2 s segments (EncoderSession), and the clip key (F8) joins
 * the newest ones into an mp4 in .minecraft/solar-clips (ClipSaver).
 */
public final class Clips {
    private Clips() {}

    /** GLFW key code of F8 (not imported: newer versions moved GLFW out of reach). */
    private static final int KEY_F8 = 297;
    private static final int MAX_FAILURES = 3;

    private static ClipSettings settings;
    private static KeyMapping key;
    private static volatile Optional<Path> ffmpeg = Optional.empty();
    private static volatile String encoder;
    private static volatile boolean probing, probed;
    private static volatile String status = "Recording is off.";
    private static volatile boolean saving;
    private static volatile String failure;
    private static int failures;
    private static long retryAt;

    private static EncoderSession session;
    private static FrameGrabber grabber;
    private static FrameClock clock;
    private static String sessionKey;

    public static void init() {
        settings = ClipSettings.load(FabricLoader.getInstance().getConfigDir().resolve("rclient-clips.json"));
        //? if >=26.1 {
        /*key = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.rclient.clip", InputConstants.Type.KEYSYM, KEY_F8, KeyMapping.Category.MISC));
        *///?} elif >=1.21.9 {
        /*key = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.rclient.clip", InputConstants.Type.KEYSYM, KEY_F8, KeyMapping.Category.MISC));
        *///?} else {
        key = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.rclient.clip", InputConstants.Type.KEYSYM, KEY_F8, "key.categories.misc"));
        //?}
        cleanBuffer();
        if (settings.enabled) probeAsync();
    }

    public static ClipSettings settings() {
        return settings;
    }

    public static Path clipsDir() {
        return FabricLoader.getInstance().getGameDir().resolve("solar-clips");
    }

    static Path bufferDir() {
        return clipsDir().resolve(".buffer");
    }

    /** One line for the Clips screen. */
    public static String status() {
        return status;
    }

    /** True while the frame hook has work: recording on, or a recorder still to stop. */
    public static boolean active() {
        return settings != null && (settings.enabled || session != null);
    }

    public static boolean recording() {
        return session != null && session.alive();
    }

    public static boolean saving() {
        return saving;
    }

    public static Optional<String> encoder() {
        return Optional.ofNullable(encoder);
    }

    public static void setEnabled(boolean on) {
        settings.enabled = on;
        settings.save();
        failures = 0;
        failure = null;
        if (on) probeAsync();
        else status = "Recording is off.";
    }

    /** Called after quality/length changed: the next frame restarts the recorder with the new settings. */
    public static void settingsChanged() {
        settings.save();
    }

    private static void probeAsync() {
        if (probing || probed) {
            if (probed) status = describeReady();
            return;
        }
        probing = true;
        status = "Looking for a video encoder…";
        Thread t = new Thread(() -> {
            try {
                ffmpeg = Ffmpeg.locate(FabricLoader.getInstance().getGameDir());
                if (ffmpeg.isEmpty()) {
                    status = "ffmpeg not found: Solar needs it to record clips.";
                    return;
                }
                String forced = settings.encoder;
                encoder = "auto".equals(forced) ? Ffmpeg.probe(ffmpeg.get()).orElse(null)
                        : Ffmpeg.works(ffmpeg.get(), forced) ? forced : null;
                status = encoder == null ? "No working video encoder found." : describeReady();
                RClient.LOG.info("Solar Clips: ffmpeg {} encoder {}", ffmpeg.get(), encoder);
            } finally {
                probed = true;
                probing = false;
            }
        }, "Solar clips probe");
        t.setDaemon(true);
        t.start();
    }

    private static String describeReady() {
        if (encoder == null) return ffmpeg.isEmpty() ? "ffmpeg not found: Solar needs it to record clips." : "No working video encoder found.";
        return "Recording " + settings.quality + " with " + encoderName(encoder) + ".";
    }

    public static String encoderName(String e) {
        return switch (e) {
            case "h264_nvenc" -> "NVIDIA NVENC";
            case "h264_amf" -> "AMD AMF";
            case "h264_qsv" -> "Intel Quick Sync";
            case "h264_mf" -> "Windows Media Foundation";
            case "h264_videotoolbox" -> "Apple VideoToolbox";
            default -> e + " (CPU)";
        };
    }

    /** Render thread, once per frame, after the GUI was drawn and before the frame is shown. */
    public static void onFrameEnd(RenderTarget target) {
        if (settings == null || target == null) return;
        long t0 = System.nanoTime();
        try {
            if (grabber != null) grabber.pump();
            String fail = failure;
            if (fail != null) {
                failure = null;
                stop();
                failures++;
                status = "Recorder stopped: " + fail;
                RClient.LOG.warn("Solar Clips: ffmpeg stopped ({})", fail);
                retryAt = System.nanoTime() + 5_000_000_000L;
            }
            if (!settings.enabled || encoder == null || ffmpeg.isEmpty() || failures >= MAX_FAILURES) {
                if (session != null) stop();
                return;
            }
            int h = Math.min(settings.height(), target.height) & ~1;
            int w = (int) Math.round((double) target.width * h / Math.max(1, target.height)) & ~1;
            if (w < 64 || h < 64) return;
            String want = w + "x" + h + "@" + settings.fps() + "/" + settings.length() + "/" + settings.bitrateMbps() + "/" + encoder;
            if (session == null || !want.equals(sessionKey)) {
                if (System.nanoTime() < retryAt) return;
                stop();
                start(w, h, want);
            }
            if (grabber != null && benchMode != 2 && clock.due(System.nanoTime())) {
                long g0 = System.nanoTime();
                grabber.grab(target);
                grabNanos += System.nanoTime() - g0;
                grabCalls++;
            }
        } catch (Throwable t) {
            RClient.LOG.error("Solar Clips: capture failed, recording turned off", t);
            stop();
            failures = MAX_FAILURES;
            status = "Recording failed: " + t.getClass().getSimpleName();
        } finally {
            hookNanos += System.nanoTime() - t0;
            hookCalls++;
        }
    }

    private static long hookNanos, hookCalls, grabNanos, grabCalls;
    /** Dev game test only: 0 normal, 1 capture but drop frames, 2 encode a fixed frame without capturing,
     * 3 copy on the render thread and unmap at once. */
    public static volatile int benchMode;

    /** Dev game test only: use this encoder from now on (restarts the recorder). */
    public static void forceEncoder(String e) {
        encoder = e;
        status = describeReady();
    }
    /** Dev profiling (nanos): blit, copy submit, map. */
    static final long[] profile = new long[3];

    /** {blit, copy, map} nanos since the last call (dev game test). */
    public static long[] takeProfile() {
        long[] r = profile.clone();
        java.util.Arrays.fill(profile, 0);
        return r;
    }

    /** Render-thread time in the clip hook since the last call: {frames, nanos, captures, capture nanos} (dev game test). */
    public static long[] takeHookStats() {
        long[] r = {hookCalls, hookNanos, grabCalls, grabNanos};
        hookCalls = hookNanos = grabCalls = grabNanos = 0;
        return r;
    }

    /** Frames written to the encoder by the current session (dev game test). */
    public static long framesWritten() {
        return session == null ? 0 : session.framesWritten();
    }

    private static void start(int w, int h, String key) {
        try {
            cleanBuffer();
            Files.createDirectories(bufferDir());
            int wrap = settings.length() / Ffmpeg.SEGMENT_SECONDS + 3;
            List<String> cmd = Ffmpeg.recordArgs(ffmpeg.get(), encoder, w, h, settings.fps(), settings.bitrateMbps(),
                    false, bufferDir(), wrap); // EncoderSession flips the rows
            session = new EncoderSession(cmd, w, h, settings.fps(), clipsDir().resolve("ffmpeg.log"), msg -> failure = msg);
            EncoderSession enc = session;
            FrameGrabber.Sink sink = benchMode == 1 ? (frame, release) -> false : enc::offer;
            if (benchMode == 3) {
                byte[] copy = new byte[w * h * 4];
                java.nio.ByteBuffer heap = java.nio.ByteBuffer.wrap(copy);
                sink = (frame, release) -> {
                    frame.get(frame.position(), copy, 0, copy.length);
                    release.run();
                    return enc.offer(heap, () -> {});
                };
            }
            grabber = FrameGrabber.create(w, h, sink);
            if (benchMode == 2) enc.offer(java.nio.ByteBuffer.allocateDirect(w * h * 4), () -> {});
            clock = new FrameClock(settings.fps());
            sessionKey = key;
            status = describeReady();
        } catch (IOException e) {
            failure = e.getMessage();
        }
    }

    private static void stop() {
        EncoderSession s = session;
        session = null;
        sessionKey = null;
        if (s != null) s.stopWriter(); // after this nothing reads mapped GPU memory
        if (grabber != null) grabber.close();
        grabber = null;
        if (s != null) {
            Thread t = new Thread(s::close, "Solar clips stop");
            t.setDaemon(true);
            t.start();
        }
    }

    public static void tick(Minecraft mc) {
        if (key == null) return;
        while (key.consumeClick()) saveClip();
    }

    /** The clip key: saves the last N seconds. Feedback goes to the action bar. */
    public static void saveClip() {
        if (!settings.enabled) {
            notify("Clips are off: turn them on in Solar › Clips.");
            return;
        }
        if (!recording()) {
            notify(status);
            return;
        }
        if (saving) return;
        saving = true;
        Path ff = ffmpeg.orElseThrow();
        int length = settings.length();
        Thread t = new Thread(() -> {
            String msg;
            try {
                Path out = ClipSaver.save(ff, bufferDir(), clipsDir(), length);
                msg = "Clip saved: " + out.getFileName();
                RClient.LOG.info("Solar Clips: saved {}", out);
            } catch (IllegalStateException e) {
                msg = "Nothing to save yet: give it a few seconds.";
            } catch (Exception e) {
                msg = "Couldn't save the clip: " + e.getMessage();
                RClient.LOG.warn("Solar Clips: save failed", e);
            } finally {
                saving = false;
            }
            String text = msg;
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> notify(text));
        }, "Solar clips save");
        t.setDaemon(true);
        t.start();
    }

    static void notify(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        //? if >=26.1 {
        /*mc.player.sendOverlayMessage(Component.literal(text));
        *///?} else {
        mc.player.displayClientMessage(Component.literal(text), true);
        //?}
    }

    private static void cleanBuffer() {
        Path dir = bufferDir();
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> files = Files.list(dir)) {
            files.forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // still held by an old ffmpeg: overwritten later
                }
            });
        } catch (IOException ignored) {
            // nothing to clean
        }
    }

    /** Saved clips, newest first. */
    public static List<Path> list() {
        Path dir = clipsDir();
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".mp4"))
                    .sorted((a, b) -> Long.compare(modified(b), modified(a)))
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    static long modified(Path p) {
        try {
            return Files.getLastModifiedTime(p).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }
}
