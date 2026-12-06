package com.sibcraft.creeperborn;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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

    static List<BlockHitResult> layers(Level level, Vec3 column, int limit) {
        BlockPos origin = BlockPos.containing(column);
        if (!level.hasChunkAt(origin)) return List.of();
        int top = Math.min(level.getMaxY(), origin.getY() + HEIGHT);
        int bottom = Math.max(level.getMinY(), origin.getY() - HEIGHT - 1);
        var layers = new ArrayList<BlockHitResult>();
        var at = new BlockPos.MutableBlockPos();
        // A roof and the exposed floor underneath it are different surfaces in the same column.
        boolean openAbove = true;
        for (int y = top; y >= bottom; y--) {
            at.set(origin.getX(), y, origin.getZ());
            var block = level.getBlockState(at);
            if (block.isAir()) {
                openAbove = true;
                continue;
            }
            var from = new Vec3(column.x, y + 1.001, column.z);
            var to = new Vec3(column.x, y - .001, column.z);
            var shape = block.getCollisionShape(level, at);
            var upper = shape.clip(from, to, at);
            if (upper == null) {
                openAbove = true;
                continue;
            }
            if ((openAbove || upper.getLocation().y < y + .98)
                    && Math.abs(upper.getLocation().y - column.y) <= HEIGHT) {
                layers.add(new BlockHitResult(upper.getLocation(), upper.getDirection(), at.immutable(), false));
            }
            var lower = shape.clip(to, from, at);
            openAbove = lower != null && lower.getLocation().y > y + .02;
        }
        layers.sort(Comparator.comparingDouble(hit -> Math.abs(hit.getLocation().y - column.y)));
        if (layers.size() > limit) layers.subList(limit, layers.size()).clear();
        layers.sort(Comparator.comparingDouble(hit -> hit.getLocation().y));
        return layers;
    }

    static boolean nearFloor(Entity entity, double height) {
        var hit = below(entity.level(), entity, entity.position().add(0, .16, 0), height + .16);
        return hit != null && entity.getY() >= hit.getLocation().y - .16;
    }
}
