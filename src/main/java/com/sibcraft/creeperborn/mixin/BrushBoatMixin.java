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
        if (!inputUp || !BrushPowers.hidesBoard(boat)) return;
        String name = boat.getCustomName().getString();
        boolean tail = name.endsWith("_boost_tail");
        if (!tail && !name.endsWith("_boost")) return;
        Vec3 velocity = boat.getDeltaMovement();
        double speedLimit = tail ? 1.08 : .94;
        Vec3 thrust = Vec3.directionFromRotation(0, boat.getYRot()).scale(tail ? .078 : .062);
        Vec3 boosted = velocity.add(thrust);
        double speed = boosted.horizontalDistance();
        if (speed > speedLimit) boosted = boosted.multiply(speedLimit / speed, 1, speedLimit / speed);
        boat.setDeltaMovement(boosted);
    }
}
