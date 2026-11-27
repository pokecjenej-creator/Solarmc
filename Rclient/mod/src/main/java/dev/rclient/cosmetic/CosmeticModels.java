package dev.rclient.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rclient.compat.Gfx;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Cosmetics Store hats, auras and boots as blocky cuboid models (Blockbench style: ModelPart cubes with box UV).
 * Everything here is version independent; {@link CosmeticLayer} attaches it to the player model on each Minecraft
 * version and supplies the {@link Out} that actually draws a part.
 *
 * <p>Units are model pixels (1/16 block), y grows downwards like in Blockbench. Hats are drawn from the head pivot
 * (head top at y=-8), auras from the model root (neck at y=0, feet at y=24), boots from each leg pivot (foot at y=12).
 * Each texture (textures/cosmetics/&lt;id&gt;.png, made by tools/gen_cosmetic_textures.py) is 64x64 with 8 swatches of
 * 32x16; a cube's box UV points at one swatch. Purely visual: nothing here touches gameplay.
 */
public final class CosmeticModels {
    private CosmeticModels() {}

    /** Draws one model part with the current pose. glow = full bright (unaffected by world light). */
    public interface Out {
        void draw(PoseStack ps, ModelPart part, ResourceLocation tex, boolean glow, int argb);
    }

    private static final float PX = 1f / 16f;
    private static final int WHITE = 0xFFFFFFFF;
    private static final Map<String, ResourceLocation> TEXTURES = new HashMap<>();
    private static Parts parts;

    /** Draws the hat, aura and boots this player has equipped. root may be null (1.21.1 has no model root). */
    public static void render(PoseStack ps, UUID uuid, float t, HumanoidModel<?> model, ModelPart root, Out out) {
        String hat = CapeManager.hatFor(uuid);
        String aura = CapeManager.auraFor(uuid);
        String boots = CapeManager.bootsFor(uuid);
        if (hat == null && aura == null && boots == null) return;
        if (parts == null) parts = new Parts();

        if (hat != null && model.head.visible) {
            ps.pushPose();
            if (root != null) root.translateAndRotate(ps);
            model.head.translateAndRotate(ps);
            hat(hat, ps, out, t);
            ps.popPose();
        }
        if (aura != null) {
            ps.pushPose();
            if (root != null) root.translateAndRotate(ps);
            aura(aura, ps, out, t);
            ps.popPose();
        }
        if (boots != null) {
            for (int i = 0; i < 2; i++) {
                ModelPart leg = i == 0 ? model.rightLeg : model.leftLeg;
                if (!leg.visible) continue;
                ps.pushPose();
                if (root != null) root.translateAndRotate(ps);
                leg.translateAndRotate(ps);
                boots(boots, ps, out, t, i);
                ps.popPose();
            }
        }
    }

    private static ResourceLocation tex(String id) {
        return TEXTURES.computeIfAbsent(id, k -> Gfx.id("rclient", "textures/cosmetics/" + k + ".png"));
    }

    // ---------------------------------------------------------------- hats

