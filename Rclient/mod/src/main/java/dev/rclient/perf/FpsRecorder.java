package dev.rclient.perf;

import dev.rclient.RClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Notes the FPS once a second while you are in a world and writes a summary when you leave it
 * (<gameDir>/solar-fps/<start>.json: average, 1% low, lowest, server). The launcher shows it after the game
 * and compares it with last week. Nothing leaves the PC.
 */
public final class FpsRecorder {
    private FpsRecorder() {}

    /** Shorter visits (under half a minute) say nothing about performance. */
    static final int MIN_SAMPLES = 30;
    private static final int KEEP_FILES = 100;

    private static final List<Integer> samples = new ArrayList<>();
    private static long startedAt;
    private static long lastSample;
    private static String place = "";

    public static void tick(Minecraft mc) {
        boolean inWorld = mc.level != null && mc.player != null;
        long now = System.currentTimeMillis();
        if (!inWorld) {
            finish(now);
            return;
        }
        if (samples.isEmpty() && startedAt == 0) {
            startedAt = now;
            lastSample = now;
            place = mc.isLocalServer() || mc.getCurrentServer() == null ? "singleplayer" : mc.getCurrentServer().ip;
            return;
        }
        if (now - lastSample >= 1000) {
            lastSample = now;
            samples.add(mc.getFps());
        }
    }

    /** The game closes: keep what was recorded. */
    public static void stopping() {
        finish(System.currentTimeMillis());
    }

    private static void finish(long now) {
        if (startedAt == 0) return;
        int[] s = samples.stream().mapToInt(Integer::intValue).toArray();
        long start = startedAt;
        String where = place;
        samples.clear();
        startedAt = 0;
        if (s.length < MIN_SAMPLES) return;
        FpsStats stats = FpsStats.of(s);
        String json = stats.toJson(start, now, where);
        Path dir = FabricLoader.getInstance().getGameDir().resolve("solar-fps");
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(start + ".json"), json, StandardCharsets.UTF_8);
            prune(dir);
        } catch (Exception e) {
            RClient.LOG.warn("Couldn't save the FPS summary: {}", e.toString());
        }
    }

    private static void prune(Path dir) throws Exception {
        try (Stream<Path> files = Files.list(dir)) {
            List<Path> all = files.filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted(Comparator.comparing(p -> p.getFileName().toString())).toList();
            for (int i = 0; i < all.size() - KEEP_FILES; i++) Files.deleteIfExists(all.get(i));
        }
    }
}
