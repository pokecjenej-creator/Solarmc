package dev.rclient.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rclient.cosmetic.data.CosmeticDef;
import dev.rclient.cosmetic.data.DataModels;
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
import java.util.List;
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

    /** Every model this class draws, per slot (store icons are rendered from these, see the client game test). */
    public static final List<String> HATS = List.of("halo_sun", "halo_frost", "crown_flame", "crown_star", "cat_ears",
            "horns_devil", "wizard_hat", "headphones", "cu_crown", "bunny_ears", "top_hat", "propeller_cap",
            "viking_helmet", "flower_crown", "halo_solar_plus");
    public static final List<String> AURAS = List.of("aura_sparks", "aura_enchant", "aura_cherry", "aura_orbit",
            "aura_hearts", "aura_bubbles", "cu_aura", "aura_fireflies", "aura_snow", "aura_notes", "aura_butterflies",
            "aura_galaxy");
    public static final List<String> BOOTS = List.of("boots_cloud", "boots_flame", "boots_snow", "boots_winged",
            "boots_slime", "boots_rocket", "cu_boots", "boots_skates", "boots_lava", "boots_ninja", "boots_crystal",
            "boots_bunny");

    /**
     * Draws one item on its own, without a player (store icons): hats from the head pivot, auras from the model
     * root, boots on both feet (leg pivots of the vanilla player model).
     */
    public static void drawItem(String slot, String id, PoseStack ps, Out out, float t) {
        drawItem(slot, id, ps, out, t, 1.9f);
    }

    /** Same, with the feet legX pixels left and right of the centre (1.9 on a player; more spreads them for icons). */
    public static void drawItem(String slot, String id, PoseStack ps, Out out, float t, float legX) {
        if (parts == null) parts = new Parts();
        CosmeticDef def = DataModels.def(id);
        if (def != null) {
            if (def.attach() == CosmeticDef.Attach.LEGS) {
                for (int i = 0; i < 2; i++) {
                    ps.pushPose();
                    ps.translate((i == 0 ? -legX : legX) * PX, 12f * PX, 0);
                    DataModels.draw(id, ps, out, t, false, 0, null);
                    ps.popPose();
                }
            } else {
                DataModels.draw(id, ps, out, t, false, 0, null);
            }
            return;
        }
        switch (slot) {
            case "hat" -> hat(id, ps, out, t);
            case "aura" -> aura(id, ps, out, t);
            case "boots" -> {
                for (int i = 0; i < 2; i++) {
                    ps.pushPose();
                    ps.translate((i == 0 ? -legX : legX) * PX, 12f * PX, 0);
                    boots(id, ps, out, t, i);
                    ps.popPose();
                }
            }
            default -> {}
        }
    }

    /** Draws every cosmetic this player has equipped (not the cape). root may be null (1.21.1 has no model root). */
    public static void render(PoseStack ps, UUID uuid, float t, HumanoidModel<?> model, ModelPart root, Out out) {
        String hat = CapeManager.hatFor(uuid);
        String aura = CapeManager.auraFor(uuid);
        String boots = CapeManager.bootsFor(uuid);
        String back = CapeManager.backFor(uuid);
        String face = CapeManager.faceFor(uuid);
        String pet = CapeManager.petFor(uuid);
        if (hat == null && aura == null && boots == null && back == null && face == null && pet == null) return;
        if (parts == null) parts = new Parts();

        // 1.0.22 data-driven items (JSON models); the older items below stay hand-written
        boolean moving = Math.abs(model.rightLeg.xRot) > 0.15f;
        float headYaw = model.head.yRot * 180f / (float) Math.PI;
        for (String id : new String[]{back, face, pet, hat, aura, boots}) {
            CosmeticDef def = id == null ? null : DataModels.def(id);
            if (def == null) continue;
            drawData(id, def, ps, model, root, out, t, moving, headYaw, uuid);
            if (id.equals(hat)) hat = null;
            if (id.equals(aura)) aura = null;
            if (id.equals(boots)) boots = null;
        }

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

    /** Draws a JSON model at its attach point on the player model. */
    private static void drawData(String id, CosmeticDef def, PoseStack ps, HumanoidModel<?> model, ModelPart root, Out out,
                                 float t, boolean moving, float headYaw, UUID uuid) {
        if (def.attach() == CosmeticDef.Attach.LEGS) {
            for (int i = 0; i < 2; i++) {
                ModelPart leg = i == 0 ? model.rightLeg : model.leftLeg;
                if (!leg.visible) continue;
                ps.pushPose();
                if (root != null) root.translateAndRotate(ps);
                leg.translateAndRotate(ps);
                DataModels.draw(id, ps, out, t, moving, headYaw, uuid);
                ps.popPose();
            }
            return;
        }
        ps.pushPose();
        if (root != null) root.translateAndRotate(ps);
        switch (def.attach()) {
            case HEAD -> {
                if (!model.head.visible) { ps.popPose(); return; }
                model.head.translateAndRotate(ps);
            }
            case BODY -> model.body.translateAndRotate(ps);
            case BACK -> {
                model.body.translateAndRotate(ps);
                ps.translate(0, 0, 2f * PX);
            }
            // pets float beside the right shoulder, a bit above it
            case SHOULDER -> ps.translate(-11f * PX, -6f * PX, 0);
            default -> {}
        }
        DataModels.draw(id, ps, out, t, moving, headYaw, uuid);
        ps.popPose();
    }

    private static ResourceLocation tex(String id) {
        return TEXTURES.computeIfAbsent(id, k -> Gfx.id("rclient", "textures/cosmetics/" + k + ".png"));
    }

    // ---------------------------------------------------------------- hats

    private static void hat(String id, PoseStack ps, Out out, float t) {
        Parts p = parts;
        ResourceLocation tex = tex(id);
        switch (id) {
            // the Solar+ halo: the sun halo in cyan (its own texture)
            case "halo_sun", "halo_solar_plus" -> {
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
            case "bunny_ears" -> {
                for (int side = -1; side <= 1; side += 2) {
                    ps.pushPose();
                    ps.translate(side * 2.0f * PX, -8f * PX, 0.4f * PX);
                    ps.mulPose(Axis.ZP.rotationDegrees(side * 9f));
                    ps.mulPose(Axis.XP.rotationDegrees(-8f));
                    out.draw(ps, p.bunnyEarLow, tex, false, WHITE);
                    ps.translate(0, -3.4f * PX, 0);
                    // the +x ear flops over outwards, the other one sways a little
                    float bend = side > 0 ? 62f + (float) Math.sin(t * 0.05f) * 5f : (float) Math.sin(t * 0.07f) * 5f;
                    ps.mulPose(Axis.ZP.rotationDegrees(side * bend));
                    out.draw(ps, p.bunnyEarTop, tex, false, WHITE);
                    ps.popPose();
                }
            }
            case "top_hat" -> {
                // tilted a little, about the top of the head
                ps.translate(0, -8f * PX, 0);
                ps.mulPose(Axis.ZP.rotationDegrees(-6f));
                ps.translate(0, 8f * PX, 0);
                out.draw(ps, p.topHat, tex, false, WHITE);
            }
            case "propeller_cap" -> {
                out.draw(ps, p.propCap, tex, false, WHITE);
                ps.translate(0, -11.8f * PX, 0);
                ps.mulPose(Axis.YP.rotationDegrees(t * 30f));
                out.draw(ps, p.propeller, tex, false, WHITE);
            }
            case "viking_helmet" -> {
                out.draw(ps, p.viking, tex, false, WHITE);
                for (int side = -1; side <= 1; side += 2) {
                    ps.pushPose();
                    ps.translate(side * 4.4f * PX, -7.6f * PX, 0);
                    out.draw(ps, side < 0 ? p.vikingHornRight : p.vikingHornLeft, tex, false, WHITE);
                    ps.popPose();
                }
            }
            case "flower_crown" -> out.draw(ps, p.flowerCrown, tex, false, WHITE);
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
            case "aura_fireflies" -> {
                for (int i = 0; i < 9; i++) {
                    float a = i * 40f + t * 0.6f + (float) Math.sin(t * 0.021f + i * 1.3f) * 35f;
                    float r = 9f + 3.5f * (float) Math.sin(t * 0.017f + i * 2.4f);
                    float y = 12f + 10f * (float) Math.sin(t * 0.013f + i * 1.9f);
                    float blink = (float) Math.max(0, Math.sin(t * 0.09f + i * 2.7f));
                    int alpha = 70 + (int) (185 * blink);
                    float s = 0.8f + 0.3f * blink;
                    ps.pushPose();
                    ps.mulPose(Axis.YP.rotationDegrees(a));
                    ps.translate(0, y * PX, -r * PX);
                    ps.scale(s, s, s);
                    out.draw(ps, p.firefly, tex, true, alpha << 24 | 0xFFFFFF);
                    ps.popPose();
                }
            }
            case "aura_snow" -> {
                for (int i = 0; i < 12; i++) {
                    float phase = (t * 0.004f + i / 12f) % 1f;           // 0 = above the head, 1 = feet
                    float y = -9f + phase * 33f;
                    float fade = Math.min(1f, Math.min(phase * 6f, (1f - phase) * 6f));
                    int alpha = (int) (235 * fade);
                    if (alpha < 8) continue;
                    ps.pushPose();
                    ps.mulPose(Axis.YP.rotationDegrees(i * 30f + (float) Math.sin(t * 0.03f + i) * 12f));
                    ps.translate((float) Math.sin(t * 0.05f + i * 1.7f) * 1.5f * PX, y * PX, (-9f - (i % 3) * 2f) * PX);
                    ps.mulPose(Axis.ZP.rotationDegrees(t * 1.5f + i * 20f));
                    out.draw(ps, p.snowflake, tex, true, alpha << 24 | 0xFFFFFF);
                    ps.popPose();
                }
            }
            case "aura_notes" -> {
                int[] colors = {0xFF5A8A, 0x5AC8FF, 0xFFD84A, 0x7AE85A, 0xC77AFF, 0xFF9A4A};
                for (int i = 0; i < 6; i++) {
                    float phase = (t * 0.0055f + i / 6f) % 1f;          // 0 = waist, 1 = above the head
                    float y = 16f - phase * 26f;
                    float fade = Math.min(1f, Math.min(phase * 5f, (1f - phase) * 4f));
                    int alpha = (int) (245 * fade);
                    if (alpha < 8) continue;
                    float sc = 0.9f + 0.2f * phase;
                    ps.pushPose();
                    ps.mulPose(Axis.YP.rotationDegrees(i * 60f + t * 1.1f));
                    ps.translate(0, y * PX, -11f * PX);
                    ps.mulPose(Axis.ZP.rotationDegrees((float) Math.sin(t * 0.1f + i * 1.4f) * 14f));
                    ps.scale(sc, sc, sc);
                    out.draw(ps, i % 2 == 0 ? p.noteSingle : p.noteDouble, tex, true, alpha << 24 | colors[i]);
                    ps.popPose();
                }
            }
            case "aura_butterflies" -> {
                int[] colors = {0xFF9A2A, 0x4AB8FF, 0xFF6BD8};
                for (int i = 0; i < 3; i++) {
                    float dir = i == 1 ? -1f : 1f;
                    float a = t * 1.6f * dir + i * 120f;
                    float y = 4f + i * 6f + (float) Math.sin(t * 0.06f + i * 2f) * 2.5f;
                    float r = 11f + (float) Math.sin(t * 0.03f + i) * 2f;
                    float flap = 15f + 55f * (float) Math.abs(Math.sin(t * 0.55f + i));
                    ps.pushPose();
                    ps.mulPose(Axis.YP.rotationDegrees(a));
                    ps.translate(0, y * PX, -r * PX);
                    ps.mulPose(Axis.YP.rotationDegrees(dir * 90f));     // fly along the circle
                    ps.mulPose(Axis.XP.rotationDegrees(-15f));
                    out.draw(ps, p.butterflyBody, tex, false, WHITE);
                    int argb = 0xFF000000 | colors[i];
                    ps.pushPose();
                    ps.mulPose(Axis.ZP.rotationDegrees(-flap));
                    out.draw(ps, p.butterflyWingRight, tex, false, argb);
                    ps.popPose();
                    ps.pushPose();
                    ps.mulPose(Axis.ZP.rotationDegrees(flap));
                    out.draw(ps, p.butterflyWingLeft, tex, false, argb);
                    ps.popPose();
                    ps.popPose();
                }
            }
            case "aura_galaxy" -> {
                ps.pushPose();
                ps.translate(0, 23.6f * PX, 0);
                ps.mulPose(Axis.YP.rotationDegrees(-t * 0.9f));
                out.draw(ps, p.galaxyDisc, tex, true, 0xE8FFFFFF);
                ps.popPose();
                for (int i = 0; i < 7; i++) {                           // stars drifting up from the disc
                    float phase = (t * 0.004f + i / 7f) % 1f;
                    int alpha = (int) (240 * Math.min(1f, (1f - phase) * 3f) * Math.min(1f, phase * 8f));
                    if (alpha < 8) continue;
                    float tw = 0.7f + 0.3f * (float) Math.abs(Math.sin(t * 0.2f + i));
                    ps.pushPose();
                    ps.mulPose(Axis.YP.rotationDegrees(i * 51.4f - t * 0.9f));
                    ps.translate(0, (23f - phase * 18f) * PX, (-4f - (i % 3) * 3f) * PX);
                    ps.scale(tw, tw, tw);
                    out.draw(ps, p.galaxyStar, tex, true, alpha << 24 | 0xFFFFFF);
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
            case "boots_skates" -> out.draw(ps, p.skateBoot, tex, false, WHITE);
            case "boots_lava" -> {
                out.draw(ps, p.lavaBoot, tex, false, WHITE);
                int b = 200 + (int) (55 * Math.sin(t * 0.12f + leg * 1.7f));
                out.draw(ps, p.lavaGlow, tex, true, 0xFF000000 | b << 16 | b << 8 | b);
                for (int i = 0; i < 2; i++) {                          // embers rising from the cuff
                    float phase = (t * 0.025f + i * 0.5f + leg * 0.23f) % 1f;
                    int alpha = (int) (230 * (1f - phase));
                    if (alpha < 8) continue;
                    float a = (i * 2.6f + leg * 1.3f) % 6.28f;
                    float sc = 0.7f - phase * 0.4f;
                    ps.pushPose();
                    ps.translate((float) Math.cos(a) * 2.2f * PX, (8.4f - phase * 5f) * PX, (float) Math.sin(a) * 2.2f * PX);
                    ps.scale(sc, sc, sc);
                    out.draw(ps, p.lavaDrop, tex, true, alpha << 24 | 0xFFFFFF);
                    ps.popPose();
                }
            }
            case "boots_ninja" -> {
                out.draw(ps, p.ninjaBoot, tex, false, WHITE);
                // ribbon tails behind the ankle flutter
                ps.translate(0, 8.85f * PX, 2.6f * PX);
                ps.mulPose(Axis.YP.rotationDegrees((float) Math.sin(t * 0.21f + leg * 1.3f) * 14f));
                ps.mulPose(Axis.XP.rotationDegrees(12f + (float) Math.sin(t * 0.33f + leg) * 14f));
                out.draw(ps, p.ninjaRibbon, tex, false, WHITE);
            }
            case "boots_crystal" -> {
                out.draw(ps, p.crystalBoot, tex, false, 0xF0FFFFFF);
                int alpha = 190 + (int) (65 * Math.sin(t * 0.1f + leg * 2f));
                out.draw(ps, p.crystalShards, tex, true, alpha << 24 | 0xFFFFFF);
            }
            case "boots_bunny" -> {
                out.draw(ps, p.bunnySlipper, tex, false, WHITE);
                for (int side = -1; side <= 1; side += 2) {
                    ps.pushPose();
                    ps.translate(side * 1.1f * PX, 9.3f * PX, -1.6f * PX);
                    ps.mulPose(Axis.ZP.rotationDegrees(side * 14f));
                    ps.mulPose(Axis.XP.rotationDegrees(-25f + (float) Math.sin(t * 0.2f + leg + side) * 8f));
                    out.draw(ps, p.slipperEar, tex, false, WHITE);
                    ps.popPose();
                }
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

    /** Viking horn: pivot at the side of the helmet, grows outwards (+x for side +1) and curves up. */
    private static ModelPart vikingHorn(int side) {
        return new B()
                .box(4, mx(side, 0f, 2.4f), -1.2f, -1.1f, 2.4f, 2.4f, 2.2f)
                .box(4, mx(side, 2.0f, 2.0f), -2.4f, -0.9f, 2.0f, 2.0f, 1.8f)
                .box(4, mx(side, 3.4f, 1.6f), -4.0f, -0.75f, 1.6f, 1.9f, 1.5f)
                .box(5, mx(side, 4.2f, 1.1f), -5.5f, -0.55f, 1.1f, 1.7f, 1.1f)
                .box(5, mx(side, 4.6f, 0.7f), -6.6f, -0.35f, 0.7f, 1.2f, 0.7f)
                .bake();
    }

    /** x of a cube [x, x+w] on the +x side, mirrored to the -x side for side -1. */
    private static float mx(int side, float x, float w) {
        return side > 0 ? x : -x - w;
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
        // 1.0.20
        final ModelPart bunnyEarLow;
        final ModelPart bunnyEarTop;
        final ModelPart topHat;
        final ModelPart propCap;
        final ModelPart propeller;
        final ModelPart viking;
        final ModelPart vikingHornRight;
        final ModelPart vikingHornLeft;
        final ModelPart flowerCrown;
        final ModelPart firefly;
        final ModelPart snowflake;
        final ModelPart noteSingle;
        final ModelPart noteDouble;
        final ModelPart butterflyBody;
        final ModelPart butterflyWingRight;
        final ModelPart butterflyWingLeft;
        final ModelPart galaxyDisc;
        final ModelPart galaxyStar;
        final ModelPart skateBoot;
        final ModelPart lavaBoot;
        final ModelPart lavaGlow;
        final ModelPart lavaDrop;
        final ModelPart ninjaBoot;
        final ModelPart ninjaRibbon;
        final ModelPart crystalBoot;
        final ModelPart crystalShards;
        final ModelPart bunnySlipper;
        final ModelPart slipperEar;

        Parts() {
            // Bunny ears: white fur, pink inside facing forward; the upper half is a separate part so it can flop.
            bunnyEarLow = new B()
                    .box(0, -1.1f, -3.6f, -0.5f, 2.2f, 3.6f, 1.0f)
                    .box(1, -0.6f, -3.4f, -0.6f, 1.2f, 3.2f, 0.1f)
                    .bake();
            bunnyEarTop = new B()
                    .box(0, -1.1f, -3.2f, -0.5f, 2.2f, 3.2f, 1.0f)
                    .box(0, -0.8f, -3.9f, -0.5f, 1.6f, 0.7f, 1.0f)
                    .box(1, -0.6f, -3.0f, -0.6f, 1.2f, 2.8f, 0.1f)
                    .bake();

            // Top hat: wide brim, tall crown, red band with a gold buckle.
            // (the brim's box UV is wider than one swatch and runs into swatch 1, so swatch 1 is black felt too)
            topHat = new B()
                    .box(0, -5.6f, -8.7f, -5.6f, 11.2f, 0.7f, 11.2f)
                    .box(0, -3.6f, -15.2f, -3.6f, 7.2f, 6.5f, 7.2f)
                    .box(2, -3.75f, -10.4f, -3.75f, 7.5f, 1.4f, 7.5f)
                    .box(3, -0.8f, -10.55f, -3.95f, 1.6f, 1.7f, 0.25f)
                    .box(4, -3.5f, -15.35f, -3.5f, 7.0f, 0.2f, 7.0f)
                    .bake();

            // Propeller cap: four coloured panels, a visor at the front and a stem; the propeller spins on top.
            propCap = new B()
                    .box(0, -4.3f, -9.4f, -4.3f, 4.3f, 1.8f, 4.3f)
                    .box(1, 0f, -9.4f, -4.3f, 4.3f, 1.8f, 4.3f)
                    .box(2, -4.3f, -9.4f, 0f, 4.3f, 1.8f, 4.3f)
                    .box(3, 0f, -9.4f, 0f, 4.3f, 1.8f, 4.3f)
                    .box(0, -3.3f, -10.2f, -3.3f, 3.3f, 0.8f, 3.3f)
                    .box(1, 0f, -10.2f, -3.3f, 3.3f, 0.8f, 3.3f)
                    .box(2, -3.3f, -10.2f, 0f, 3.3f, 0.8f, 3.3f)
                    .box(3, 0f, -10.2f, 0f, 3.3f, 0.8f, 3.3f)
                    .box(0, -4.3f, -7.9f, -7.4f, 8.6f, 0.5f, 3.2f)
                    .box(4, -0.35f, -11.6f, -0.35f, 0.7f, 1.4f, 0.7f)
                    .bake();
            propeller = new B()
                    .box(5, -4.2f, -0.15f, -0.6f, 4.2f, 0.3f, 1.2f, 0, 0, 0, 12, 0, 0)
                    .box(5, 0f, -0.15f, -0.6f, 4.2f, 0.3f, 1.2f, 0, 0, 0, -12, 0, 0)
                    .box(4, -0.5f, -0.4f, -0.5f, 1.0f, 0.5f, 1.0f)
                    .bake();

            // Viking helmet: iron dome with a bronze rim, a front strip and a nose guard; ivory horns on the sides.
            // (wide cubes' box UV runs into the next swatch: 1 repeats iron and 3 repeats bronze)
            viking = new B()
                    .box(0, -4.6f, -9.4f, -4.6f, 9.2f, 3.8f, 9.2f)
                    .box(0, -3.6f, -10.3f, -3.6f, 7.2f, 0.9f, 7.2f)
                    .box(0, -2.2f, -10.9f, -2.2f, 4.4f, 0.6f, 4.4f)
                    .box(2, -4.75f, -6.4f, -4.75f, 9.5f, 1.0f, 9.5f)
                    .box(2, -0.5f, -10.1f, -4.75f, 1.0f, 3.8f, 0.2f)
                    .box(2, -0.55f, -5.6f, -4.85f, 1.1f, 3.2f, 0.4f)
                    .bake();
            vikingHornRight = vikingHorn(-1);
            vikingHornLeft = vikingHorn(1);

            // Flower crown: green vine around the top of the head with 3 flowers on every side.
            B fl = new B().frame(0, 4.9f, -8.7f, 0.9f, 0.9f);
            int[] petals = {1, 2, 4};
            for (int side = 0; side < 4; side++) {
                for (int k = 0; k < 3; k++) {
                    float fx = (k - 1) * 3f;
                    int pc = petals[(k + side) % 3];
                    float a = side * 90f;
                    fl.box(pc, fx - 1.1f, -0.35f, -5.25f, 2.2f, 0.7f, 0.45f, 0, -8.25f, 0, 0, a, 0);
                    fl.box(pc, fx - 0.35f, -1.1f, -5.25f, 0.7f, 2.2f, 0.45f, 0, -8.25f, 0, 0, a, 0);
                    fl.box(3, fx - 0.4f, -0.4f, -5.45f, 0.8f, 0.8f, 0.4f, 0, -8.25f, 0, 0, a, 0);
                }
                fl.box(5, -1.8f, -1.3f, -5.1f, 0.6f, 1.0f, 0.35f, 0, -8.25f, 0, 0, side * 90f, 0);
                fl.box(5, 1.2f, -1.3f, -5.1f, 0.6f, 1.0f, 0.35f, 0, -8.25f, 0, 0, side * 90f, 0);
            }
            flowerCrown = fl.bake();

            // Firefly: a bright core in a soft glow.
            firefly = new B()
                    .box(0, -0.35f, -0.35f, -0.35f, 0.7f, 0.7f, 0.7f)
                    .box(1, -0.75f, -0.75f, -0.75f, 1.5f, 1.5f, 1.5f)
                    .bake();

            // Snowflake: three crossed bars and a light blue centre, in the XY plane.
            snowflake = new B()
                    .box(0, -1.3f, -0.15f, -0.15f, 2.6f, 0.3f, 0.3f)
                    .box(0, -1.3f, -0.15f, -0.15f, 2.6f, 0.3f, 0.3f, 0, 0, 0, 0, 0, 60)
                    .box(0, -1.3f, -0.15f, -0.15f, 2.6f, 0.3f, 0.3f, 0, 0, 0, 0, 0, 120)
                    .box(1, -0.35f, -0.35f, -0.2f, 0.7f, 0.7f, 0.4f, 0, 0, 0, 0, 0, 45)
                    .bake();

            // Music notes (white, tinted per note): a single note and a pair with a beam.
            noteSingle = new B()
                    .box(0, -1.4f, 0.4f, -0.3f, 1.6f, 1.2f, 0.6f)
                    .box(0, -0.2f, -2.8f, -0.25f, 0.4f, 3.6f, 0.5f)
                    .box(0, 0.2f, -2.8f, -0.25f, 1.0f, 0.5f, 0.5f)
                    .box(0, 0.8f, -2.4f, -0.25f, 0.5f, 0.9f, 0.5f)
                    .bake();
            noteDouble = new B()
                    .box(0, -2.4f, 0.4f, -0.3f, 1.5f, 1.1f, 0.6f)
                    .box(0, -1.2f, -2.4f, -0.25f, 0.4f, 3.2f, 0.5f)
                    .box(0, 0.9f, 0.0f, -0.3f, 1.5f, 1.1f, 0.6f)
                    .box(0, 2.1f, -2.8f, -0.25f, 0.4f, 3.2f, 0.5f)
                    .box(0, -1.2f, -2.8f, -0.25f, 3.7f, 0.6f, 0.5f)
                    .bake();

            // Butterfly: dark body along z, a fore and a hind wing on each side (white, tinted per butterfly).
            butterflyBody = new B().box(2, -0.25f, -0.25f, -1.2f, 0.5f, 0.5f, 2.4f).bake();
            butterflyWingRight = new B()
                    .box(0, 0.2f, -0.1f, -1.4f, 2.2f, 0.2f, 1.8f)
                    .box(0, 0.2f, -0.1f, 0.2f, 1.6f, 0.2f, 1.3f)
                    .box(1, 2.2f, -0.12f, -1.2f, 0.3f, 0.24f, 1.4f)
                    .bake();
            butterflyWingLeft = new B()
                    .box(0, -2.4f, -0.1f, -1.4f, 2.2f, 0.2f, 1.8f)
                    .box(0, -1.8f, -0.1f, 0.2f, 1.6f, 0.2f, 1.3f)
                    .box(1, -2.5f, -0.12f, -1.2f, 0.3f, 0.24f, 1.4f)
                    .bake();

            // Galaxy: a bright core and two spiral arms of star clumps (yellow -> pink -> purple -> blue), flat.
            B gx = new B().box(0, -1.0f, -0.3f, -1.0f, 2.0f, 0.6f, 2.0f);
            for (int arm = 0; arm < 2; arm++) {
                for (int k = 0; k < 11; k++) {
                    float ang = arm * 180f + k * 30f;
                    float rad = 1.8f + k * 0.95f;
                    float size = 1.3f - k * 0.07f;
                    int sw = k < 2 ? 1 : k < 5 ? 2 : k < 8 ? 3 : 4;
                    gx.box(sw, -size / 2, -0.2f, -rad - size / 2, size, 0.4f, size, 0, 0, 0, 0, ang, 0);
                    if (k % 2 == 1) gx.box(5, -0.25f, -0.15f, -rad - 0.9f, 0.5f, 0.3f, 0.5f, 0, 0, 0, 0, ang + 12f, 0);
                }
            }
            galaxyDisc = gx.bake();
            galaxyStar = new B().box(5, -0.3f, -0.3f, -0.3f, 0.6f, 0.6f, 0.6f, 0, 0, 0, 45, 0, 45).bake();

            // Ice skates: white boot with laces, dark sole, grey holders and a silver blade with a curled tip.
            skateBoot = new B()
                    .box(0, -2.5f, 8.4f, -2.5f, 5f, 2.6f, 5f)
                    .box(0, -2.0f, 9.8f, -3.1f, 4f, 1.2f, 0.6f)
                    .box(2, -0.9f, 8.5f, -2.62f, 1.8f, 2.2f, 0.15f)
                    .box(4, -2.5f, 11.0f, -3.1f, 5f, 0.4f, 5.6f)
                    .box(1, -0.6f, 11.4f, -2.4f, 1.2f, 0.4f, 0.8f)
                    .box(1, -0.6f, 11.4f, 1.4f, 1.2f, 0.4f, 0.8f)
                    .box(3, -0.2f, 11.8f, -3.2f, 0.4f, 0.6f, 6.0f)
                    .box(3, -0.2f, 11.4f, -3.6f, 0.4f, 0.7f, 0.5f)
                    .bake();

            // Lava walkers: obsidian boot; molten sole, cuff and cracks glow (drawn emissive), embers rise.
            lavaBoot = new B()
                    .box(0, -2.5f, 8.8f, -2.5f, 5f, 2.9f, 5f)
                    .box(0, -2.0f, 10.4f, -3.1f, 4f, 1.3f, 0.6f)
                    .bake();
            lavaGlow = new B()
                    .box(1, -2.6f, 11.6f, -3.2f, 5.2f, 0.5f, 5.8f)
                    .box(1, -2.6f, 8.6f, -2.6f, 5.2f, 0.5f, 5.2f)
                    .box(2, -2.6f, 9.4f, -1.6f, 0.2f, 0.3f, 2.2f)
                    .box(2, -2.6f, 9.4f, 0.4f, 0.2f, 1.6f, 0.3f)
                    .box(2, 2.4f, 9.8f, -1.2f, 0.2f, 0.3f, 2.0f)
                    .box(2, 2.4f, 9.2f, 0.6f, 0.2f, 1.8f, 0.3f)
                    .box(2, -1.4f, 9.6f, -2.62f, 1.8f, 0.3f, 0.2f)
                    .box(2, 0.2f, 9.9f, -2.62f, 0.3f, 1.4f, 0.2f)
                    .box(2, -0.8f, 10.6f, -3.2f, 1.6f, 0.3f, 0.2f)
                    .bake();
            lavaDrop = new B()
                    .box(2, -0.4f, -0.4f, -0.4f, 0.8f, 0.8f, 0.8f)
                    .box(1, -0.25f, 0.4f, -0.25f, 0.5f, 0.4f, 0.5f)
                    .bake();

            // Ninja tabi: black split-toe boot, dark sole, red wrap at the ankle; two ribbon tails behind it.
            ninjaBoot = new B()
                    .box(0, -2.4f, 8.6f, -2.4f, 4.8f, 3.0f, 4.8f)
                    .box(0, -2.1f, 10.4f, -3.1f, 1.5f, 1.2f, 0.8f)
                    .box(0, -0.4f, 10.4f, -3.1f, 2.5f, 1.2f, 0.8f)
                    .box(2, -2.5f, 11.6f, -3.2f, 5.0f, 0.5f, 5.7f)
                    .box(1, -2.6f, 8.4f, -2.6f, 5.2f, 0.9f, 5.2f)
                    .bake();
            ninjaRibbon = new B()
                    .box(1, -0.9f, -0.2f, 0f, 0.6f, 0.4f, 2.8f)
                    .box(1, 0.3f, -0.2f, 0f, 0.6f, 0.4f, 2.2f)
                    .bake();

            // Crystal boots: deep purple amethyst boot with glowing crystal shards sticking out.
            crystalBoot = new B()
                    .box(2, -2.5f, 8.8f, -2.5f, 5f, 2.9f, 5f)
                    .box(2, -2.0f, 10.4f, -3.1f, 4f, 1.3f, 0.6f)
                    .box(0, -2.6f, 11.6f, -3.2f, 5.2f, 0.6f, 5.8f)
                    .bake();
            crystalShards = new B()
                    .box(1, -0.45f, -2.4f, -0.45f, 0.9f, 2.4f, 0.9f, 2.4f, 9.4f, -1.0f, 0, 45, 35)
                    .box(1, -0.35f, -1.8f, -0.35f, 0.7f, 1.8f, 0.7f, 2.4f, 9.6f, 1.2f, -10, 45, 25)
                    .box(1, -0.4f, -2.0f, -0.4f, 0.8f, 2.0f, 0.8f, -2.4f, 9.5f, 0.2f, 0, 45, -30)
                    .box(1, -0.3f, -1.6f, -0.3f, 0.6f, 1.6f, 0.6f, 0f, 8.9f, 2.4f, -35, 45, 0)
                    .box(1, -0.3f, -1.4f, -0.3f, 0.6f, 1.4f, 0.6f, -0.8f, 10.4f, -3.0f, 40, 45, 0)
                    .bake();

            // Bunny slippers: fluffy slipper with eyes and a pink nose; ears on top.
            bunnySlipper = new B()
                    .box(0, -2.7f, 9.4f, -3.0f, 5.4f, 2.6f, 5.7f)
                    .box(0, -2.2f, 9.0f, -2.6f, 4.4f, 0.6f, 4.6f)
                    .box(2, -1.5f, 10.0f, -3.1f, 0.6f, 0.6f, 0.1f)
                    .box(2, 0.9f, 10.0f, -3.1f, 0.6f, 0.6f, 0.1f)
                    .box(1, -0.35f, 10.8f, -3.15f, 0.7f, 0.5f, 0.15f)
                    .bake();
            slipperEar = new B()
                    .box(0, -0.55f, -2.8f, -0.3f, 1.1f, 2.8f, 0.6f)
                    .box(1, -0.3f, -2.5f, -0.36f, 0.6f, 2.2f, 0.1f)
                    .bake();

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
