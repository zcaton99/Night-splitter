package com.sibcraft.creeperborn.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sibcraft.creeperborn.RoomSplitData;
import com.sibcraft.creeperborn.client.RoomSplitRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class RoomSplitLivingRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
    private void creeperborn$readCut(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
        float fraction = ((RoomSplitData)entity).creeperborn$cut();
        ((RoomSplitRenderState)state).creeperborn$cutOffset(fraction < 0 ? Float.NaN : fraction * entity.getBbHeight());
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("HEAD"))
    private void creeperborn$positionCut(LivingEntityRenderState state, PoseStack poses, SubmitNodeCollector collector,
                                         CameraRenderState camera, CallbackInfo ci) {
        RoomSplitRenderState cut = (RoomSplitRenderState)state;
        cut.creeperborn$cutPlane(poses.last().pose().m31() + cut.creeperborn$cutOffset());
    }
}
