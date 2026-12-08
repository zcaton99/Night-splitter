package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.BrushPowers;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractBoat.class)
public abstract class BrushBoatMixin {
    @Shadow private boolean inputUp;

    @Inject(method = "controlBoat", at = @At("RETURN"))
    private void creeperborn$paintedFan(CallbackInfo ci) {
        AbstractBoat boat = (AbstractBoat) (Object) this;
        if (!inputUp || !BrushPowers.hidesBoard(boat) || !boat.getCustomName().getString().endsWith("_boost")) return;
        Vec3 velocity = boat.getDeltaMovement();
        if (velocity.horizontalDistanceSqr() < .85 * .85)
            boat.setDeltaMovement(velocity.add(Vec3.directionFromRotation(0, boat.getYRot()).scale(.035)));
    }
}
