package dev.rclient.clips;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ClipsLogicTest {
    @Test
    void encodersKeepPreferenceOrder() {
        String out = """
                Encoders:
                 V..... = Video
                 ------
                 V....D libx264              libx264 H.264 / AVC / MPEG-4 AVC (codec h264)
                 V....D mpeg4                MPEG-4 part 2
                 V....D h264_mf              H264 via MediaFoundation (codec h264)
                 V....D h264_nvenc           NVIDIA NVENC H.264 encoder (codec h264)
                 A....D aac                  AAC (Advanced Audio Coding)
                """;
        assertEquals(List.of("h264_nvenc", "h264_mf", "mpeg4"), Ffmpeg.parseEncoders(out));
    }

    @Test
    void libx264IsNeverPicked() {
        assertTrue(Ffmpeg.parseEncoders(" V....D libx264  x264").isEmpty());
    }

    @Test
    void recordArgsSegmentAndFlip() {
        List<String> a = Ffmpeg.recordArgs(Path.of("ffmpeg"), "h264_nvenc", 1280, 720, 30, 6, true, Path.of("buf"), 18);
        String s = String.join(" ", a);
        assertTrue(s.contains("-s 1280x720"));
        assertTrue(s.contains("-framerate 30"));
        assertTrue(s.contains("-vf vflip"));
        assertTrue(s.contains("-c:v h264_nvenc"));
        assertTrue(s.contains("-segment_time 2"));
        assertTrue(s.contains("-segment_wrap 18"));
        assertEquals(1, s.split("-pix_fmt", -1).length - 1, "NVENC takes RGBA directly (only the input format is set)");
        assertTrue(s.contains("-forced-idr 1"), "the segmenter only splits on IDR frames");
        assertTrue(s.contains("-g 60"));
        String noFlip = String.join(" ", Ffmpeg.recordArgs(Path.of("ffmpeg"), "h264_mf", 1280, 720, 30, 6, false, Path.of("buf"), 18));
        assertFalse(noFlip.contains("vflip"));
        assertTrue(noFlip.contains("-pix_fmt nv12"));
    }

    @Test
    void slowGameRepeatsFramesToStayRealTime() {
        FrameClock clock = new FrameClock(30);
        long t = 1_000_000_000L;
        int total = 0;
        for (int i = 0; i <= 10; i++) total += clock.framesToWrite(t + i * 100_000_000L); // 10 calls a second for 1 s
        assertEquals(31, total); // frames 0..30 at 30 fps over exactly 1 s
    }

    @Test
    void longStallSkipsAheadInsteadOfBursting() {
        FrameClock clock = new FrameClock(30);
        assertEquals(1, clock.framesToWrite(0));
        assertEquals(1, clock.framesToWrite(5_000_000_000L));
    }

    @Test
    void captureIsLimitedToFps() {
        FrameClock clock = new FrameClock(30);
        int captured = 0;
        for (long t = 0; t < 1_000_000_000L; t += 4_166_667L) if (clock.due(t)) captured++; // a 240 fps game
        assertTrue(captured >= 29 && captured <= 31, "captured " + captured);
    }

    @Test
    void pickSegmentsSkipsNewestAndEmpty() {
        List<ClipSaver.Segment> segs = new ArrayList<>();
        for (int i = 0; i < 20; i++) segs.add(new ClipSaver.Segment(Path.of("seg" + i), 1000L + i, i == 5 ? 0 : 100));
        List<ClipSaver.Segment> picked = ClipSaver.pickSegments(segs, 30);
        assertEquals(15, picked.size());
        assertEquals(Path.of("seg18"), picked.get(picked.size() - 1).path());
        assertEquals(Path.of("seg3"), picked.get(0).path()); // seg5 is empty, so one older segment fills in
    }

    @Test
    void nothingToSaveBeforeTheFirstSegmentIsDone() {
        assertTrue(ClipSaver.pickSegments(List.of(new ClipSaver.Segment(Path.of("seg0"), 1, 100)), 30).isEmpty());
        assertTrue(ClipSaver.pickSegments(List.of(), 30).isEmpty());
    }

    @Test
    void settingsDefaults() {
        ClipSettings s = ClipSettings.load(Path.of("does-not-exist", "x.json"));
        assertFalse(s.enabled);
        assertEquals(720, s.height());
        assertEquals(30, s.fps());
        assertEquals(30, s.length());
    }
}
