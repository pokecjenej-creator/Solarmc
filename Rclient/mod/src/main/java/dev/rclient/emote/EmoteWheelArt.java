package dev.rclient.emote;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;

/**
 * Geometry and pictures of the emote wheel: a ring of n slices around a round centre, the first slice at the top,
 * going clockwise. Pictures are drawn with Java2D (smooth edges) and uploaded as textures by the wheel screen.
 * Sizes are in wheel units: the wheel is {@link #SIZE} across.
 */
public final class EmoteWheelArt {
    private EmoteWheelArt() {}

    /** Wheel diameter, outer and inner ring radius, in GUI pixels. */
    public static final int SIZE = 220, OUTER = 108, INNER = 44;
    /** Gap between slices, GUI pixels. */
    private static final float GAP = 3f;

    /** Angle (radians, screen coordinates: 0 = right, clockwise) of the middle of slice i of n. */
    public static double angle(int i, int n) {
        return -Math.PI / 2 + i * 2 * Math.PI / n;
    }

    /**
     * The slice pointed at from the centre by (dx, dy), or -1 inside the dead zone (close to the centre). Pointing
     * outside the ring still picks the slice in that direction, so a quick flick of the mouse works.
     */
    public static int sliceAt(double dx, double dy, int n, double deadZone) {
        if (n <= 0 || dx * dx + dy * dy < deadZone * deadZone) return -1;
        double a = Math.atan2(dy, dx) + Math.PI / 2; // 0 = top, clockwise
        double step = 2 * Math.PI / n;
        int i = (int) Math.floor((a + step / 2) / step);
        return Math.floorMod(i, n);
    }

    /** The ring with n slices, the round centre and its border, at px pixels across. */
    public static BufferedImage base(int n, int px) {
        BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = start(img, px);
        float c = SIZE / 2f;
        Area ring = ring(n);
        g.setPaint(new RadialGradientPaint(c, c, OUTER, new float[] {0.35f, 1f},
                new Color[] {new Color(0x1E, 0x1A, 0x0E, 235), new Color(0x0A, 0x09, 0x07, 215)}));
        g.fill(ring);
        g.setStroke(new BasicStroke(1f));
        g.setColor(new Color(0xFF, 0xC4, 0x00, 70));
        g.draw(ring);
        // centre
        float r = INNER - 7;
        g.setColor(new Color(0x0E, 0x0C, 0x08, 235));
        g.fill(new Ellipse2D.Float(c - r, c - r, 2 * r, 2 * r));
        g.setStroke(new BasicStroke(1.5f));
        g.setColor(new Color(0xFF, 0xC4, 0x00, 150));
        g.draw(new Ellipse2D.Float(c - r, c - r, 2 * r, 2 * r));
        g.dispose();
        return img;
    }

    /** Slice i of n lit up in Solar gold (drawn over {@link #base}), at px pixels across. */
    public static BufferedImage lit(int i, int n, int px) {
        BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = start(img, px);
        float c = SIZE / 2f;
        Area slice = slice(i, n);
        g.setPaint(new RadialGradientPaint(c, c, OUTER, new float[] {0.4f, 1f},
                new Color[] {new Color(0xFF, 0xB3, 0x00), new Color(0xFF, 0xD8, 0x4D)}));
        g.fill(slice);
        g.setStroke(new BasicStroke(1.5f));
        g.setColor(new Color(0xFF, 0xF3, 0xC4, 230));
        g.draw(slice);
        g.dispose();
        return img;
    }

    private static Graphics2D start(BufferedImage img, int px) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(px / (double) SIZE, px / (double) SIZE);
        return g;
    }

    private static Area ring(int n) {
        Area ring = new Area();
        for (int i = 0; i < n; i++) ring.add(slice(i, n));
        return ring;
    }

    /** One slice: the ring between INNER and OUTER over 1/n of the circle, with a gap on both sides. */
    static Area slice(int i, int n) {
        float c = SIZE / 2f;
        Area a = new Area(new Ellipse2D.Float(c - OUTER, c - OUTER, 2 * OUTER, 2 * OUTER));
        a.subtract(new Area(new Ellipse2D.Float(c - INNER, c - INNER, 2 * INNER, 2 * INNER)));
        double mid = angle(i, n), half = Math.PI / n;
        a.intersect(new Area(wedge(c, mid - half, mid + half)));
        if (n > 1) {
            a.subtract(new Area(gapBar(c, mid - half)));
            a.subtract(new Area(gapBar(c, mid + half)));
        }
        return a;
    }

    private static Path2D wedge(float c, double from, double to) {
        Path2D p = new Path2D.Double();
        p.moveTo(c, c);
        double far = OUTER * 2;
        int steps = 48;
        for (int k = 0; k <= steps; k++) {
            double t = from + (to - from) * k / steps;
            p.lineTo(c + Math.cos(t) * far, c + Math.sin(t) * far);
        }
        p.closePath();
        return p;
    }

    /** A thin bar from the centre outwards along angle a: the gap between two slices. */
    private static Path2D gapBar(float c, double a) {
        double ux = Math.cos(a), uy = Math.sin(a), nx = -uy * GAP / 2, ny = ux * GAP / 2, far = OUTER * 2;
        Path2D p = new Path2D.Double();
        p.moveTo(c + nx, c + ny);
        p.lineTo(c + ux * far + nx, c + uy * far + ny);
        p.lineTo(c + ux * far - nx, c + uy * far - ny);
        p.lineTo(c - nx, c - ny);
        p.closePath();
        return p;
    }
}
