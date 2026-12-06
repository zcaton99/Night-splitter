package com.sibcraft.creeperborn;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Terrain effects operate on local, loaded surfaces above and below the cast. */
public final class TerrainSurface {
    public static final int HEIGHT = 24;

    private TerrainSurface() {}

    static BlockHitResult below(Level level, Entity entity, Vec3 from, double depth) {
        if (!level.hasChunkAt(BlockPos.containing(from))) return null;
        var hit = level.clip(new ClipContext(from, from.add(0, -depth, 0),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    static BlockHitResult at(Level level, Entity entity, Vec3 column) {
        return below(level, entity, column.add(0, HEIGHT + .05, 0), HEIGHT * 2 + .1);
    }

    static boolean nearFloor(Entity entity, double height) {
        var hit = below(entity.level(), entity, entity.position().add(0, .16, 0), height + .16);
        return hit != null && entity.getY() >= hit.getLocation().y - .16;
    }
}
