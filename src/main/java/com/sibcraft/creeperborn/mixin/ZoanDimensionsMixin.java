package com.sibcraft.creeperborn.mixin;
import com.sibcraft.creeperborn.WildFormData;
import com.sibcraft.creeperborn.ZoanPowers;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(LivingEntity.class)
public abstract class ZoanDimensionsMixin {
    @Inject(method="getDimensions",at=@At("HEAD"),cancellable=true)
    private void creeperborn$zoanDimensions(Pose pose,CallbackInfoReturnable<EntityDimensions> cir){if((Object)this instanceof Player p){EntityDimensions d=com.sibcraft.creeperborn.LuffyPowers.dimensions(p);if(d==null)d=ZoanPowers.dimensions(p);if(d==null){var wild=com.sibcraft.creeperborn.WildPowers.form(p);if(wild!=null)d=wild.dimensions();}if(d!=null)cir.setReturnValue(d);}}
    @Inject(method="onClimbable",at=@At("HEAD"),cancellable=true)
    private void creeperborn$wildClimb(CallbackInfoReturnable<Boolean> cir) {
        if ((Object)this instanceof Player player && (com.sibcraft.creeperborn.WildPowers.climb(player) || com.sibcraft.creeperborn.BrushPowers.climbing(player)))
            cir.setReturnValue(true);
    }

    @Inject(method="onSyncedDataUpdated",at=@At("TAIL"))
    private void creeperborn$wildDimensions(net.minecraft.network.syncher.EntityDataAccessor<?> key,
        org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if ((Object)this instanceof Player player && !(player.level() instanceof net.minecraft.server.level.ServerLevel)
            && ((WildFormData)player).creeperborn$wildKey(key)) player.refreshDimensions();
    }
}
