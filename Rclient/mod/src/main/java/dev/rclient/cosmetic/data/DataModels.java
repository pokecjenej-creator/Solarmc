package dev.rclient.cosmetic.data;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rclient.RClient;
import dev.rclient.compat.Gfx;
import dev.rclient.cosmetic.CosmeticModels;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Draws the data-driven cosmetics (assets/rclient/cosmetics/&lt;id&gt;.json). Models are read from the mod jar the
 * first time an id is drawn and cached (also "no such model", so unknown ids from a newer server cost nothing).
 * Each part is one cube baked around its own pivot; the pose stack walks the parent chain so children follow
 * their parent's animation. Units are model px (1/16 block), y down.
 */
public final class DataModels {
    private DataModels() {}

    private static final float PX = 1f / 16f;
    private static final float DEG = (float) Math.PI / 180f;
    private static final Map<String, Optional<Baked>> CACHE = new ConcurrentHashMap<>();
    private static final Map<UUID, Animator.Follower> FOLLOW = new ConcurrentHashMap<>();

    private record Baked(CosmeticDef def, ModelPart[] parts, int[] parent, ResourceLocation tex) {}

    /** True if a JSON model exists for this id. */
    public static boolean has(String id) {
        return id != null && baked(id) != null;
    }

    /** The definition for this id, or null. */
    public static CosmeticDef def(String id) {
        Baked b = id == null ? null : baked(id);
        return b == null ? null : b.def();
    }

    private static Baked baked(String id) {
        return CACHE.computeIfAbsent(id, DataModels::load).orElse(null);
    }

    private static Optional<Baked> load(String id) {
        if (!id.matches("[a-z][a-z0-9_]{1,30}")) return Optional.empty();
        try (InputStream in = DataModels.class.getResourceAsStream("/assets/rclient/cosmetics/" + id + ".json")) {
            if (in == null) return Optional.empty();
            CosmeticDef d = CosmeticDefParser.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            int n = d.parts().size();
            ModelPart[] parts = new ModelPart[n];
            int[] parent = new int[n];
            for (int i = 0; i < n; i++) {
                CosmeticDef.PartDef p = d.parts().get(i);
                MeshDefinition mesh = new MeshDefinition();
                mesh.getRoot().addOrReplaceChild("c", CubeListBuilder.create()
                                .texOffs((p.swatch() % 2) * 32, (p.swatch() / 2) * 16)
                                .addBox(p.origin()[0], p.origin()[1], p.origin()[2], p.size()[0], p.size()[1], p.size()[2],
                                        new CubeDeformation(p.inflate())),
                        PartPose.ZERO);
                parts[i] = LayerDefinition.create(mesh, 64, 64).bakeRoot();
                parent[i] = -1;
                for (int j = 0; j < i; j++) if (d.parts().get(j).name().equals(p.parent())) parent[i] = j;
            }
            return Optional.of(new Baked(d, parts, parent, Gfx.id("rclient", "textures/cosmetics/" + id + ".png")));
        } catch (Exception e) {
            RClient.LOG.warn("Solar cosmetic {} could not be loaded: {}", id, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Draws the model with the pose stack already at its attach point. moving = the player walks; headYaw =
     * head turn relative to the body in degrees (pets follow it); who = the player (pet smoothing), may be null.
     */
    public static void draw(String id, PoseStack ps, CosmeticModels.Out out, float t, boolean moving, float headYaw, UUID who) {
        Baked b = baked(id);
        if (b == null) return;
        CosmeticDef d = b.def();
        Animator.Pose whole = Animator.Pose.IDENTITY;
        float[] orbit = null;
        for (CosmeticDef.Anim a : d.anims()) {
            if (a.part() != null) continue;
            switch (a.type()) {
                case "orbit" -> orbit = a.args();
                case "follow" -> {
                    float yaw = who == null ? headYaw
                            : FOLLOW.computeIfAbsent(who, k -> new Animator.Follower()).update(headYaw, a.args()[0], 1f / 3f);
                    whole = Animator.combine(whole, new Animator.Pose(0, yaw, 0, 0, 0, 0, 1));
                }
                default -> whole = Animator.combine(whole, Animator.apply(a, t, moving));
            }
        }
        int copies = orbit == null ? 1 : Math.max(1, (int) orbit[1]);
        for (int c = 0; c < copies; c++) {
            ps.pushPose();
            if (orbit != null) {
                float[] o = Animator.orbitOffset(orbit, t, c);
                ps.translate(o[0] * PX, o[1] * PX, o[2] * PX);
            }
            ps.translate(whole.dx() * PX, whole.dy() * PX, whole.dz() * PX);
            ps.mulPose(new Quaternionf().rotationZYX(whole.rz() * DEG, whole.ry() * DEG, whole.rx() * DEG));
            for (int i = 0; i < b.parts().length; i++) {
                ps.pushPose();
                float bright = chain(b, i, ps, t, moving) * whole.bright();
                int v = Math.round(Math.max(0, Math.min(1, bright)) * 255);
                out.draw(ps, b.parts()[i], b.tex(), d.parts().get(i).glow(), 0xFF000000 | v << 16 | v << 8 | v);
                ps.popPose();
            }
            ps.popPose();
        }
    }

    /** Moves the pose stack to part i (through its parents) and returns its brightness. */
    private static float chain(Baked b, int i, PoseStack ps, float t, boolean moving) {
        float bright = b.parent()[i] >= 0 ? chain(b, b.parent()[i], ps, t, moving) : 1f;
        CosmeticDef.PartDef p = b.def().parts().get(i);
        Animator.Pose pose = Animator.Pose.IDENTITY;
        for (CosmeticDef.Anim a : b.def().anims()) {
            if (p.name().equals(a.part())) pose = Animator.combine(pose, Animator.apply(a, t, moving));
        }
        ps.translate((p.pivot()[0] + pose.dx()) * PX, (p.pivot()[1] + pose.dy()) * PX, (p.pivot()[2] + pose.dz()) * PX);
        ps.mulPose(new Quaternionf().rotationZYX((p.rot()[2] + pose.rz()) * DEG, (p.rot()[1] + pose.ry()) * DEG,
                (p.rot()[0] + pose.rx()) * DEG));
        return bright * pose.bright();
    }
}