    private static void hat(String id, PoseStack ps, Out out, float t) {
        Parts p = parts;
        ResourceLocation tex = tex(id);
        switch (id) {
            case "halo_sun" -> {
                ps.translate(0, (-11.5f + (float) Math.sin(t * 0.08f) * 0.5f) * PX, 0);
                ps.mulPose(Axis.XP.rotationDegrees(8));
                ps.mulPose(Axis.YP.rotationDegrees(t * 2.5f));
                out.draw(ps, p.sunHalo, tex, true, WHITE);
            }
            case "halo_frost" -> {
                ps.translate(0, (-11.8f + (float) Math.sin(t * 0.07f + 1f) * 0.5f) * PX, 0);
                ps.mulPose(Axis.XP.rotationDegrees(6));
                ps.mulPose(Axis.YP.rotationDegrees(-t * 1.5f));
                out.draw(ps, p.frostHalo, tex, true, WHITE);
            }
            case "crown_flame" -> {
                out.draw(ps, p.flameCrown, tex, false, WHITE);
                for (int side = 0; side < 4; side++) {
                    for (int j = -1; j <= 1; j++) {
                        float s = j == 0 ? 1.15f : 0.8f;
                        float flick = 1f + 0.18f * (float) Math.sin(t * 0.45f + side * 1.7f + j * 2.3f);
                        ps.pushPose();
                        ps.mulPose(Axis.YP.rotationDegrees(side * 90));
                        ps.translate(j * 3.2f * PX, -9.6f * PX, -4.8f * PX);
                        ps.scale(s, s * flick, s);
                        out.draw(ps, p.crownFlame, tex, true, WHITE);
                        ps.popPose();
                    }
                }
            }
            case "crown_star" -> {
                out.draw(ps, p.starCrown, tex, false, WHITE);
                for (int side = 0; side < 4; side++) {
                    float twinkle = 1f + 0.12f * (float) Math.sin(t * 0.3f + side * 1.57f);
                    ps.pushPose();
                    ps.mulPose(Axis.YP.rotationDegrees(side * 90));
                    ps.translate(0, -12.6f * PX, -4.8f * PX);
                    ps.scale(twinkle, twinkle, 1f);
                    out.draw(ps, p.star, tex, true, WHITE);
                    ps.popPose();
                }
            }
            case "cat_ears" -> {
                for (int side = -1; side <= 1; side += 2) {
                    // every few seconds one ear twitches
                    float cycle = (t * 0.02f + (side > 0 ? 0.5f : 0f)) % 1f;
                    float twitch = cycle < 0.06f ? (float) Math.sin(cycle / 0.06f * Math.PI) * 18f : 0f;
                    ps.pushPose();
                    ps.translate(side * 2.4f * PX, -8f * PX, -0.6f * PX);
                    ps.mulPose(Axis.ZP.rotationDegrees(side * (14f + twitch)));
                    out.draw(ps, p.catEar, tex, false, WHITE);
                    ps.popPose();
                }
            }
            case "horns_devil" -> {
                ps.pushPose();
                ps.translate(-2.4f * PX, -8f * PX, -1.4f * PX);
                out.draw(ps, p.hornRight, tex, false, WHITE);
                ps.popPose();
                ps.pushPose();
                ps.translate(2.4f * PX, -8f * PX, -1.4f * PX);
                out.draw(ps, p.hornLeft, tex, false, WHITE);
                ps.popPose();
            }
            case "wizard_hat" -> {
                ps.translate(0, -0.1f * PX, 0);
                // the floppy tip sways a little
                ps.mulPose(Axis.ZP.rotationDegrees((float) Math.sin(t * 0.06f) * 2f));
                out.draw(ps, p.wizardHat, tex, false, WHITE);
                out.draw(ps, p.wizardStars, tex, true, WHITE);
            }
            case "headphones" -> {
                out.draw(ps, p.headphones, tex, false, WHITE);
                // the cyan rings pulse like a beat (about 120 bpm)
                float beat = (float) Math.pow(Math.abs(Math.sin(t * 0.157f)), 6);
                int alpha = 120 + (int) (135 * beat);
                for (int side = -1; side <= 1; side += 2) {
                    ps.pushPose();
                    ps.translate(side * 5.85f * PX, -3.6f * PX, 0);
                    float s = 1f + 0.15f * beat;
                    ps.scale(1f, s, s);
                    out.draw(ps, p.headphoneRing, tex, true, alpha << 24 | 0xFFFFFF);
                    ps.popPose();
                }
            }
            case "cu_crown" -> {
                out.draw(ps, p.cuCrown, tex, false, WHITE);
                out.draw(ps, p.cuCrownGlow, tex, true, WHITE);
                // corrupted bits: jump to a new spot around the head every few ticks
                int step = (int) (t / 6f);
                for (int i = 0; i < 4; i++) {
                    float h1 = hash(step * 4 + i), h2 = hash(step * 4 + i + 101), h3 = hash(step * 4 + i + 211);
                    if (h3 < 0.2f) continue;                             // sometimes a bit blinks out
                    ps.pushPose();
                    ps.mulPose(Axis.YP.rotationDegrees(h1 * 360f));
                    ps.translate(0, (-10.5f - h2 * 3f) * PX, -6.2f * PX);
                    float s = 0.5f + h3 * 0.5f;
                    ps.scale(s, s, s);
                    out.draw(ps, p.cuBit, tex, true, WHITE);
                    ps.popPose();
                }
            }
            default -> {}
        }
    }

    // ---------------------------------------------------------------- auras (models, no particles)

