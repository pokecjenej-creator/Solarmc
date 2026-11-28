package dev.rclient.clips;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Turns the newest buffer segments into one mp4 in the clips folder (no re-encoding, about a second). */
public final class ClipSaver {
    private ClipSaver() {}

    public record Segment(Path path, long modified, long size) {}

    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss");

    /**
     * The segments that make up the last {@code lengthSeconds}, oldest first. The newest segment is still being
     * written by ffmpeg and is left out; empty files are skipped.
     */
    public static List<Segment> pickSegments(List<Segment> all, int lengthSeconds) {
        List<Segment> sorted = new ArrayList<>(all);
        sorted.sort(Comparator.comparingLong(Segment::modified));
        if (!sorted.isEmpty()) sorted.remove(sorted.size() - 1);
        sorted.removeIf(s -> s.size() <= 0);
        int want = (lengthSeconds + Ffmpeg.SEGMENT_SECONDS - 1) / Ffmpeg.SEGMENT_SECONDS;
        return new ArrayList<>(sorted.subList(Math.max(0, sorted.size() - want), sorted.size()));
    }

    public static List<Segment> listSegments(Path bufferDir) throws IOException {
        if (!Files.isDirectory(bufferDir)) return List.of();
        List<Segment> out = new ArrayList<>();
        try (Stream<Path> files = Files.list(bufferDir)) {
            for (Path p : (Iterable<Path>) files::iterator) {
                String n = p.getFileName().toString();
                if (n.startsWith(Ffmpeg.SEGMENT_PREFIX) && n.endsWith(".ts")) {
                    out.add(new Segment(p, Files.getLastModifiedTime(p).toMillis(), Files.size(p)));
                }
            }
        }
        return out;
    }

    /**
     * Copies the chosen segments aside (so ffmpeg can keep overwriting the ring) and concatenates them into
     * {@code clipsDir/Solar <date time>.mp4}. Throws {@link IllegalStateException} when there is no footage yet.
     */
    public static Path save(Path ffmpeg, Path bufferDir, Path clipsDir, int lengthSeconds) throws IOException {
        List<Segment> picked = pickSegments(listSegments(bufferDir), lengthSeconds);
        if (picked.isEmpty()) throw new IllegalStateException("Nothing recorded yet.");
        Path work = Files.createTempDirectory(clipsDir, ".saving-");
        try {
            StringBuilder list = new StringBuilder();
            int i = 0;
            for (Segment s : picked) {
                Path copy = work.resolve(String.format("%03d.ts", i++));
                Files.copy(s.path(), copy, StandardCopyOption.REPLACE_EXISTING);
                list.append("file '").append(copy.toAbsolutePath().toString().replace("\\", "/").replace("'", "'\\''")).append("'\n");
            }
            Path listFile = work.resolve("list.txt");
            Files.writeString(listFile, list.toString(), StandardCharsets.UTF_8);
            Path out = uniqueName(clipsDir, "Solar " + LocalDateTime.now().format(NAME));
            Ffmpeg.run(Ffmpeg.concatArgs(ffmpeg, listFile, out), 60);
            return out;
        } finally {
            deleteTree(work);
        }
    }

    static Path uniqueName(Path dir, String base) {
        Path p = dir.resolve(base + ".mp4");
        for (int n = 2; Files.exists(p); n++) p = dir.resolve(base + " (" + n + ").mp4");
        return p;
    }

    static void deleteTree(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // a locked temp file is cleaned up next start
                }
            });
        } catch (IOException ignored) {
            // nothing to clean
        }
    }
}
