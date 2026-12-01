package dev.rclient.screenshots;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** The PNG files in a screenshots folder, newest first. No Minecraft classes, so it is unit-tested. */
public final class ScreenshotFiles {
    private ScreenshotFiles() {}

    public record Shot(Path path, long modified, long size) {
        public String name() {
            return path.getFileName().toString();
        }
    }

    public static boolean isPng(Path p) {
        return p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png") && Files.isRegularFile(p);
    }

    /** Newest first (ties: name descending, so "2026-11-30_12.00.00_2.png" comes before "..._1.png"). */
    public static List<Shot> list(Path dir) {
        List<Shot> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(ScreenshotFiles::isPng).forEach(p -> {
                try {
                    out.add(new Shot(p, Files.getLastModifiedTime(p).toMillis(), Files.size(p)));
                } catch (IOException ignored) {
                    // vanished while listing
                }
            });
        } catch (IOException ignored) {
            // unreadable folder: show nothing
        }
        out.sort(Comparator.comparingLong(Shot::modified).thenComparing(Shot::name).reversed());
        return out;
    }

    /** Size that fits w x h inside maxW x maxH keeping the aspect ratio (never larger than the original). */
    public static int[] fit(int w, int h, int maxW, int maxH) {
        if (w <= 0 || h <= 0) return new int[] {1, 1};
        double s = Math.min(1.0, Math.min((double) maxW / w, (double) maxH / h));
        return new int[] {Math.max(1, (int) Math.round(w * s)), Math.max(1, (int) Math.round(h * s))};
    }
}
