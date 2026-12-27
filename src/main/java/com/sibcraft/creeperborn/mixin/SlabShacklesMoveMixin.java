package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.Shackles;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class SlabShacklesMoveMixin {
    @Inject(method="push(Lnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true)
    private void creeperborn$noConstructPush(Entity other,CallbackInfo ci){if(com.sibcraft.creeperborn.LuffyPowers.linked((Entity)(Object)this,other)||com.sibcraft.creeperborn.CelestialPowers.proxy((Entity)(Object)this)||com.sibcraft.creeperborn.CelestialPowers.proxy(other)||com.sibcraft.creeperborn.NaturePowers.proxy((Entity)(Object)this)||com.sibcraft.creeperborn.NaturePowers.proxy(other))ci.cancel();}
    @Inject(method="move",at=@At("HEAD"),cancellable=true)
    private void creeperborn$blockCustomMovement(MoverType type,Vec3 movement,CallbackInfo ci){
        Entity self=(Entity)(Object)this;
        if(com.sibcraft.creeperborn.ClimatePowers.beforeMove(self,movement)){ci.cancel();return;}
        if(self instanceof LivingEntity l&&(com.sibcraft.creeperborn.CelestialPowers.locked(l)||com.sibcraft.creeperborn.NaturePowers.locked(l)||com.sibcraft.creeperborn.Paw.locked(l)||com.sibcraft.creeperborn.Tremor.locked(l)||com.sibcraft.creeperborn.PairPowers.locked(l)||com.sibcraft.creeperborn.ClimatePowers.locked(l)||com.sibcraft.creeperborn.Azure.locked(l))){self.setDeltaMovement(Vec3.ZERO);ci.cancel();return;}
        if(com.sibcraft.creeperborn.StringFruit.blocked(self,self.position().add(movement))){self.setDeltaMovement(Vec3.ZERO);ci.cancel();return;}
        if(type==MoverType.SELF&&(Object)this instanceof LivingEntity target&&(Shackles.blocksMovement(target)||com.sibcraft.creeperborn.LuffyPowers.rooted(target))){
            target.setDeltaMovement(0,0,0);ci.cancel();
        }
    }
}
