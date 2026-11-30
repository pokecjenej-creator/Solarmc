package dev.rclient.emote;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * An emote (assets/rclient/emotes/&lt;id&gt;.json, written by tools/gen_emotes.py): keyframes per body bone.
 * Times are ticks (1/20 s); rot is degrees added to the bone's pose (x, y, z), offset is model px.
 * Purely visual: emotes only change how the player model is drawn.
 */
public record EmoteDef(String id, float lengthTicks, boolean loop, Map<String, List<Key>> tracks) {
    public static final Set<String> BONES = Set.of("head", "body", "rightArm", "leftArm", "rightLeg", "leftLeg");

    public record Key(float t, float[] rot, float[] offset) {}
}
