package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.BrushDisguiseData;
import com.sibcraft.creeperborn.BrushFootwearData;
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
public abstract class BrushPlayerDataMixin implements BrushDisguiseData, BrushFootwearData {
    @Unique private static final EntityDataAccessor<String> CREEPERBORN_BRUSH_SKIN =
        SynchedEntityData.defineId(Player.class, EntityDataSerializers.STRING);

    @Unique private static final EntityDataAccessor<String> CREEPERBORN_BRUSH_LEFT_SHOE =
        SynchedEntityData.defineId(Player.class, EntityDataSerializers.STRING);
    @Unique private static final EntityDataAccessor<String> CREEPERBORN_BRUSH_RIGHT_SHOE =
        SynchedEntityData.defineId(Player.class, EntityDataSerializers.STRING);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void creeperborn$defineBrushSkin(SynchedEntityData.Builder builder, CallbackInfo ci) {
        builder.define(CREEPERBORN_BRUSH_SKIN, "");
        builder.define(CREEPERBORN_BRUSH_LEFT_SHOE, "");
        builder.define(CREEPERBORN_BRUSH_RIGHT_SHOE, "");
    }

    @Override
    public String creeperborn$brushSkin() {
        return ((Player)(Object)this).getEntityData().get(CREEPERBORN_BRUSH_SKIN);
    }

    @Override
    public void creeperborn$brushSkin(String uuid) {
        ((Player)(Object)this).getEntityData().set(CREEPERBORN_BRUSH_SKIN, uuid);
    }

    @Override
    public String creeperborn$leftShoe() {
        return ((Player)(Object)this).getEntityData().get(CREEPERBORN_BRUSH_LEFT_SHOE);
    }

    @Override
    public String creeperborn$rightShoe() {
        return ((Player)(Object)this).getEntityData().get(CREEPERBORN_BRUSH_RIGHT_SHOE);
    }

    @Override
    public void creeperborn$shoes(String left, String right) {
        var data = ((Player)(Object)this).getEntityData();
        data.set(CREEPERBORN_BRUSH_LEFT_SHOE, left);
        data.set(CREEPERBORN_BRUSH_RIGHT_SHOE, right);
    }
}
