package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.BrushPowers;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(VehicleEntity.class)
public abstract class BrushVehicleDamageMixin {
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void creeperborn$damagePainting(ServerLevel level, DamageSource source, float amount,
                                           CallbackInfoReturnable<Boolean> result) {
        if ((Object)this instanceof AbstractBoat boat && BrushPowers.hidesBoard(boat)) {
            result.setReturnValue(BrushPowers.damageBoard(boat, source, amount));
        }
    }
}