    private static void aura(String id, PoseStack ps, Out out, float t) {
        Parts p = parts;
        ResourceLocation tex = tex(id);
        switch (id) {
            case "aura_sparks" -> {
                for (int i = 0; i < 6; i++) {
                    float y = 5f + (i % 3) * 6.5f + (float) Math.sin(t * 0.12f + i) * 1.5f;
                    int alpha = 150 + (int) (105 * Math.abs(Math.sin(t * 0.6f + i * 1.3f)));
                    ps.pushPose();
                    ps.mulPose(Axis.YP.rotationDegrees(t * 3.5f + i * 60));
                    ps.translate(0, y * PX, -12f * PX);
                    ps.mulPose(Axis.YP.rotationDegrees(t * 12f + i * 30));
                    ps.mulPose(Axis.ZP.rotationDegrees(20f + 12f * (float) Math.sin(t * 0.2f + i)));
                    out.draw(ps, p.shard, tex, true, alpha << 24 | 0xFFFFFF);
                    ps.popPose();
                }
            }
            case "aura_enchant" -> {
                ps.pushPose();
                ps.translate(0, (22.8f + (float) Math.sin(t * 0.1f) * 0.4f) * PX, 0);
                ps.mulPose(Axis.YP.rotationDegrees(t * 1.2f));
                out.draw(ps, p.runeRingOuter, tex, true, WHITE);
                ps.popPose();

                ps.pushPose();
                ps.translate(0, (11f + (float) Math.sin(t * 0.1f + 2f) * 0.6f) * PX, 0);
                ps.mulPose(Axis.YP.rotationDegrees(-t * 1.8f));
                out.draw(ps, p.runeRingInner, tex, true, 0xD8FFFFFF);
                ps.popPose();

                for (int i = 0; i < 3; i++) {
                    ps.pushPose();
                    ps.mulPose(Axis.YP.rotationDegrees(t * 2.4f + i * 120));
                    ps.translate(0, (6f + (float) Math.sin(t * 0.15f + i * 2.1f) * 2f) * PX, -10f * PX);
                    ps.mulPose(Axis.YP.rotationDegrees(t * 6f));
                    ps.mulPose(Axis.XP.rotationDegrees(45));
                    out.draw(ps, p.runeOrb, tex, true, WHITE);
                    ps.popPose();
                }
            }
            case "aura_cherry" -> {
                for (int i = 0; i < 10; i++) {
                    float phase = (t * 0.006f + i / 10f) % 1f;           // 0 = top, 1 = feet
                    float y = 1f + phase * 22f;
                    float r = 10f + 2f * (float) Math.sin(i * 1.7f + t * 0.05f);
                    float fade = Math.min(1f, Math.min(phase * 6f, (1f - phase) * 6f));
                    int alpha = (int) (235 * fade);
                    if (alpha < 8) continue;
                    ps.pushPose();
                    ps.mulPose(Axis.YP.rotationDegrees(t * 2f + i * 36 + phase * 90));
                    ps.translate(0, y * PX, -r * PX);
                    ps.mulPose(Axis.XP.rotationDegrees(t * 4f + i * 40));
                    ps.mulPose(Axis.ZP.rotationDegrees(t * 3f + i * 25));
                    out.draw(ps, p.petal, tex, false, alpha << 24 | 0xFFFFFF);
                    ps.popPose();
                }
            }
            case "aura_orbit" -> {
                ModelPart[] planets = {p.planetWorld, p.planetRed, p.planetRinged};
                float[][] orbits = {{13f, 18f, 1.6f, 0f}, {10.5f, -24f, -2.2f, 2.1f}, {15.5f, 8f, 1.1f, 4.2f}};  // radius, tilt, speed, phase
                for (int i = 0; i < planets.length; i++) {
                    float[] o = orbits[i];
                    ps.pushPose();
                    ps.translate(0, 12f * PX, 0);
                    ps.mulPose(Axis.XP.rotationDegrees(o[1]));
                    ps.mulPose(Axis.YP.rotationDegrees(t * o[2] + o[3] * 57.3f));
                    ps.translate(0, 0, -o[0] * PX);
                    ps.mulPose(Axis.YP.rotationDegrees(t * 3f));
                    out.draw(ps, planets[i], tex, true, WHITE);
                    ps.popPose();
                }
            }
            case "aura_hearts" -> {
                for (int i = 0; i < 7; i++) {
                    float phase = (t * 0.005f + i / 7f) % 1f;            // 0 = feet, 1 = above the head
                    float y = 23f - phase * 28f;
                    float fade = Math.min(1f, Math.min(phase * 5f, (1f - phase) * 4f));
                    int alpha = (int) (240 * fade);
                    if (alpha < 8) continue;
                    float s = 0.7f + 0.3f * phase;
                    ps.pushPose();
                    ps.mulPose(Axis.YP.rotationDegrees(i * 51.4f + t * 0.8f));
                    ps.translate((float) Math.sin(t * 0.05f + i) * 1.5f * PX, y * PX, -11f * PX);
                    ps.mulPose(Axis.ZP.rotationDegrees((float) Math.sin(t * 0.08f + i * 1.3f) * 15f));
                    ps.scale(s, s, s);
                    out.draw(ps, p.heart, tex, true, alpha << 24 | 0xFFFFFF);
                    ps.popPose();
                }
            }
            case "aura_bubbles" -> {
                for (int i = 0; i < 9; i++) {
                    float phase = (t * 0.006f + i / 9f) % 1f;            // 0 = feet, 1 = above the head
                    float y = 24f - phase * 30f;
                    float s = phase > 0.92f ? (1f - phase) / 0.08f : 0.6f + 0.5f * phase;   // grows, then pops
                    if (s <= 0.05f) continue;
                    ps.pushPose();
                    ps.mulPose(Axis.YP.rotationDegrees(i * 40f + t * 0.6f));
                    ps.translate((float) Math.sin(t * 0.06f + i * 1.7f) * 2f * PX, y * PX, (-10f - (i % 3) * 1.5f) * PX);
                    ps.scale(s, s, s);
                    out.draw(ps, p.bubble, tex, true, 0xE0FFFFFF);
                    ps.popPose();
                }
            }
            case "cu_aura" -> {
                // void ring at the feet
                ps.pushPose();
                ps.translate(0, 23.7f * PX, 0);
                ps.mulPose(Axis.YP.rotationDegrees(t * 0.8f));
                out.draw(ps, p.cuRing, tex, true, 0xE0FFFFFF);
                ps.popPose();
                // void shards circling slowly; each one glitches (jumps and flickers) now and then
                for (int i = 0; i < 6; i++) {
                    int step = (int) (t / 8f) + i * 37;
                    boolean glitch = hash(step) < 0.25f;
                    float jx = glitch ? (hash(step + 5) - 0.5f) * 3f : 0f;
                    float jy = glitch ? (hash(step + 9) - 0.5f) * 3f : 0f;
                    float y = 5f + (i % 3) * 6.5f + (float) Math.sin(t * 0.07f + i) * 1.2f + jy;
                    ps.pushPose();
                    ps.mulPose(Axis.YP.rotationDegrees(t * 1.2f + i * 60));
                    ps.translate(jx * PX, y * PX, -11.5f * PX);
                    ps.mulPose(Axis.YP.rotationDegrees(t * 2f + i * 40));
                    out.draw(ps, p.cuShard, tex, true, glitch ? 0x90FFFFFF : WHITE);
                    ps.popPose();
                }
            }
            default -> {}
        }
    }

    // ---------------------------------------------------------------- boots

