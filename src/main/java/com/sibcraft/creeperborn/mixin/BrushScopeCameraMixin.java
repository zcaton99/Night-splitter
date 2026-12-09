package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.client.CreeperbornClient;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class BrushScopeCameraMixin {
    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void creeperborn$scopeZoom(float partial, CallbackInfoReturnable<Float> cir) {
        var client = Minecraft.getInstance();
        if (!client.options.keyUse.isDown()) return;
        int scope = CreeperbornClient.brushScope(client);
        if (scope > 0) cir.setReturnValue(CreeperbornClient.scopeFov(cir.getReturnValue(), scope));
    }
}
