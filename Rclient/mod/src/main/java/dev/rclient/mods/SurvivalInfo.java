package dev.rclient.mods;

/** Pure logic for the Moon Phase, Day/Night Timer, Low Durability, Death Point and Break Reminder mods. */
public final class SurvivalInfo {
    private SurvivalInfo() {}

    private static final String[] MOON = {"Full Moon", "Waning Gibbous", "Last Quarter", "Waning Crescent",
            "New Moon", "Waxing Crescent", "First Quarter", "Waxing Gibbous"};
    /** Night starts when monsters may spawn and ends at sunrise, in ticks of the day. */
    private static final int NIGHT = 13_000, DAWN = 23_000, DAY = 24_000;

    /** The moon tonight; a new phase every Minecraft day, starting with a full moon. */
    public static String moonPhase(long dayTime) {
        return MOON[(int) Math.floorMod(Math.floorDiv(dayTime, DAY), 8L)];
    }

    /** "Night in 4:10" during the day, "Day in 2:00" during the night (real time, 20 ticks a second). */
    public static String dayNight(long dayTime) {
        int t = (int) Math.floorMod(dayTime, (long) DAY);
        boolean night = t >= NIGHT && t < DAWN;
        int ticks = night ? DAWN - t : (t < NIGHT ? NIGHT - t : DAY - t + NIGHT);
        int s = ticks / 20;
        return (night ? "Day in " : "Night in ") + s / 60 + ":" + String.format("%02d", s % 60);
    }

    /** True when at most {@code percent} % of the item's durability is left. */
    public static boolean lowDurability(int max, int damage, int percent) {
        return max > 0 && (long) (max - damage) * 100 <= (long) percent * max;
    }

    /** "Death: x y z", with the dimension added when it is not the overworld. */
    public static String deathText(double x, double y, double z, String dimension) {
        String pos = "Death: " + (int) Math.floor(x) + " " + (int) Math.floor(y) + " " + (int) Math.floor(z);
        String path = dimension.substring(dimension.indexOf(':') + 1);
        return switch (path) {
            case "overworld" -> pos;
            case "the_nether" -> pos + " (Nether)";
            case "the_end" -> pos + " (End)";
            default -> pos + " (" + title(path) + ")";
        };
    }

    private static String title(String path) {
        StringBuilder b = new StringBuilder();
        for (String w : path.split("[_/]")) {
            if (w.isEmpty()) continue;
            if (!b.isEmpty()) b.append(' ');
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return b.toString();
    }

    /** True for the first ten seconds after every {@code everyMinutes} of play (0 = off). */
    public static boolean breakDue(long sessionMs, int everyMinutes) {
        if (everyMinutes <= 0) return false;
        long period = everyMinutes * 60_000L;
        return sessionMs >= period && sessionMs % period < 10_000;
    }
}
