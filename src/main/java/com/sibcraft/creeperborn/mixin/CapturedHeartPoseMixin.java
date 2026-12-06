package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.Relics;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class CapturedHeartPoseMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void creeperborn$displayHeart(AvatarRenderState state, CallbackInfo ci) {
        if (state.isFallFlying || state.isVisuallySwimming || state.swimAmount > .5f) return;
        PlayerModel model = (PlayerModel)(Object)this;
        creeperborn$poseHeart(state.rightHandItemStack, model.rightArm, model.rightSleeve, -1, state);
        creeperborn$poseHeart(state.leftHandItemStack, model.leftArm, model.leftSleeve, 1, state);
    }

    @Unique
    private static void creeperborn$poseHeart(ItemStack stack, ModelPart arm, ModelPart sleeve, int side,
                                               AvatarRenderState state) {
        if (stack == null || stack.isEmpty() || !Relics.kind(stack).equals("op:heart")) return;
        float bob = (float)Math.cos(state.ageInTicks * .11f) * .035f;
        arm.xRot = -1.31f + bob;
        arm.yRot = .25f * side;
        arm.zRot = .13f * side;
        sleeve.loadPose(arm.storePose());
    }
}
