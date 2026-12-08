package com.sibcraft.creeperborn.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sibcraft.creeperborn.client.RoomSplitMesh;
import com.sibcraft.creeperborn.client.RoomSplitRenderState;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModelFeatureRenderer.class)
public abstract class RoomSplitModelFeatureMixin {
    @WrapOperation(method = "prepareModel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void creeperborn$clipModel(Model<?> model, PoseStack poses, VertexConsumer buffer,
                                       int light, int overlay, int color, Operation<Void> original,
                                       ModelFeatureRenderer.Submit<?> submit) {
        if (submit.state() instanceof RoomSplitRenderState split && Float.isFinite(split.creeperborn$cutPlane())) {
            buffer = new RoomSplitMesh(buffer, split.creeperborn$cutPlane());
        }
        original.call(model, poses, buffer, light, overlay, color);
    }
}
