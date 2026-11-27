package dev.rclient.cosmetic.data;

import java.util.List;

/**
 * A cosmetic described as data (assets/rclient/cosmetics/&lt;id&gt;.json, written by tools/gen_cosmetics.py):
 * cubes in model pixels (y down, Blockbench style), the body point they hang on and named animations.
 * Pure data, no Minecraft classes, so it can be unit tested.
 */
public record CosmeticDef(String id, String slot, Attach attach, List<PartDef> parts, List<Anim> anims) {

    /** Where the model is drawn from. */
    public enum Attach { HEAD, BODY, BACK, ROOT, LEGS, SHOULDER }

    /**
     * One cube. pivot is relative to the parent's pivot (or to the attach point when parent is null); origin is the
     * cube's min corner relative to its own pivot; size in px; rot in degrees about the pivot (applied like
     * ModelPart: Z, Y, X). parent is null or an earlier part's name (the child follows its animation). swatch 0-7 is
     * the 32x16 area of the 64x64 texture the box UV starts at; inflate grows the cube without changing its UV.
     */
    public record PartDef(String name, String parent, float[] origin, float[] size, float[] pivot, float[] rot,
                          int swatch, boolean glow, float inflate) {}

    /**
     * An animation. type: spin [degPerTick, axis 0/1/2], bob [amplitudePx, speed], flap [minDeg, maxDeg,
     * idleSpeed, movingSpeed], sway [deg, speed], pulse [min, max, speed], orbit [radiusPx, count, speed, yPx],
     * follow [lagTicks]. part is null for the whole model.
     */
    public record Anim(String type, String part, float[] args) {}
}
