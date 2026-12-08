package dev.rclient.gui;

import java.util.HashMap;
import java.util.Map;

/**
 * The numbers behind Solar's menu transitions and the animated HUD (plain math, unit-tested; the drawing is in
 * {@link ScreenTransitions} and SolarMods.drawWidget).
 */
public final class Motion {
    private Motion() {}

    /** How long a new menu takes to settle. */
    public static final long TRANSITION_MS = 260;
    /** How long one HUD widget takes to slide in, and the wait between one widget and the next. */
    public static final long HUD_IN_MS = 420, HUD_STAGGER_MS = 70;
    /** A HUD not drawn for this long (F1, a loading screen, a new world) comes in again when it is back. */
    public static final long HUD_GAP_MS = 1_000;
    /** A screen opened this soon after the last one closed counts as moving from one menu to another. */
    private static final long SWITCH_MS = 150;

    /** Eased 0..1 progress of a menu transition {@code ms} after it started (ease-out cubic). */
    public static float transition(long ms) {
        float p = clamp(ms / (float) TRANSITION_MS);
        float q = 1f - p;
        return 1f - q * q * q;
    }

    /** The new menu starts a little bigger than the window (never smaller, so no edge shows) and settles to 1. */
    public static float screenScale(float p) {
        return 1f + 0.025f * (1f - p);
    }

    /** A dark veil over the new menu that fades away, so the change is a soft dip instead of a cut. */
    public static float veilAlpha(float p) {
        return 0.6f * (1f - clamp(p));
    }

    /**
     * Whether opening {@code next} is a move between two menus worth animating: not opening a menu from the game
     * (inventories and chat stay instant), not a screen reopening itself to refresh.
     */
    public static boolean animates(String prev, String next, long closedAgoMs) {
        return prev != null && next != null && !prev.equals(next) && closedAgoMs >= 0 && closedAgoMs <= SWITCH_MS;
    }

    /** Ease-out with a small overshoot, for HUD widgets landing in place. */
    public static float hudEase(float t) {
        t = clamp(t);
        float c1 = 1.2f, c3 = c1 + 1f, u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    /**
     * Offset {dx, dy} of a widget at x,y (w x h, on a sw x sh screen) at raw progress p: it starts just outside its
     * nearest screen edge and slides to its place.
     */
    public static float[] slideFrom(int x, int y, int w, int h, int sw, int sh, float p) {
        float k = 1f - hudEase(p);
        if (k == 0f) return new float[] {0f, 0f};
        int left = x, right = sw - (x + w), top = y, bottom = sh - (y + h);
        int min = Math.min(Math.min(left, right), Math.min(top, bottom));
        if (min == left) return new float[] {-(x + w) * k, 0f};
        if (min == right) return new float[] {(sw - x) * k, 0f};
        if (min == top) return new float[] {0f, -(y + h) * k};
        return new float[] {0f, (sh - y) * k};
    }

    /** Remembers when each HUD widget appeared, so the widgets come in one after another when the HUD does. */
    public static final class HudIntro {
        private final Map<String, Long> since = new HashMap<>(), lastDrawn = new HashMap<>();
        private long lastAny = Long.MIN_VALUE / 2, introStart = Long.MIN_VALUE / 2;

        /** Raw 0..1 progress of widget {@code id} (its place in the list is {@code index}), drawn at {@code now}. */
        public float progress(String id, int index, long now) {
            if (now - lastAny > HUD_GAP_MS) { // the whole HUD is (back) on screen
                since.clear();
                lastDrawn.clear();
                introStart = now;
            }
            lastAny = now;
            Long last = lastDrawn.put(id, now);
            if (last == null || now - last > HUD_GAP_MS) {
                // part of the HUD coming in: wait for its turn; turned on later by itself: right away
                boolean intro = now - introStart <= 50;
                since.put(id, intro ? introStart + index * HUD_STAGGER_MS : now);
            }
            return clamp((now - since.get(id)) / (float) HUD_IN_MS);
        }
    }

    /** How long a new chat line takes to rise into place. */
    public static final long CHAT_MS = 180;

    /** How far below its place the chat is drawn {@code ms} after a line arrived (lines {@code lineH} high). */
    public static float chatOffset(long ms, float lineH) {
        float q = 1f - clamp(ms / (float) CHAT_MS);
        return lineH * q * q * q;
    }

    /** A position that glides towards where it should be (the hotbar selector), frame-rate independent. */
    public static final class Glide {
        private static final float SPEED = 22f;
        private static final long JUMP_NS = 250_000_000L;
        private float pos;
        private long last = -1;

        /** The position to draw at {@code nanos} while heading for {@code target}. */
        public int step(int target, long nanos) {
            if (last < 0 || nanos - last > JUMP_NS) {
                pos = target; // first frame, or back after a pause: no slow crawl across the bar
            } else {
                float dt = (nanos - last) / 1e9f;
                pos += (target - pos) * (1f - (float) Math.exp(-SPEED * dt));
                if (Math.abs(target - pos) < 0.5f) pos = target;
            }
            last = nanos;
            return Math.round(pos);
        }
    }

    private static float clamp(float v) {
        return v < 0f ? 0f : Math.min(1f, v);
    }
}
