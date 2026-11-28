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
    private static final int FRAMES = 900;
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

            double off1 = measure(ctx, "off");

            ctx.runOnClient(mc -> {
                Clips.settings().quality = "720p30";
                Clips.settings().lengthSeconds = 15;
                Clips.setEnabled(true);
            });
            ctx.waitFor(mc -> Clips.recording() || Clips.status().contains("not found") || Clips.status().contains("No working"), 20 * 120);
            line("status: " + ctx.computeOnClient(mc -> Clips.status()));
            if (!ctx.computeOnClient(mc -> Clips.recording())) throw new AssertionError("recorder did not start: " + Clips.status());
            ctx.waitTicks(60);
            double on720 = measure(ctx, "720p30");
            long written = ctx.computeOnClient(mc -> Clips.framesWritten());
            line("frames written to the encoder so far: " + written);

            ctx.takeScreenshot("clips-ingame");
            Path clip = saveClip(ctx);
            probe(clip, "720p30");

            ctx.runOnClient(mc -> {
                Clips.settings().quality = "1080p60";
                Clips.settingsChanged();
            });
            ctx.waitTicks(120);
            double on1080 = measure(ctx, "1080p60");
            Path clip2 = saveClip(ctx);
            probe(clip2, "1080p60");

            ctx.runOnClient(mc -> Clips.setEnabled(false));
            ctx.waitTicks(60);
            double off2 = measure(ctx, "off again");
            double off = (off1 + off2) / 2;
            line(String.format("FPS cost: 720p30 %.1f%%, 1080p60 %.1f%% (uncapped, vs %.0f fps off)",
                    100 * (1 - on720 / off), 100 * (1 - on1080 / off), off));

            ctx.setScreen(() -> dev.rclient.gui.solar.SolarScreens.clips(null));
            ctx.waitTicks(20);
            ctx.takeScreenshot("clips-screen");
            ctx.setScreen(() -> null);
        }
    }

    /** Uncapped FPS over FRAMES client frames (wall clock), plus the clip hook's render-thread time per frame. */
    private double measure(ClientGameTestContext ctx, String label) {
        ctx.runOnClient(mc -> Clips.takeHookStats());
        long t0 = System.nanoTime();
        int f0 = ctx.computeOnClient(mc -> frames(mc));
        ctx.waitTicks(FRAMES);
        int f1 = ctx.computeOnClient(mc -> frames(mc));
        long t1 = System.nanoTime();
        long[] hook = ctx.computeOnClient(mc -> Clips.takeHookStats());
        int frames = f1 - f0 > 0 ? f1 - f0 : FRAMES;
        double fps = frames / ((t1 - t0) / 1e9);
        double hookUs = hook[0] == 0 ? 0 : hook[1] / 1000.0 / hook[0];
        line(String.format("%-10s %7.1f fps  (%d frames in %.2f s; clip hook %.1f µs/frame)", label, fps, frames, (t1 - t0) / 1e9, hookUs));
        return fps;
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
