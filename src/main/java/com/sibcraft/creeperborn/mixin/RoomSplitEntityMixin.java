package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.RoomSplitData;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class RoomSplitEntityMixin implements RoomSplitData {
    @Unique
    private static final EntityDataAccessor<Float> creeperborn$cutHeight =
            SynchedEntityData.defineId(LivingEntity.class, EntityDataSerializers.FLOAT);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void creeperborn$defineCut(SynchedEntityData.Builder builder, CallbackInfo ci) {
        builder.define(creeperborn$cutHeight, -1f);
    }

    public float creeperborn$cut() {
        return ((LivingEntity)(Object)this).getEntityData().get(creeperborn$cutHeight);
    }

    public void creeperborn$cut(float fraction) {
        ((LivingEntity)(Object)this).getEntityData().set(creeperborn$cutHeight, fraction);
    }
}
