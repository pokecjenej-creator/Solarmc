package dev.rclient.screenshots;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScreenshotFilesTest {
    @Test
    void listsPngsNewestFirst(@TempDir Path dir) throws Exception {
        Path a = Files.write(dir.resolve("2026-11-28_10.00.00.png"), new byte[] {1});
        Path b = Files.write(dir.resolve("2026-11-30_10.00.00.png"), new byte[] {1, 2});
        Path c = Files.write(dir.resolve("2026-11-29_10.00.00.PNG"), new byte[] {1});
        Files.write(dir.resolve("notes.txt"), new byte[] {1});
        Files.createDirectory(dir.resolve("folder.png"));
        Files.setLastModifiedTime(a, FileTime.fromMillis(1_000));
        Files.setLastModifiedTime(b, FileTime.fromMillis(3_000));
        Files.setLastModifiedTime(c, FileTime.fromMillis(2_000));
        List<ScreenshotFiles.Shot> shots = ScreenshotFiles.list(dir);
        assertEquals(List.of(b, c, a), shots.stream().map(ScreenshotFiles.Shot::path).toList());
        assertEquals(2, shots.get(0).size());
    }

    @Test
    void sameTimeSortsByNameDescending(@TempDir Path dir) throws Exception {
        Path one = Files.write(dir.resolve("2026-11-30_12.00.00.png"), new byte[] {1});
        Path two = Files.write(dir.resolve("2026-11-30_12.00.00_2.png"), new byte[] {1});
        Files.setLastModifiedTime(one, FileTime.fromMillis(5_000));
        Files.setLastModifiedTime(two, FileTime.fromMillis(5_000));
        assertEquals(List.of(two, one), ScreenshotFiles.list(dir).stream().map(ScreenshotFiles.Shot::path).toList());
    }

    @Test
    void missingFolderIsEmpty(@TempDir Path dir) {
        assertTrue(ScreenshotFiles.list(dir.resolve("nope")).isEmpty());
    }

    @Test
    void fitKeepsAspectAndNeverGrows() {
        assertArrayEquals(new int[] {256, 144}, ScreenshotFiles.fit(1920, 1080, 256, 256));
        assertArrayEquals(new int[] {100, 50}, ScreenshotFiles.fit(100, 50, 256, 144));
        assertArrayEquals(new int[] {72, 144}, ScreenshotFiles.fit(1080, 2160, 256, 144));
        assertArrayEquals(new int[] {1, 1}, ScreenshotFiles.fit(0, 0, 10, 10));
    }
}
