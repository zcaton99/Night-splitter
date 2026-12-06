package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.WildPowers;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TargetingConditions.class)
abstract class WildTargetingConditionsMixin {
    @Shadow @Final private boolean isCombat;

    @Inject(method = "test", at = @At("HEAD"), cancellable = true)
    private void creeperborn$peacefulWildForm(ServerLevel level, LivingEntity attacker, LivingEntity target,
                                             CallbackInfoReturnable<Boolean> cir) {
        if (isCombat && attacker instanceof Mob mob && WildPowers.pacifies(mob, target)) cir.setReturnValue(false);
    }
}