    private static void boots(String id, PoseStack ps, Out out, float t, int leg) {
        Parts p = parts;
        ResourceLocation tex = tex(id);
        switch (id) {
            case "boots_cloud" -> {
                float puff = 1f + 0.035f * (float) Math.sin(t * 0.15f + leg * 1.6f);
                ps.translate(0, 11f * PX, 0);
                ps.scale(puff, puff, puff);
                ps.translate(0, -11f * PX, 0);
                out.draw(ps, p.cloudBoot, tex, false, WHITE);
            }
            case "boots_flame" -> {
                out.draw(ps, p.flameBoot, tex, false, WHITE);
                out.draw(ps, p.flameBootSole, tex, true, WHITE);
                float[][] spots = {{-1.7f, -1.7f, 0.65f}, {1.7f, -1.7f, 0.65f}, {-1.7f, 1.7f, 0.75f}, {1.7f, 1.7f, 0.75f}, {0f, 2.1f, 0.95f}};
                for (int i = 0; i < spots.length; i++) {
                    float s = spots[i][2];
                    float flick = 1f + 0.22f * (float) Math.sin(t * 0.5f + i * 1.9f + leg * 3.1f);
                    ps.pushPose();
                    ps.translate(spots[i][0] * PX, 8.9f * PX, spots[i][1] * PX);
                    ps.scale(s, s * flick, s);
                    out.draw(ps, p.bootFlame, tex, true, WHITE);
                    ps.popPose();
                }
            }
            case "boots_snow" -> {
                out.draw(ps, p.snowBoot, tex, false, WHITE);
                int alpha = 170 + (int) (85 * Math.abs(Math.sin(t * 0.08f + leg)));
                out.draw(ps, p.snowCrystals, tex, true, alpha << 24 | 0xFFFFFF);
            }
            case "boots_winged" -> {
                out.draw(ps, p.wingBoot, tex, false, WHITE);
                float side = leg == 0 ? -1f : 1f;                       // wing on the outside of each foot
                float flap = 25f + 18f * (float) Math.sin(t * 0.35f + leg * 0.4f);
                ps.pushPose();
                ps.translate(side * 2.6f * PX, 9.6f * PX, 0.6f * PX);
                ps.mulPose(Axis.YP.rotationDegrees(side * -flap));
                out.draw(ps, p.wing, tex, false, WHITE);
                ps.popPose();
            }
            case "boots_slime" -> {
                float wob = 0.06f * (float) Math.sin(t * 0.22f + leg * 1.9f);
                ps.translate(0, 12f * PX, 0);
                ps.scale(1f + wob, 1f - wob, 1f + wob);
                ps.translate(0, -12f * PX, 0);
                out.draw(ps, p.slimeCore, tex, false, WHITE);
                out.draw(ps, p.slimeBoot, tex, false, 0xD8FFFFFF);
            }
            case "boots_rocket" -> {
                out.draw(ps, p.rocketBoot, tex, false, WHITE);
                // blue jet under the heel, pointing down and flickering
                float flick = 1f + 0.25f * (float) Math.sin(t * 0.9f + leg * 2.3f);
                ps.pushPose();
                ps.translate(0, 12.2f * PX, 1.4f * PX);
                ps.mulPose(Axis.XP.rotationDegrees(180));
                ps.scale(0.9f, 0.9f * flick, 0.9f);
                out.draw(ps, p.rocketFlame, tex, true, 0xE8FFFFFF);
                ps.popPose();
            }
            case "cu_boots" -> {
                out.draw(ps, p.cuBoot, tex, false, WHITE);
                out.draw(ps, p.cuBootGlow, tex, true, WHITE);
                // void bits rise from the sole and fade
                for (int i = 0; i < 3; i++) {
                    float phase = (t * 0.02f + i / 3f + leg * 0.17f) % 1f;
                    int alpha = (int) (230 * (1f - phase));
                    if (alpha < 8) continue;
                    float a = (i * 2.1f + leg) % 6.28f;
                    ps.pushPose();
                    ps.translate((float) Math.cos(a) * 2.9f * PX, (11.6f - phase * 5f) * PX, (float) Math.sin(a) * 2.9f * PX);
                    float s = 1f - phase * 0.6f;
                    ps.scale(s, s, s);
                    out.draw(ps, p.cuBit, tex, true, alpha << 24 | 0xFFFFFF);
                    ps.popPose();
                }
            }
            default -> {}
        }
    }

    // ---------------------------------------------------------------- model definitions

    /** Builds one model part out of cubes (one child per cube so each cube can have its own pivot/rotation). */
    private static final class B {
        private final MeshDefinition mesh = new MeshDefinition();
        private int n;

        B box(int swatch, float x, float y, float z, float w, float h, float d) {
            return box(swatch, x, y, z, w, h, d, 0, 0, 0, 0, 0, 0);
        }

        /** Cube at (x,y,z) size (w,h,d) relative to a pivot at (px,py,pz), rotated (degrees) about that pivot. */
        B box(int swatch, float x, float y, float z, float w, float h, float d,
              float px, float py, float pz, float rx, float ry, float rz) {
            mesh.getRoot().addOrReplaceChild("c" + n++,
                    CubeListBuilder.create().texOffs((swatch % 2) * 32, (swatch / 2) * 16)
                            .addBox(x, y, z, w, h, d, new CubeDeformation(0)),
                    PartPose.offsetAndRotation(px, py, pz, rad(rx), rad(ry), rad(rz)));
            return this;
        }

        /** Square frame (crown band) of 4 cubes: outer half-size, top y, height, wall thickness. */
        B frame(int swatch, float half, float y, float h, float wall) {
            box(swatch, -half, y, -half, half * 2, h, wall);
            box(swatch, -half, y, half - wall, half * 2, h, wall);
            box(swatch, -half, y, -half + wall, wall, h, half * 2 - wall * 2);
            box(swatch, half - wall, y, -half + wall, wall, h, half * 2 - wall * 2);
            return this;
        }

        /** Ring of n flat segments at a radius (octagon-like circle made of cubes). */
        B ring(int swatch, int count, float radius, float y, float height, float width) {
            float len = (float) (2 * radius * Math.tan(Math.PI / count)) + 0.1f;
            for (int k = 0; k < count; k++) {
                box(swatch, -len / 2, y - height / 2, -radius - width / 2, len, height, width, 0, 0, 0, 0, k * 360f / count, 0);
            }
            return this;
        }

