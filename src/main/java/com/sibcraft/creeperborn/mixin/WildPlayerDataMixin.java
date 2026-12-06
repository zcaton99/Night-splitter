package com.sibcraft.creeperborn.mixin;
import com.sibcraft.creeperborn.WildFormData;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class WildPlayerDataMixin implements WildFormData {
    @Unique private static final EntityDataAccessor<Integer> CREEPERBORN_WILD =
        SynchedEntityData.defineId(Player.class, EntityDataSerializers.INT);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void creeperborn$defineWildForm(SynchedEntityData.Builder builder, CallbackInfo ci) {
        builder.define(CREEPERBORN_WILD, 0);
    }

    @Override
    public boolean creeperborn$wildKey(EntityDataAccessor<?> key) { return CREEPERBORN_WILD.equals(key); }

    @Override
    public int creeperborn$wildFlags() { return ((Player)(Object)this).getEntityData().get(CREEPERBORN_WILD); }

    @Override
    public void creeperborn$wildFlags(int flags) { ((Player)(Object)this).getEntityData().set(CREEPERBORN_WILD, flags); }
}
