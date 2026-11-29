package dev.rclient.clips;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * The external ffmpeg encoder: finding it, picking a hardware H.264 encoder, and the command lines. Solar never
 * links ffmpeg; it runs it as a separate process (an LGPL build without libx264 is what the launcher ships).
 */
public final class Ffmpeg {
    private Ffmpeg() {}

    /** Preferred encoders, best first: GPU encoders, then the OS encoder, then CPU fallbacks. */
    public static final List<String> PREFERRED = List.of(
            "h264_nvenc", "h264_amf", "h264_qsv", "h264_mf", "h264_videotoolbox", "libopenh264", "mpeg4");

    public static final String SEGMENT_PREFIX = "seg";
    public static final int SEGMENT_SECONDS = 2;
    /** Decoder/encoder threads for the recorder (few: the game needs the cores; hardware encoders don't need them). */
    static final int THREADS = 2;

    /** The encoders of {@link #PREFERRED} that `ffmpeg -encoders` lists, in preference order. */
    public static List<String> parseEncoders(String encodersOutput) {
        List<String> listed = new ArrayList<>();
        for (String line : encodersOutput.split("\\R")) {
            String[] parts = line.trim().split("\\s+");
            // " V....D h264_nvenc   NVIDIA NVENC H.264 encoder (codec h264)"
            if (parts.length >= 2 && parts[0].length() == 6 && parts[0].charAt(0) == 'V') listed.add(parts[1]);
        }
        List<String> out = new ArrayList<>();
        for (String e : PREFERRED) if (listed.contains(e)) out.add(e);
        return out;
    }

    /** First ffmpeg found: -Dsolar.ffmpeg, the launcher's copy, the game folder's copy, then PATH. */
    public static Optional<Path> locate(Path gameDir) {
        String exe = isWindows() ? "ffmpeg.exe" : "ffmpeg";
        List<Path> candidates = new ArrayList<>();
        String prop = System.getProperty("solar.ffmpeg");
        if (prop != null && !prop.isBlank()) candidates.add(Path.of(prop));
        String launcher = System.getProperty("solar.launcherDir");
        if (launcher != null && !launcher.isBlank()) candidates.add(Path.of(launcher, "ffmpeg", exe));
        // where the launcher installs it (<data dir>/ffmpeg), also when it didn't pass -Dsolar.ffmpeg
        for (Path base : appDataDirs()) {
            for (String app : List.of("Rclient", "Rclient-dev")) candidates.add(base.resolve("LilReaper6").resolve(app).resolve("ffmpeg").resolve(exe));
        }
        if (gameDir != null) candidates.add(gameDir.resolve("solar").resolve("ffmpeg").resolve(exe));
        String path = System.getenv("PATH");
        if (path != null) {
            for (String dir : path.split(java.io.File.pathSeparator)) {
                if (!dir.isBlank()) {
                    try {
                        candidates.add(Path.of(dir.trim(), exe));
                    } catch (Exception ignored) {
                        // malformed PATH entry
                    }
                }
            }
        }
        for (Path p : candidates) if (Files.isRegularFile(p)) return Optional.of(p);
        return Optional.empty();
    }

    /** The launcher's data folders' parents, as in LauncherAccounts (Windows, Linux, macOS). */
    private static List<Path> appDataDirs() {
        List<Path> dirs = new ArrayList<>();
        String appData = System.getenv("APPDATA");
        if (appData != null) dirs.add(Path.of(appData));
        String xdg = System.getenv("XDG_DATA_HOME");
        if (xdg != null) dirs.add(Path.of(xdg));
        String home = System.getProperty("user.home");
        dirs.add(Path.of(home, ".local", "share"));
        dirs.add(Path.of(home, "Library", "Application Support"));
        return dirs;
    }

    /** Lists the usable encoders and test-encodes a few frames with each until one works. */
    public static Optional<String> probe(Path ffmpeg) {
        String listed;
        try {
            listed = run(List.of(ffmpeg.toString(), "-hide_banner", "-encoders"), 20);
        } catch (IOException e) {
            return Optional.empty();
        }
        for (String encoder : parseEncoders(listed)) {
            if (works(ffmpeg, encoder)) return Optional.of(encoder);
        }
        return Optional.empty();
    }