        ModelPart bake() {
            return LayerDefinition.create(mesh, 64, 64).bakeRoot();
        }

        private static float rad(float deg) {
            return deg * (float) Math.PI / 180f;
        }
    }

    /** A flame tongue with its pivot at the bottom (grows upwards). */
    private static ModelPart flame(int base, int body, int tip) {
        return new B()
                .box(base, -0.9f, -1.2f, -0.5f, 1.8f, 1.2f, 1.0f)
                .box(body, -0.7f, -2.8f, -0.4f, 1.4f, 1.8f, 0.8f)
                .box(tip, -0.4f, -3.9f, -0.3f, 0.8f, 1.3f, 0.6f)
                .bake();
    }

    /** Deterministic 0..1 noise for glitch effects (same for every player watching, no Random state). */
    private static float hash(int n) {
        n = (n << 13) ^ n;
        return ((n * (n * n * 15731 + 789221) + 1376312589) & 0x7fffffff) / (float) 0x7fffffff;
    }

    /** A curved horn with its pivot at the base; side -1 bends towards -x (right side of the head), +1 towards +x. */
    private static ModelPart horn(int side) {
        float s = side;
        return new B()
                .box(0, -0.9f, -1.6f, -0.9f, 1.8f, 1.6f, 1.8f)
                .box(0, s * 0.5f - 0.7f, -3.0f, -0.7f, 1.4f, 1.6f, 1.4f)
                .box(0, s * 1.2f - 0.5f, -4.2f, -0.5f, 1.0f, 1.4f, 1.0f)
                .box(1, s * 1.9f - 0.3f, -5.1f, -0.3f, 0.6f, 1.1f, 0.6f)
                .bake();
    }

    private static final class Parts {
        // hats
        final ModelPart sunHalo;
        final ModelPart frostHalo;
        final ModelPart flameCrown;
        final ModelPart crownFlame;
        final ModelPart starCrown;
        final ModelPart star;
        // auras
        final ModelPart shard;
        final ModelPart runeRingOuter;
        final ModelPart runeRingInner;
        final ModelPart runeOrb;
        final ModelPart petal;
        // boots
        final ModelPart cloudBoot;
        final ModelPart flameBoot;
        final ModelPart flameBootSole;
        final ModelPart bootFlame;
        final ModelPart snowBoot;
        final ModelPart snowCrystals;
        // more hats, auras and boots
        final ModelPart catEar;
        final ModelPart hornRight;
        final ModelPart hornLeft;
        final ModelPart wizardHat;
        final ModelPart wizardStars;
        final ModelPart planetWorld;
        final ModelPart planetRed;
        final ModelPart planetRinged;
        final ModelPart heart;
        final ModelPart wingBoot;
        final ModelPart wing;
        final ModelPart slimeBoot;
        final ModelPart slimeCore;
        final ModelPart headphones;
        final ModelPart headphoneRing;
        final ModelPart bubble;
        final ModelPart rocketBoot;
        final ModelPart rocketFlame;
        // Corrupted Universe event
        final ModelPart cuCrown;
        final ModelPart cuCrownGlow;
        final ModelPart cuBit;
        final ModelPart cuShard;
        final ModelPart cuRing;
        final ModelPart cuBoot;
        final ModelPart cuBootGlow;

