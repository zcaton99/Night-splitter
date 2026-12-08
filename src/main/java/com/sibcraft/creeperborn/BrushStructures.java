package com.sibcraft.creeperborn;

import com.sibcraft.creeperborn.BrushDrawing.Kind;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class BrushStructures {
    static final float THICKNESS = .22f;
    record Platform(Vec3 top, float width, float depth, Direction direction) {
        AABB bounds(double bottom, double height) {
            boolean spanX = direction.getAxis() == Direction.Axis.Z;
            double x = (spanX ? width : depth) / 2.0;
            double z = (spanX ? depth : width) / 2.0;
            return new AABB(top.x - x, bottom, top.z - z, top.x + x, bottom + height, top.z + z);
        }
    }

    private BrushStructures() {}

    static List<Platform> plan(ServerLevel level, Player player, Kind kind, int tier) {
        Direction direction = Direction.fromYRot(player.getYRot());
        BlockPos start = player.blockPosition();
        if (!support(level, start)) return List.of();
        Vec3 forward = new Vec3(direction.getStepX(), 0, direction.getStepZ());
        Vec3 center = Vec3.atBottomCenterOf(start);
        int range = 6 + tier * 4;
        if (kind == Kind.BRIDGE) {
            int firstGap = 0;
            for (int i = 1; i <= range; i++) {
                BlockPos column = start.relative(direction, i);
                if (!level.hasChunkAt(column)) break;
                if (!support(level, column)) {
                    if (firstGap == 0) firstGap = i;
                } else if (firstGap > 0) {
                    if (firstGap > 3) break;
                    var deck = new Platform(center.add(forward.scale((firstGap + i - 1) / 2.0)),
                        1.0f, i - firstGap, direction);
                    return clear(level, player, deck) ? List.of(deck) : List.of();
                }
            }
            return List.of();
        }

        Vec3 eye = player.getEyePosition();
        var hit = level.clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(range)),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        BlockPos aimed = hit.getBlockPos();
        int target = hit.getType() == HitResult.Type.MISS ? 2
            : (aimed.getX() - start.getX()) * direction.getStepX() + (aimed.getZ() - start.getZ()) * direction.getStepZ();
        target = Math.clamp(target, 2, range);
        List<Platform> best = List.of();
        int bestScore = Integer.MAX_VALUE;
        for (int distance = 2; distance <= range; distance++) {
            BlockPos column = start.relative(direction, distance);
            if (!level.hasChunkAt(column)) break;
            int score = Math.abs(target - distance);
            if (score >= bestScore) continue;
            for (int rise = tier * 2 + 1; rise > 0; rise--) {
                BlockPos landing = column.above(rise);
                if (!support(level, landing) || !level.getBlockState(landing).isAir()
                        || !level.getBlockState(landing.above()).isAir()) continue;
                var route = stairs(level, player, center, forward, direction, distance, rise);
                if (route.isEmpty()) continue;
                best = route;
                bestScore = score;
                break;
            }
        }
        return best;
    }

    private static List<Platform> stairs(ServerLevel level, Player player, Vec3 center, Vec3 forward,
                                         Direction direction, int distance, int rise) {
        int steps = rise * 2;
        double depth = (distance - 1.0) / steps;
        if (depth < .34) return List.of();
        var stepsToLanding = new ArrayList<Platform>(steps);
        for (int i = 0; i < steps; i++) {
            Vec3 at = center.add(forward.scale(.5 + (i + .5) * depth)).add(0, (i + 1) * .5, 0);
            Platform tread = new Platform(at, 1.0f, (float)depth, direction);
            if (!clear(level, player, tread)) return List.of();
            stepsToLanding.add(tread);
        }
        return stepsToLanding;
    }

    private static boolean support(ServerLevel level, BlockPos feet) {
        BlockPos below = feet.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    private static boolean clear(ServerLevel level, Player player, Platform platform) {
        AABB space = platform.bounds(platform.top.y - THICKNESS, THICKNESS + 1.8).deflate(.001);
        return level.getWorldBorder().isWithinBounds(space) && level.noBlockCollision(player, space);
    }
}