    static boolean works(Path ffmpeg, String encoder) {
        List<String> cmd = new ArrayList<>(List.of(ffmpeg.toString(), "-hide_banner", "-loglevel", "error",
                "-f", "lavfi", "-i", "color=c=black:s=320x180:r=30", "-frames:v", "5", "-c:v", encoder));
        cmd.addAll(encoderOptions(encoder, 2));
        String pix = pixelFormat(encoder);
        if (pix != null) cmd.addAll(List.of("-pix_fmt", pix));
        cmd.addAll(List.of("-f", "null", "-"));
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!p.waitFor(20, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Raw RGBA frames on stdin (top-down rows; vflip only for bottom-up input) to rolling MPEG-TS segments of
     * {@link #SEGMENT_SECONDS} seconds named seg000.ts.., wrapping after {@code wrap} files.
     */
    public static List<String> recordArgs(Path ffmpeg, String encoder, int w, int h, int fps, int mbps,
                                          boolean vflip, Path bufferDir, int wrap) {
        List<String> cmd = new ArrayList<>(List.of(ffmpeg.toString(), "-hide_banner", "-loglevel", "warning", "-nostdin",
                "-threads", String.valueOf(THREADS), "-filter_threads", "1",
                "-f", "rawvideo", "-pix_fmt", "rgba", "-s", w + "x" + h, "-framerate", String.valueOf(fps), "-i", "pipe:0"));
        if (vflip) cmd.addAll(List.of("-vf", "vflip"));
        cmd.addAll(List.of("-c:v", encoder));
        cmd.addAll(encoderOptions(encoder, mbps));
        String pix = pixelFormat(encoder);
        if (pix != null) cmd.addAll(List.of("-pix_fmt", pix));
        cmd.addAll(List.of(
                "-g", String.valueOf(fps * SEGMENT_SECONDS),
                "-force_key_frames", "expr:gte(t,n_forced*" + SEGMENT_SECONDS + ")",
                "-f", "segment", "-segment_time", String.valueOf(SEGMENT_SECONDS), "-segment_format", "mpegts",
                "-segment_wrap", String.valueOf(wrap), "-reset_timestamps", "1",
                bufferDir.resolve(SEGMENT_PREFIX + "%03d.ts").toString()));
        return cmd;
    }

    /** Input format for the encoder: NVENC converts RGBA itself on the GPU, MF/QSV hardware wants NV12. */
    static String pixelFormat(String encoder) {
        return switch (encoder) {
            case "h264_nvenc" -> null;
            case "h264_mf", "h264_qsv" -> "nv12";
            default -> "yuv420p";
        };
    }

    static List<String> encoderOptions(String encoder, int mbps) {
        String rate = mbps + "M";
        String max = (mbps * 3 / 2) + "M";
        return switch (encoder) {
            case "h264_nvenc" -> List.of("-preset", "p2", "-tune", "ll", "-rc", "vbr", "-b:v", rate, "-maxrate", max, "-forced-idr", "1");
            case "h264_amf" -> List.of("-quality", "speed", "-rc", "vbr_peak", "-b:v", rate, "-maxrate", max, "-forced_idr", "1");
            case "h264_qsv" -> List.of("-preset", "veryfast", "-b:v", rate, "-maxrate", max);
            case "h264_mf" -> List.of("-hw_encoding", "1", "-b:v", rate);
            case "h264_videotoolbox" -> List.of("-realtime", "1", "-b:v", rate);
            case "mpeg4" -> List.of("-q:v", "4");
            default -> List.of("-b:v", rate);
        };
    }

    /** Joins segments (a concat list file) into an mp4 without re-encoding. */
    public static List<String> concatArgs(Path ffmpeg, Path listFile, Path out) {
        return List.of(ffmpeg.toString(), "-hide_banner", "-loglevel", "error", "-nostdin", "-y",
                "-f", "concat", "-safe", "0", "-i", listFile.toString(), "-c", "copy", "-movflags", "+faststart",
                out.toString());
    }

    /** Runs a command, returns its combined output; throws if it fails or takes longer than the timeout. */
    static String run(List<String> cmd, int timeoutSeconds) throws IOException {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        byte[] out;
        try {
            out = p.getInputStream().readAllBytes();
            if (!p.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                throw new IOException("timed out");
            }
        } catch (InterruptedException e) {
            p.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("interrupted");
        }
        String text = new String(out, StandardCharsets.UTF_8);
        if (p.exitValue() != 0) throw new IOException("ffmpeg failed: " + text.lines().reduce((a, b) -> b).orElse(""));
        return text;
    }

    static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }
}
