package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.BrushDisguiseData;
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
public abstract class BrushDisguiseDataMixin implements BrushDisguiseData {
    @Unique private static final EntityDataAccessor<String> CREEPERBORN_BRUSH_SKIN =
        SynchedEntityData.defineId(Player.class, EntityDataSerializers.STRING);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void creeperborn$defineBrushSkin(SynchedEntityData.Builder builder, CallbackInfo ci) {
        builder.define(CREEPERBORN_BRUSH_SKIN, "");
    }

    @Override
    public String creeperborn$brushSkin() {
        return ((Player)(Object)this).getEntityData().get(CREEPERBORN_BRUSH_SKIN);
    }

    @Override
    public void creeperborn$brushSkin(String uuid) {
        ((Player)(Object)this).getEntityData().set(CREEPERBORN_BRUSH_SKIN, uuid);
    }
}
