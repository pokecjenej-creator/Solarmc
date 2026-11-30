package dev.rclient.emote;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Which player is doing which emote, and the bone poses at a given time. Pure logic (time is passed in), so it is
 * unit tested; {@link Emotes} wires it to Minecraft. Your own emote stops when you move, jump, sneak or open a
 * screen, and then onSelfEnd runs once (the camera goes back to how it was).
 */
public final class EmotePlayer {
    /** Rotation (degrees) and offset (model px) to add to one bone. */
    public record BonePose(float[] rot, float[] offset) {}

    private record Playing(EmoteDef def, long startMs) {}

    private static final long TICK_MS = 50;
    /** Other players' looping emotes stop after this long (a stop message can get lost). */
    public static final long REMOTE_LOOP_MAX_MS = 20_000;
    private final Function<String, EmoteDef> defs;
    private final Map<UUID, Playing> playing = new ConcurrentHashMap<>();
    private UUID self;
    private Runnable onSelfEnd = () -> {};
    private boolean selfActive;

    public EmotePlayer(Function<String, EmoteDef> defs) {
        this.defs = defs;
    }

    /** Your own uuid and what to do when your own emote ends (restore the camera). */
    public void setSelf(UUID self, Runnable onSelfEnd) {
        this.self = self;
        this.onSelfEnd = onSelfEnd;
    }

    /** Starts an emote on a player (unknown ids are ignored). */
    public void start(UUID who, String id, long startedAtMs) {
        EmoteDef d = id == null ? null : defs.apply(id);
        if (d == null) return;
        playing.put(who, new Playing(d, startedAtMs));
        if (who.equals(self)) selfActive = true;
    }

    public void cancel(UUID who) {
        playing.remove(who);
        if (who.equals(self)) endSelf();
    }

    public boolean isPlaying(UUID who, long nowMs) {
        Playing p = playing.get(who);
        return p != null && !finished(who, p, nowMs);
    }

    /** The emote id this player is doing now, or null. */
    public String current(UUID who, long nowMs) {
        Playing p = playing.get(who);
        return p == null || finished(who, p, nowMs) ? null : p.def().id();
    }

    /** Your own input this tick: any of these cancels your own emote. */
    public void onLocalInput(boolean moved, boolean jumped, boolean sneaked, boolean screenOpen) {
        if (self != null && playing.containsKey(self) && (moved || jumped || sneaked || screenOpen)) cancel(self);
    }

    /** Drops finished emotes (and restores your camera when yours ends). Call once per tick. */
    public void tick(long nowMs) {
        playing.entrySet().removeIf(e -> finished(e.getKey(), e.getValue(), nowMs));
        if (selfActive && (self == null || !playing.containsKey(self))) endSelf();
    }

    /** Pose to add to this bone of this player now, or empty when the player does no emote or the bone is still. */
    public Optional<BonePose> sample(UUID who, String bone, long nowMs) {
        Playing p = playing.get(who);
        if (p == null || finished(who, p, nowMs)) return Optional.empty();
        List<EmoteDef.Key> keys = p.def().tracks().get(bone);
        if (keys == null) return Optional.empty();
        float t = (nowMs - p.startMs()) / (float) TICK_MS;
        if (p.def().loop()) t = t % p.def().lengthTicks();
        EmoteDef.Key a = keys.get(0), b = a;
        for (EmoteDef.Key k : keys) {
            if (k.t() <= t) a = k;
            if (k.t() >= t) { b = k; break; }
            b = k;
        }
        float f = b.t() == a.t() ? 0 : (t - a.t()) / (b.t() - a.t());
        return Optional.of(new BonePose(lerp(a.rot(), b.rot(), f), lerp(a.offset(), b.offset(), f)));
    }

    private boolean finished(UUID who, Playing p, long nowMs) {
        long age = nowMs - p.startMs();
        if (p.def().loop()) return !who.equals(self) && age > REMOTE_LOOP_MAX_MS;
        return age > p.def().lengthTicks() * TICK_MS;
    }

    private void endSelf() {
        if (!selfActive) return;
        selfActive = false;
        onSelfEnd.run();
    }

    private static float[] lerp(float[] a, float[] b, float f) {
        return new float[]{a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f};
    }
}
