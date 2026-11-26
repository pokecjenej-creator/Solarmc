package dev.rclient.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * Player render layer that draws Cosmetics Store hats, auras and boots ({@link CosmeticModels}) attached to the
 * player model, so they follow head/leg animation. Your own cosmetics are not visible in first person because the
 * game does not render your own player model there (they do show in third person and the inventory).
 * The render API differs per version: 1.21.1 renders with the entity, 1.21.2-1.21.8 with a render state,
 * 1.21.9+ submits geometry to a SubmitNodeCollector.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class CosmeticLayer
//? if >=1.21.9 {
/*extends RenderLayer<net.minecraft.client.renderer.entity.state.AvatarRenderState, HumanoidModel<net.minecraft.client.renderer.entity.state.AvatarRenderState>> {
*///?} elif >=1.21.2 {
extends RenderLayer<net.minecraft.client.renderer.entity.state.PlayerRenderState, HumanoidModel<net.minecraft.client.renderer.entity.state.PlayerRenderState>> {
//?} else {
/*extends RenderLayer<net.minecraft.client.player.AbstractClientPlayer, HumanoidModel<net.minecraft.client.player.AbstractClientPlayer>> {
*///?}
    private static final int FULL_BRIGHT = 0xF000F0;

    private CosmeticLayer(RenderLayerParent parent) {
        super(parent);
    }

    /** Adds the layer to every player renderer (call once from the client initializer). */
    public static void register() {
        //? if >=26.1 {
        /*net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer) helper.register(new CosmeticLayer((RenderLayerParent) renderer));
        });
        *///?} elif >=1.21.9 {
        /*net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer) helper.register(new CosmeticLayer((RenderLayerParent) renderer));
        });
        *///?} else {
        net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer) helper.register(new CosmeticLayer((RenderLayerParent) renderer));
        });
        //?}
    }

    //? if >=1.21.11 {
    /*private static net.minecraft.client.renderer.rendertype.RenderType type(ResourceLocation tex, boolean glow) {
        return glow ? net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucentEmissive(tex)
                : net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(tex);
    }
    *///?} else {
    private static net.minecraft.client.renderer.RenderType type(ResourceLocation tex, boolean glow) {
        return glow ? net.minecraft.client.renderer.RenderType.entityTranslucentEmissive(tex)
                : net.minecraft.client.renderer.RenderType.entityTranslucent(tex);
    }
    //?}

    private static UUID uuidOf(int entityId) {
        var level = Minecraft.getInstance().level;
        Entity e = level == null ? null : level.getEntity(entityId);
        return e instanceof Player ? e.getUUID() : null;
    }

    //? if >=1.21.9 {
    /*@Override
    public void submit(PoseStack ps, net.minecraft.client.renderer.SubmitNodeCollector nodes, int light,
                       net.minecraft.client.renderer.entity.state.AvatarRenderState s, float yRot, float xRot) {
        if (s.isInvisible) return;
        UUID uuid = uuidOf(s.id);
        if (uuid == null) return;
        CosmeticModels.render(ps, uuid, s.ageInTicks, getParentModel(), getParentModel().root(), (p, part, tex, glow, argb) -> {
            int l = glow ? FULL_BRIGHT : light;
            nodes.submitCustomGeometry(p, type(tex, glow), (pose, vc) -> {
                PoseStack tmp = new PoseStack();
                tmp.last().set(pose);
                part.render(tmp, vc, l, OverlayTexture.NO_OVERLAY, argb);
            });
        });
    }
    *///?} elif >=1.21.2 {
    @Override
    public void render(PoseStack ps, net.minecraft.client.renderer.MultiBufferSource buffers, int light,
                       net.minecraft.client.renderer.entity.state.PlayerRenderState s, float yRot, float xRot) {
        if (s.isInvisible) return;
        UUID uuid = uuidOf(s.id);
        if (uuid == null) return;
        CosmeticModels.render(ps, uuid, s.ageInTicks, getParentModel(), getParentModel().root(), (p, part, tex, glow, argb) ->
                part.render(p, buffers.getBuffer(type(tex, glow)), glow ? FULL_BRIGHT : light, OverlayTexture.NO_OVERLAY, argb));
    }
    //?} else {
    /*@Override
    public void render(PoseStack ps, net.minecraft.client.renderer.MultiBufferSource buffers, int light,
                       net.minecraft.client.player.AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float headYaw, float headPitch) {
        if (player.isInvisible()) return;
        CosmeticModels.render(ps, player.getUUID(), ageInTicks, getParentModel(), null, (p, part, tex, glow, argb) ->
                part.render(p, buffers.getBuffer(type(tex, glow)), glow ? FULL_BRIGHT : light, OverlayTexture.NO_OVERLAY, argb));
    }
    *///?}
}
