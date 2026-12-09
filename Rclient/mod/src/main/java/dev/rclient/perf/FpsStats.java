package dev.rclient.perf;

import com.google.gson.JsonObject;

import java.util.Arrays;

/** Average, 1% low (the average of the slowest 1% of seconds) and the lowest FPS of a visit. */
public record FpsStats(int avg, int low1, int min, int samples) {
    public static FpsStats of(int[] fps) {
        if (fps.length == 0) return new FpsStats(0, 0, 0, 0);
        int[] sorted = fps.clone();
        Arrays.sort(sorted);
        long sum = 0;
        for (int f : sorted) sum += f;
        int n = Math.max(1, (int) Math.ceil(sorted.length / 100.0));
        long lowSum = 0;
        for (int i = 0; i < n; i++) lowSum += sorted[i];
        return new FpsStats(Math.round((float) sum / sorted.length), Math.round((float) lowSum / n), sorted[0], sorted.length);
    }

    public String toJson(long start, long end, String server) {
        JsonObject o = new JsonObject();
        o.addProperty("start", start);
        o.addProperty("end", end);
        o.addProperty("avg", avg);
        o.addProperty("low1", low1);
        o.addProperty("min", min);
        o.addProperty("samples", samples);
        o.addProperty("server", server);
        return o.toString();
    }
}