        Parts() {
            // Headphones: band over the head, big cups with grey cushions; the glowing rings are drawn separately.
            headphones = new B()
                    .box(0, -4.6f, -9.0f, -0.9f, 9.2f, 0.9f, 1.8f)
                    .box(0, -4.9f, -8.6f, -0.8f, 0.8f, 3.2f, 1.6f)
                    .box(0, 4.1f, -8.6f, -0.8f, 0.8f, 3.2f, 1.6f)
                    .box(0, -5.6f, -5.6f, -1.9f, 1.4f, 4.0f, 3.8f)
                    .box(0, 4.2f, -5.6f, -1.9f, 1.4f, 4.0f, 3.8f)
                    .box(2, -4.3f, -5.2f, -1.6f, 0.3f, 3.2f, 3.2f)
                    .box(2, 4.0f, -5.2f, -1.6f, 0.3f, 3.2f, 3.2f)
                    .bake();
            headphoneRing = new B()
                    .box(1, -0.45f, -1.6f, -1.6f, 0.9f, 0.5f, 3.2f)
                    .box(1, -0.45f, 1.1f, -1.6f, 0.9f, 0.5f, 3.2f)
                    .box(1, -0.45f, -1.1f, -1.6f, 0.9f, 2.2f, 0.5f)
                    .box(1, -0.45f, -1.1f, 1.1f, 0.9f, 2.2f, 0.5f)
                    .bake();

            // Bubble: a see-through cube with a bright shine in one corner.
            bubble = new B()
                    .box(0, -1.1f, -1.1f, -1.1f, 2.2f, 2.2f, 2.2f)
                    .box(1, -0.8f, -0.9f, -1.15f, 0.5f, 0.5f, 0.1f)
                    .bake();

            // Rocket boots: metal boot with a red stripe and a nozzle at the heel; the flame is drawn below it.
            rocketBoot = new B()
                    .box(0, -2.5f, 8.8f, -2.5f, 5f, 2.9f, 5f)
                    .box(0, -2.0f, 10.4f, -3.1f, 4f, 1.3f, 0.6f)
                    .box(1, -2.55f, 9.6f, -2.55f, 5.1f, 0.6f, 5.1f)
                    .box(2, -1.2f, 11.6f, 0.4f, 2.4f, 0.7f, 2.0f)
                    .bake();
            rocketFlame = flame(3, 3, 3);

            // Corrupted crown: black band with a purple glowing seam, uneven broken spikes with bright tips.
            float[] spikes = {2.8f, 1.6f, 3.4f, 1.9f, 2.5f, 1.3f, 3.1f, 2.1f};
            B cc = new B().frame(0, 5.2f, -9.5f, 2f, 0.8f).frame(3, 5.4f, -7.9f, 0.5f, 1.2f);
            B cg = new B().frame(1, 5.35f, -8.9f, 0.4f, 0.15f);
            for (int k = 0; k < 8; k++) {
                float h = spikes[k];
                cc.box(3, -0.6f, -9.5f - h, -5.4f, 1.2f, h, 1.0f, 0, 0, 0, 0, k * 45, 0);
                cg.box(1, -0.35f, -9.5f - h - 0.9f, -5.25f, 0.7f, 1.0f, 0.7f, 0, 0, 0, 0, k * 45, 0);
                cg.box(2, -0.2f, -9.5f - h - 1.5f, -5.1f, 0.4f, 0.6f, 0.4f, 0, 0, 0, 0, k * 45, 0);
            }
            cuCrown = cc.bake();
            cuCrownGlow = cg.bake();
            cuBit = new B().box(1, -0.5f, -0.5f, -0.5f, 1f, 1f, 1f).box(2, -0.25f, -0.25f, -0.55f, 0.5f, 0.5f, 0.2f).bake();

            // Void shard: a tall black crystal with a purple seam and bright tips.
            cuShard = new B()
                    .box(0, -0.7f, -2.6f, -0.7f, 1.4f, 5.2f, 1.4f, 0, 0, 0, 0, 45, 0)
                    .box(1, -0.15f, -2.2f, -0.78f, 0.3f, 4.4f, 0.2f, 0, 0, 0, 0, 45, 0)
                    .box(2, -0.35f, -3.6f, -0.35f, 0.7f, 1f, 0.7f, 0, 0, 0, 0, 45, 0)
                    .box(1, -0.35f, 2.6f, -0.35f, 0.7f, 1f, 0.7f, 0, 0, 0, 0, 45, 0)
                    .bake();
            B ring = new B().ring(1, 16, 9.5f, 0, 0.3f, 0.7f);
            for (int k = 0; k < 8; k++) ring.box(0, -0.4f, -0.3f, -10.9f, 0.8f, 0.6f, 0.8f, 0, 0, 0, 0, k * 45 + 11f, 0);
            cuRing = ring.bake();

            // Void walkers: black boots with glowing purple cracks and a purple sole.
            cuBoot = new B()
                    .box(0, -2.5f, 8.8f, -2.5f, 5f, 2.9f, 5f)
                    .box(0, -2.0f, 10.4f, -3.1f, 4f, 1.3f, 0.6f)
                    .bake();
            cuBootGlow = new B()
                    .box(1, -2.6f, 11.6f, -3.2f, 5.2f, 0.5f, 5.8f)
                    .box(1, -2.6f, 9.2f, -1.4f, 0.2f, 1.6f, 0.3f)
                    .box(1, -2.6f, 10.4f, -1.1f, 0.2f, 0.3f, 1.6f)
                    .box(1, 2.4f, 9.6f, 0.6f, 0.2f, 1.4f, 0.3f)
                    .box(1, 2.4f, 9.4f, -0.8f, 0.2f, 0.3f, 1.5f)
                    .box(1, -1.2f, 9.0f, -3.15f, 0.3f, 1.3f, 0.2f)
                    .box(2, 0.6f, 11.0f, -3.2f, 0.3f, 0.3f, 0.2f)
                    .bake();

            // Cat ear: stepped triangle, pivot at its base, pink inside facing forward.
            catEar = new B()
                    .box(0, -1.5f, -1.8f, -0.6f, 3.0f, 1.8f, 1.2f)
                    .box(0, -1.1f, -3.0f, -0.6f, 2.2f, 1.2f, 1.2f)
                    .box(0, -0.6f, -3.9f, -0.6f, 1.2f, 0.9f, 1.2f)
                    .box(1, -0.9f, -2.7f, -0.75f, 1.8f, 2.2f, 0.2f)
                    .bake();

            // Devil horns: segments stepping up and outwards, dark tip.
            hornRight = horn(-1);
            hornLeft = horn(1);

            // Wizard hat: wide brim, stepped cone leaning back, gold band; glowing star and tip drawn separately.
            wizardHat = new B()
                    .box(1, -6.0f, -8.7f, -6.0f, 12f, 0.8f, 12f)
                    .box(0, -4.2f, -10.6f, -4.2f, 8.4f, 1.9f, 8.4f)
                    .box(2, -4.35f, -9.9f, -4.35f, 8.7f, 0.9f, 8.7f)
                    .box(0, -3.3f, -12.4f, -3.0f, 6.6f, 1.8f, 6.6f)
                    .box(0, -2.5f, -14.0f, -2.0f, 5.0f, 1.6f, 5.0f)
                    .box(0, -1.7f, -15.4f, -0.9f, 3.4f, 1.4f, 3.4f)
                    .box(1, -1.0f, -16.6f, 0.4f, 2.0f, 1.2f, 2.0f)
                    .bake();
            wizardStars = new B()
                    // diamond stars: each cube rotates about its own centre (pivot = star position)
                    .box(3, -0.7f, -0.7f, -0.2f, 1.4f, 1.4f, 0.4f, 0f, -10.2f, -4.5f, 0, 0, 45)
                    .box(3, -0.4f, -0.4f, -0.15f, 0.8f, 0.8f, 0.3f, 1.6f, -11.6f, -3.15f, 0, 0, 45)
                    .box(3, -0.35f, -0.35f, -0.15f, 0.7f, 0.7f, 0.3f, -1.2f, -13.2f, -2.15f, 0, 0, 45)
                    .box(3, -0.6f, -17.6f, 0.8f, 1.2f, 1.2f, 1.2f)
                    .bake();

            // Orbit: a little world, a red planet and a ringed sand planet.
            planetWorld = new B().box(0, -1.3f, -1.3f, -1.3f, 2.6f, 2.6f, 2.6f).bake();
            planetRed = new B().box(1, -0.9f, -0.9f, -0.9f, 1.8f, 1.8f, 1.8f).bake();
            planetRinged = new B()
                    .box(2, -1.1f, -1.1f, -1.1f, 2.2f, 2.2f, 2.2f)
                    .box(3, -2.4f, -0.15f, -2.4f, 4.8f, 0.3f, 4.8f, 0, 0, 0, 0, 0, 20)
                    .bake();

            // Pixel heart in the XY plane, facing outwards.
            heart = new B()
                    .box(0, -2.0f, -2.0f, -0.3f, 1.8f, 1.0f, 0.6f)
                    .box(0, 0.2f, -2.0f, -0.3f, 1.8f, 1.0f, 0.6f)
                    .box(0, -2.0f, -1.0f, -0.3f, 4.0f, 1.0f, 0.6f)
                    .box(0, -1.4f, 0.0f, -0.3f, 2.8f, 1.0f, 0.6f)
                    .box(0, -0.6f, 1.0f, -0.3f, 1.2f, 0.8f, 0.6f)
                    .box(1, -1.6f, -1.8f, -0.4f, 0.6f, 0.6f, 0.2f)
                    .bake();

            // Winged boots: gold boot with a dark sole; the wing is a fan of feathers with its pivot at the ankle.
            wingBoot = new B()
                    .box(0, -2.5f, 8.8f, -2.5f, 5f, 2.9f, 5f)
                    .box(0, -2.0f, 10.4f, -3.1f, 4f, 1.3f, 0.6f)
                    .box(1, -2.6f, 11.6f, -3.2f, 5.2f, 0.6f, 5.8f)
                    .bake();
            wing = new B()
                    .box(2, -0.2f, -1.4f, 0f, 0.4f, 1.4f, 3.4f)
                    .box(2, -0.2f, -2.4f, 0.4f, 0.4f, 1.0f, 2.8f)
                    .box(3, -0.2f, -3.2f, 0.8f, 0.4f, 0.8f, 2.0f)
                    .box(3, -0.2f, 0f, 0.6f, 0.4f, 0.8f, 2.2f)
                    .bake();

            // Slime boots: a translucent slime cube with a solid core.
            slimeBoot = new B().box(0, -2.9f, 8.3f, -2.9f, 5.8f, 3.9f, 5.8f).bake();
            slimeCore = new B().box(1, -1.7f, 9.4f, -1.7f, 3.4f, 2.2f, 3.4f).bake();

            // Golden ring with 8 sun rays and 4 white-hot nodes.
            B sun = new B().ring(0, 8, 5f, 0, 1f, 1f);
            for (int k = 0; k < 8; k++) sun.box(1, -0.4f, -0.4f, -7.4f, 0.8f, 0.8f, 1.7f, 0, 0, 0, 0, k * 45 + 22.5f, 0);
            for (int k = 0; k < 4; k++) sun.box(3, -0.65f, -0.65f, -5.65f, 1.3f, 1.3f, 1.3f, 0, 0, 0, 0, k * 90, 0);
            sunHalo = sun.bake();

            // Icy ring with icicles hanging below and crystals pointing up.
            B frost = new B().ring(0, 8, 5f, 0, 1f, 1f);
            for (int k = 0; k < 4; k++) {
                frost.box(1, -0.4f, 0.4f, -5.4f, 0.8f, 2.4f, 0.8f, 0, 0, 0, 0, k * 90 + 45, 0);
                frost.box(1, -0.3f, 0.4f, -5.3f, 0.6f, 1.3f, 0.6f, 0, 0, 0, 0, k * 90 + 22.5f, 0);
                frost.box(2, -0.5f, -2.6f, -5.5f, 1f, 2.2f, 1f, 0, 0, 0, 0, k * 90, 0);
                frost.box(1, -0.3f, -3.4f, -5.3f, 0.6f, 0.9f, 0.6f, 0, 0, 0, 0, k * 90, 0);
            }
            frostHalo = frost.bake();

            // Crown band (dark gold) with gold rims and a ruby on every side; flames are drawn on top.
            B fc = new B().frame(0, 5.2f, -9.5f, 2f, 0.8f).frame(1, 5.4f, -9.9f, 0.5f, 1.2f).frame(1, 5.4f, -7.9f, 0.5f, 1.2f);
            for (int k = 0; k < 4; k++) fc.box(4, -0.8f, -9.2f, -5.7f, 1.6f, 1.4f, 0.6f, 0, 0, 0, 0, k * 90, 0);
            flameCrown = fc.bake();
            crownFlame = flame(5, 2, 3);

            // Gold crown with posts, corner points and sapphires; a 4-point star sits on every post.
            B sc = new B().frame(0, 5.2f, -9.5f, 2f, 0.8f).frame(1, 5.4f, -9.9f, 0.5f, 1.2f).frame(1, 5.4f, -7.9f, 0.5f, 1.2f);
            for (int k = 0; k < 4; k++) {
                sc.box(3, -0.7f, -9.1f, -5.7f, 1.4f, 1.2f, 0.6f, 0, 0, 0, 0, k * 90, 0);
                sc.box(1, -0.4f, -11.4f, -5.2f, 0.8f, 1.6f, 0.8f, 0, 0, 0, 0, k * 90, 0);
                sc.box(1, -0.5f, -11.6f, -5.3f, 1f, 1.8f, 1f, 0, 0, 0, 0, k * 90 + 45, 0);
            }
            starCrown = sc.bake();
            star = new B()
                    .box(2, -0.9f, -0.9f, -0.3f, 1.8f, 1.8f, 0.6f, 0, 0, 0, 0, 0, 45)
                    .box(2, -0.3f, -2f, -0.25f, 0.6f, 4f, 0.5f)
                    .box(2, -2f, -0.3f, -0.25f, 4f, 0.6f, 0.5f)
                    .box(1, -0.35f, -0.35f, -0.4f, 0.7f, 0.7f, 0.8f)
                    .bake();

            // Electric shard: translucent crystal with a white-hot core and blue tips.
            shard = new B()
                    .box(0, -0.6f, -2f, -0.6f, 1.2f, 4f, 1.2f, 0, 0, 0, 0, 45, 0)
                    .box(1, -0.25f, -1.6f, -0.25f, 0.5f, 3.2f, 0.5f, 0, 0, 0, 0, 45, 0)
                    .box(2, -0.35f, -3f, -0.35f, 0.7f, 1f, 0.7f, 0, 0, 0, 0, 45, 0)
                    .box(2, -0.35f, 2f, -0.35f, 0.7f, 1f, 0.7f, 0, 0, 0, 0, 45, 0)
                    .bake();

            // Two flat rings of rune tiles and small floating rune cubes.
            B outer = new B();
            for (int k = 0; k < 12; k++) outer.box(1, -1.9f, -0.2f, -12.8f, 3.8f, 0.4f, 1.6f, 0, 0, 0, 0, k * 30, 0);
            for (int k = 0; k < 12; k++) outer.box(2, -0.3f, -0.3f, -13.9f, 0.6f, 0.6f, 0.6f, 0, 0, 0, 0, k * 30 + 15, 0);
            runeRingOuter = outer.bake();
            B inner = new B();
            for (int k = 0; k < 8; k++) inner.box(1, -1.6f, -0.2f, -8.9f, 3.2f, 0.4f, 1.4f, 0, 0, 0, 0, k * 45, 0);
            runeRingInner = inner.bake();
            runeOrb = new B().box(1, -0.8f, -0.8f, -0.8f, 1.6f, 1.6f, 1.6f).box(0, -0.5f, -0.5f, -0.5f, 1f, 1f, 1f).bake();

            // Cherry petal: flat, rounded with a light tip.
            petal = new B()
                    .box(0, -1.2f, -0.2f, -0.8f, 2.4f, 0.4f, 1.6f)
                    .box(1, 1.2f, -0.2f, -0.5f, 1.0f, 0.4f, 1.0f)
                    .box(2, -1.8f, -0.15f, -0.4f, 0.6f, 0.3f, 0.8f)
                    .bake();

            // Cloud boots: puffy blocks around the foot.
            cloudBoot = new B()
                    .box(0, -2.6f, 9.6f, -2.6f, 5.2f, 2.6f, 5.2f)
                    .box(1, -3.4f, 10.2f, -1.6f, 1.4f, 1.8f, 3.2f)
                    .box(1, 2.0f, 10.0f, -1.2f, 1.4f, 2.0f, 2.6f)
                    .box(0, -1.8f, 10.6f, -3.5f, 3.6f, 1.6f, 1.4f)
                    .box(1, -2.0f, 10.0f, 2.2f, 4.0f, 2.0f, 1.4f)
                    .box(0, -1.4f, 9.0f, -3.0f, 2.2f, 1.2f, 1.2f)
                    .box(2, -2.4f, 12.0f, -2.4f, 4.8f, 0.4f, 4.8f)
                    .bake();

            // Fire boots: charred boot, glowing ember sole, flames drawn at the ankle.
            flameBoot = new B()
                    .box(0, -2.5f, 8.8f, -2.5f, 5f, 2.9f, 5f)
                    .box(0, -2.0f, 10.4f, -3.1f, 4f, 1.3f, 0.6f)
                    .bake();
            flameBootSole = new B().box(1, -2.6f, 11.6f, -3.2f, 5.2f, 0.6f, 5.8f).bake();
            bootFlame = flame(1, 2, 3);

            // Snow boots: white boot, fluffy cuff, ice sole and glowing ice crystals.
            snowBoot = new B()
                    .box(0, -2.5f, 9.0f, -2.5f, 5f, 2.6f, 5f)
                    .box(3, -2.9f, 8.0f, -2.9f, 5.8f, 1.4f, 5.8f)
                    .box(1, -2.6f, 11.6f, -3.2f, 5.2f, 0.5f, 5.8f)
                    .box(2, -2.0f, 10.4f, -3.1f, 4f, 1.3f, 0.6f)
                    .bake();
            snowCrystals = new B()
                    .box(4, -0.5f, -0.5f, -0.5f, 1f, 1f, 1f, 2.9f, 10.2f, 0f, 45, 0, 45)
                    .box(4, -0.5f, -0.5f, -0.5f, 1f, 1f, 1f, -2.9f, 10.2f, 0f, 45, 0, 45)
                    .box(4, -0.4f, -0.4f, -0.4f, 0.8f, 0.8f, 0.8f, 0f, 10.0f, 2.9f, 45, 0, 45)
                    .bake();
        }
    }
}
