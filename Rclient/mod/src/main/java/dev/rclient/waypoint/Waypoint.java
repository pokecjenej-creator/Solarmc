package dev.rclient.waypoint;

/** A point the player saved themselves: name, block position, dimension ("minecraft:overworld"), ARGB colour, shown or not. */
public final class Waypoint {
    public static final int MAX_NAME = 32;

    private String name;
    public final int x, y, z;
    public final String dimension;
    private int color;
    private boolean visible;

    public Waypoint(String name, int x, int y, int z, String dimension, int color, boolean visible) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.dimension = dimension == null || dimension.isBlank() ? "minecraft:overworld" : dimension;
        this.color = color | 0xFF000000;
        this.visible = visible;
        setName(name);
    }

    public String name() { return name; }
    public int color() { return color; }
    public boolean visible() { return visible; }

    /** Trimmed, control characters removed, at most {@link #MAX_NAME} chars; blank becomes "Waypoint". */
    public void setName(String n) {
        String s = n == null ? "" : n.replaceAll("\\p{Cntrl}", "").trim();
        if (s.length() > MAX_NAME) s = s.substring(0, MAX_NAME).trim();
        name = s.isEmpty() ? "Waypoint" : s;
    }

    /** Colours are always opaque. */
    public void setColor(int argb) { color = argb | 0xFF000000; }
    public void setVisible(boolean v) { visible = v; }

    /** Distance in blocks from (px, py, pz) to the centre of this block. */
    public double distanceTo(double px, double py, double pz) {
        double dx = x + 0.5 - px, dy = y + 0.5 - py, dz = z + 0.5 - pz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
