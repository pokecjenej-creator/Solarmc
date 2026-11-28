package dev.rclient.mods;

/**
 * Where a HUD widget sits: one of 9 screen anchors, an offset from it, and a scale. Offsets are measured inward from
 * the anchored edge (or from the centre for the middle row/column), so a widget placed in a corner stays in that corner
 * when the window size or GUI scale changes.
 */
public final class HudPosition {
    public enum Anchor {
        TOP_LEFT, TOP, TOP_RIGHT, LEFT, CENTER, RIGHT, BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT;

        int col() { return ordinal() % 3; }
        int row() { return ordinal() / 3; }
        static Anchor of(int col, int row) { return values()[row * 3 + col]; }
    }

    public static final float MIN_SCALE = 0.5f, MAX_SCALE = 3f;
    public static final int GRID = 4;

    public final Anchor anchor;
    public final int dx, dy;
    public final float scale;

    public HudPosition(Anchor anchor, int dx, int dy, float scale) {
        this.anchor = anchor == null ? Anchor.TOP_LEFT : anchor;
        this.dx = dx;
        this.dy = dy;
        this.scale = Float.isNaN(scale) ? 1f : Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
    }

    public HudPosition withScale(float s) { return new HudPosition(anchor, dx, dy, s); }

    /** Top-left {x, y} of a box of (already scaled) size w x h, kept on screen. */
    public int[] resolve(int screenW, int screenH, int w, int h) {
        int x = axis(anchor.col(), dx, screenW, w), y = axis(anchor.row(), dy, screenH, h);
        return new int[] {clamp(x, screenW - w), clamp(y, screenH - h)};
    }

    private static int axis(int third, int off, int screen, int size) {
        return switch (third) {
            case 0 -> off;
            case 1 -> screen / 2 + off - size / 2;
            default -> screen - size - off;
        };
    }

    private static int clamp(int v, int max) { return Math.max(0, Math.min(Math.max(0, max), v)); }

    /** Position of a box whose top-left is x,y (size w x h, already scaled), anchored to the screen third it is in. */
    public static HudPosition fromPixel(int x, int y, int w, int h, int screenW, int screenH, float scale) {
        int col = third(x + w / 2, screenW), row = third(y + h / 2, screenH);
        return new HudPosition(Anchor.of(col, row), offset(col, x, w, screenW), offset(row, y, h, screenH), scale);
    }

    private static int third(int centre, int screen) {
        return centre < screen / 3 ? 0 : centre < screen * 2 / 3 ? 1 : 2;
    }

    private static int offset(int third, int pos, int size, int screen) {
        return switch (third) {
            case 0 -> pos;
            case 1 -> pos + size / 2 - screen / 2;
            default -> screen - size - pos;
        };
    }

    /** Nearest multiple of the 4px grid (halves round up). */
    public static int snap(int v) { return Math.floorDiv(v + GRID / 2, GRID) * GRID; }
}
