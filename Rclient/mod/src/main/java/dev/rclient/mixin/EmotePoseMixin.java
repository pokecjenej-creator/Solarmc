package dev.rclient.mixin;

import dev.rclient.emote.Emotes;
import net.minecraft.client.model.HumanoidModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Emotes: after the vanilla pose is set up, add the emote's bone rotations for that player. Armor and (before
 * 1.21.2) the sleeves copy the arms afterwards, so they follow. Only changes how the model is drawn.
 */
@Mixin(HumanoidModel.class)
public abstract class EmotePoseMixin {
    //? if >=1.21.2 {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void rclient$emote(net.minecraft.client.renderer.entity.state.HumanoidRenderState s, CallbackInfo ci) {
        //? if >=1.21.9 {
        /*if (s instanceof net.minecraft.client.renderer.entity.state.AvatarRenderState a) Emotes.pose((HumanoidModel<?>) (Object) this, a.id);
        *///?} else {
        if (s instanceof net.minecraft.client.renderer.entity.state.PlayerRenderState p) Emotes.pose((HumanoidModel<?>) (Object) this, p.id);
        //?}
    }
    //?} else {
    /*// 1.21.1 does not reset the pose before setting it up, so emote rotations would add up frame after frame:
    // start every frame from the model's rest pose (vanilla then sets the fields it animates)
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void rclient$resetPose(net.minecraft.world.entity.LivingEntity e, float a, float b, float c, float d, float f, CallbackInfo ci) {
        HumanoidModel<?> m = (HumanoidModel<?>) (Object) this;
        m.head.resetPose();
        m.hat.resetPose();
        m.body.resetPose();
        m.rightArm.resetPose();
        m.leftArm.resetPose();
        m.rightLeg.resetPose();
        m.leftLeg.resetPose();
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void rclient$emote(net.minecraft.world.entity.LivingEntity e, float a, float b, float c, float d, float f, CallbackInfo ci) {
        if (e instanceof net.minecraft.world.entity.player.Player) Emotes.pose((HumanoidModel<?>) (Object) this, e.getUUID());
    }
    *///?}
}
