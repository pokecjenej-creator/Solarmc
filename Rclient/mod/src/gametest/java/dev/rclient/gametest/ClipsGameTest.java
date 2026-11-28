package dev.rclient.gametest;

import dev.rclient.RClient;
import dev.rclient.clips.Clips;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Dev-only (not shipped): Solar Clips end to end on a real GPU. In a world, measures uncapped frame time with
 * recording off, at 720p30 and at 1080p60 (plus the render-thread time of the clip hook), saves a clip, checks it
 * with ffprobe, extracts one frame as an image, and screenshots the Clips screen. Results:
 * -Drclient.clipsBench (build/clips-bench.txt). Needs ffmpeg/ffprobe on PATH.
 */
public class ClipsGameTest implements FabricClientGameTest {
    private final List<String> report = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String only = System.getProperty("rclient.gametestOnly");
        if (only == null || only.isEmpty() || only.equals("clips")) {
            try {
                run(ctx);
            } finally {
                ctx.runOnClient(mc -> Clips.setEnabled(false));
                writeReport();
            }
        }
        dev.rclient.gui.solar.SolarTitleScreen.failed = true;
        ctx.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
        ctx.waitForScreen(net.minecraft.client.gui.screens.TitleScreen.class);
    }

    private void run(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            mc.options.framerateLimit().set(260); // unlimited
            mc.options.enableVsync().set(false);
            mc.getWindow().setWindowed(1920, 1080);
        });
        ctx.waitTicks(20);
        String size = ctx.computeOnClient(mc -> mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
        line("window " + size);
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            ctx.waitTicks(200); // chunks load
            warmUp(ctx, 1200); // JIT and chunk meshing settle (the first "off" run was ~30 % slower without this)

            ctx.runOnClient(mc -> {
                Clips.settings().quality = "720p30";
                Clips.settings().lengthSeconds = 15;
                Clips.setEnabled(true);
            });
            ctx.waitFor(mc -> Clips.recording() || Clips.status().contains("not found") || Clips.status().contains("No working"), 20 * 120);
            line("status: " + ctx.computeOnClient(mc -> Clips.status()));
            if (!ctx.computeOnClient(mc -> Clips.recording())) throw new AssertionError("recorder did not start: " + Clips.status());
            ctx.waitTicks(340); // > 15 s of footage
            ctx.takeScreenshot("clips-ingame");
            Path clip = saveClip(ctx);
            probe(clip, "720p30");

            ctx.runOnClient(mc -> Clips.benchMode = 1);
            variant(ctx, "720p30 capture only", "h264_nvenc", true, 2);
            ctx.runOnClient(mc -> Clips.benchMode = 0);
            variant(ctx, "720p30", "h264_nvenc", true, 2);
            variant(ctx, "1080p30", "h264_nvenc", true, 2);
            variant(ctx, "1080p60", "h264_nvenc", true, 2);

            ctx.runOnClient(mc -> {
                Clips.settings().quality = "1080p60";
                Clips.setEnabled(true);
            });
            ctx.waitFor(mc -> Clips.recording(), 20 * 60);
            ctx.waitTicks(340);
            Path clip2 = saveClip(ctx);
            probe(clip2, "1080p60");
            ctx.runOnClient(mc -> Clips.setEnabled(false));
            ctx.waitTicks(40);

            ctx.setScreen(() -> dev.rclient.gui.solar.SolarScreens.clips(null));
            ctx.waitTicks(20);
            ctx.takeScreenshot("clips-screen");
            ctx.setScreen(() -> null);
        }
    }

    private static final int ROUNDS = 4, ROUND_TICKS = 300;

    private void warmUp(ClientGameTestContext ctx, int ticks) {
        for (int i = 0; i < ticks / 20; i++) {
            ctx.runOnClient(mc -> mc.getFramerateLimitTracker().onInputReceived());
            ctx.waitTicks(20);
        }
    }

    /** Alternates recording off / on in 15 s rounds (so drift hits both equally) and reports the mean cost. */
    private void compare(ClientGameTestContext ctx, String quality) {
        double off = 0, on = 0, hook = 0, grab = 0;
        for (int r = 0; r < ROUNDS; r++) {
            ctx.runOnClient(mc -> Clips.setEnabled(false));
            ctx.waitTicks(20);
            if (r == 0) ctx.runOnClient(mc -> Clips.takeProfile());
            off += sample(ctx)[0];
            ctx.runOnClient(mc -> {
                Clips.settings().quality = quality.split(" ")[0];
                Clips.settingsChanged();
                Clips.setEnabled(true);
            });
            ctx.waitFor(mc -> Clips.recording(), 20 * 60);
            ctx.waitTicks(40);
            double[] s = sample(ctx);
            on += s[0];
            hook += s[1];
            grab += s[2];
        }
        long[] prof = ctx.computeOnClient(mc -> Clips.takeProfile());
        line(String.format("%-36s profile per round: blit %.1f ms, copy %.1f ms, map %.1f ms", quality,
                prof[0] / 1e6 / ROUNDS, prof[1] / 1e6 / ROUNDS, prof[2] / 1e6 / ROUNDS));
        off /= ROUNDS;
        on /= ROUNDS;
        line(String.format("%-36s off %6.1f fps, recording %6.1f fps -> cost %4.1f%% (render thread: %.0f µs/frame, %.0f µs per capture)",
                quality, off, on, 100 * (1 - on / off), hook / ROUNDS, grab / ROUNDS));
    }

    private void variant(ClientGameTestContext ctx, String label, String encoder, boolean lowPrio, int threads) {
        ctx.runOnClient(mc -> {
            Clips.forceEncoder(encoder);
            dev.rclient.clips.EncoderSession.lowPriority = lowPrio;
            dev.rclient.clips.Ffmpeg.threads = threads;
        });
        compare(ctx, label);
    }

    /** {fps, hook µs per frame} over one round. */
    private double[] sample(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> Clips.takeHookStats());
        long t0 = System.nanoTime();
        int f0 = ctx.computeOnClient(mc -> frames(mc));
        warmUp(ctx, ROUND_TICKS);
        int f1 = ctx.computeOnClient(mc -> frames(mc));
        long t1 = System.nanoTime();
        long[] hook = ctx.computeOnClient(mc -> Clips.takeHookStats());
        return new double[] {(f1 - f0) / ((t1 - t0) / 1e9), hook[0] == 0 ? 0 : hook[1] / 1000.0 / hook[0],
                hook[2] == 0 ? 0 : hook[3] / 1000.0 / hook[2]};
    }

    private static int frames(Minecraft mc) {
        return dev.rclient.gametest.FrameCounter.frames;
    }

    private Path saveClip(ClientGameTestContext ctx) {
        List<Path> before = ctx.computeOnClient(mc -> Clips.list());
        ctx.runOnClient(mc -> Clips.saveClip());
        ctx.waitFor(mc -> !Clips.saving() && Clips.list().size() > before.size(), 20 * 60);
        Path clip = ctx.computeOnClient(mc -> Clips.list().get(0));
        try {
            line("saved " + clip.getFileName() + " (" + Files.size(clip) / 1024 + " KB)");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        return clip;
    }

    private void probe(Path clip, String label) {
        String info = exec(List.of("ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries",
                "stream=codec_name,width,height,avg_frame_rate:format=duration", "-of", "compact=p=0:nk=0", clip.toString()));
        line("ffprobe " + label + ": " + info.replace('\n', ' ').trim());
        if (!info.contains("codec_name=h264")) throw new AssertionError("not an h264 clip: " + info);
        Path shots = Path.of("screenshots").toAbsolutePath();
        try {
            Files.createDirectories(shots);
        } catch (IOException ignored) {
            // ffmpeg reports it
        }
        exec(List.of("ffmpeg", "-v", "error", "-y", "-sseof", "-1", "-i", clip.toString(), "-frames:v", "1",
                shots.resolve("clip-frame-" + label + ".png").toString()));
    }

    private static String exec(List<String> cmd) {
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            p.waitFor(60, TimeUnit.SECONDS);
            return out;
        } catch (Exception e) {
            return "failed: " + e;
        }
    }

    private void line(String s) {
        RClient.LOG.info("[clips-test] {}", s);
        report.add(s);
    }

    private void writeReport() {
        String path = System.getProperty("rclient.clipsBench");
        if (path == null) return;
        try {
            Files.writeString(Path.of(path), String.join("\n", report) + "\n", StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // log has it
        }
    }
}
