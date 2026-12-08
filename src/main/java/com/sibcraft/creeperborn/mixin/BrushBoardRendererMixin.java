package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.BrushPowers;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public abstract class BrushBoardRendererMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void creeperborn$artRendersTheBoard(Entity entity, Frustum frustum, double x, double y, double z,
                                                float partial, CallbackInfoReturnable<Boolean> result) {
        if (BrushPowers.hidesBoard(entity)) result.setReturnValue(false);
    }
}
