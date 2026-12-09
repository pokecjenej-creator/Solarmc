package dev.rclient.mods;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/** Pure maths and text of the 1.0.45 HUD mods (reach, biome, calendar, Christmas, chunk, world time, snow). */
public final class HudExtras {
    private HudExtras() {}

    /** Distance from the eye to the closest point of a hit box (0 inside it). */
    public static double reach(double ex, double ey, double ez,
                               double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        double dx = Math.max(0, Math.max(minX - ex, ex - maxX));
        double dy = Math.max(0, Math.max(minY - ey, ey - maxY));
        double dz = Math.max(0, Math.max(minZ - ez, ez - maxZ));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public static String reachText(double blocks) {
        return String.format(Locale.ROOT, "%.2f blocks", blocks);
    }

    /** "minecraft:dark_forest" -> "Dark Forest". */
    public static String biomeName(String id) {
        if (id == null || id.isBlank()) return "Unknown";
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        StringBuilder sb = new StringBuilder();
        for (String w : path.split("[_/]")) {
            if (w.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH);

    public static String calendar(LocalDate d) {
        return DATE.format(d);
    }

    /** Days to Christmas Eve; "Merry Christmas!" from the 24th to the 26th. */
    public static String christmas(LocalDate d) {
        if (d.getMonthValue() == 12 && d.getDayOfMonth() >= 24 && d.getDayOfMonth() <= 26) return "Merry Christmas!";
        LocalDate eve = LocalDate.of(d.getYear(), 12, 24);
        if (d.isAfter(eve)) eve = eve.plusYears(1);
        long days = ChronoUnit.DAYS.between(d, eve);
        return days + (days == 1 ? " day" : " days") + " to Christmas";
    }

    /** The chunk a block is in and where in that chunk. */
    public static String chunk(int blockX, int blockZ) {
        return "Chunk " + (blockX >> 4) + ", " + (blockZ >> 4) + " (" + (blockX & 15) + ", " + (blockZ & 15) + ")";
    }

    /** Minecraft time of day: tick 0 is 06:00, 6000 noon, 18000 midnight. */
    public static String worldTime(long dayTime, boolean twelveHour) {
        long t = Math.floorMod(dayTime + 6000, 24000);
        int hour = (int) (t / 1000), minute = (int) (t % 1000 * 60 / 1000);
        if (!twelveHour) return String.format(Locale.ROOT, "%02d:%02d", hour, minute);
        int h12 = hour % 12 == 0 ? 12 : hour % 12;
        return String.format(Locale.ROOT, "%d:%02d %s", h12, minute, hour < 12 ? "AM" : "PM");
    }

    /** Where snowflake i is at time t (ms) on a w x h screen: each falls at its own speed and sways a little. */
    public static float[] flake(int i, long t, int w, int h) {
        long seed = i * 2654435761L;
        float x0 = (float) ((seed >>> 8) % 10_000) / 10_000f * w;
        float speed = 14 + (float) ((seed >>> 3) % 1000) / 1000f * 22;          // px per second
        float start = (float) ((seed >>> 13) % 10_000) / 10_000f * (h + 8);
        float y = (start + t / 1000f * speed) % (h + 8) - 4;
        float x = x0 + (float) Math.sin(t / 900.0 + i) * 3;
        x = Math.max(-4, Math.min(w + 4, x));
        return new float[]{x, y};
    }
}
