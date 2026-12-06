package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.WildPowers;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
abstract class WildMobTargetMixin {
    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void creeperborn$keepWildPeace(LivingEntity target, CallbackInfo ci) {
        if (WildPowers.pacifies((Mob)(Object)this, target)) ci.cancel();
    }

    @Inject(method = "getTarget", at = @At("RETURN"), cancellable = true)
    private void creeperborn$dropWildTarget(CallbackInfoReturnable<LivingEntity> cir) {
        if (WildPowers.pacifies((Mob)(Object)this, cir.getReturnValue())) cir.setReturnValue(null);
    }
}
