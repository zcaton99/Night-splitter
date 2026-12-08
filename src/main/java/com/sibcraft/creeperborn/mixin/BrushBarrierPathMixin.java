package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.BrushPowers;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PathfindingContext.class)
public abstract class BrushBarrierPathMixin {
    @Unique private List<AABB> creeperborn$barriers;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void creeperborn$snapshotBarriers(CollisionGetter world, Mob mob, CallbackInfo info) {
        creeperborn$barriers = mob.level() instanceof ServerLevel level ? BrushPowers.barrierBounds(level) : List.of();
    }

    @Inject(method = "getPathTypeFromState", at = @At("HEAD"), cancellable = true)
    private void creeperborn$avoidPaint(int x, int y, int z, CallbackInfoReturnable<PathType> info) {
        for (AABB bounds : creeperborn$barriers) {
            if (bounds.intersects(x, y, z, x + 1, y + 1, z + 1)) {
                info.setReturnValue(PathType.BLOCKED);
                return;
            }
        }
    }
}
