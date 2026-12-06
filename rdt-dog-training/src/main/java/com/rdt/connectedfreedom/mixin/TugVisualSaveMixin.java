package com.rdt.connectedfreedom.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class TugVisualSaveMixin {
    @Inject(method = "shouldBeSaved", at = @At("HEAD"), cancellable = true)
    private void rdt$skipToyVisual(CallbackInfoReturnable<Boolean> result) {
        if (((Entity)(Object)this).entityTags().contains("rdt_tug_visual")) result.setReturnValue(false);
    }
}
