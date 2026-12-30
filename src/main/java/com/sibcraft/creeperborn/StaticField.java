package com.sibcraft.creeperborn;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A stationary Lightning fruit trap with per-target pulse timing. */
final class StaticField {
    static final int COOLDOWN = 240;
    private static final int DURATION = 120;
    private static final double RADIUS = 4;
    private static final double REACH = 12;

    private final ServerLevel level;
    private final Vec3 center;
    private final long start;
    private final Map<UUID, Long> nextHit = new HashMap<>();
    private boolean landedHit;

    private StaticField(ServerLevel level, Vec3 center) {
        this.level = level;
        this.center = center;
        this.start = level.getGameTime();
    }

    static StaticField place(Player owner) {
        if (!(owner.level() instanceof ServerLevel level)) return null;
        Vec3 eye = owner.getEyePosition();
        BlockHitResult ground = trace(level, owner, eye, eye.add(owner.getLookAngle().scale(REACH)));
        if (ground.getType() == HitResult.Type.MISS || ground.getDirection() != Direction.UP) {
            ground = trace(level, owner, owner.position().add(0, .1, 0), owner.position().add(0, -3, 0));
        }
        if (ground.getType() == HitResult.Type.MISS || ground.getDirection() != Direction.UP
            || !level.hasChunkAt(ground.getBlockPos()) || !level.getWorldBorder().isWithinBounds(ground.getBlockPos())) return null;
        return new StaticField(level, ground.getLocation().add(0, .08, 0));
    }

    boolean tick(Player owner) {
        long now = level.getGameTime();
        long age = now - start;
        if (age >= DURATION || owner.level() != level || !level.hasChunkAt(BlockPos.containing(center))) return false;
        if (age % 6 == 0) crackle(owner, age / 6);
        if (age % 4 == 0) pulse(owner, now);
        return true;
    }

    private void pulse(Player owner, long now) {
        nextHit.values().removeIf(ready -> now >= ready);
        AABB bounds = new AABB(center.x - RADIUS, center.y - .6, center.z - RADIUS,
            center.x + RADIUS, center.y + 2, center.z + RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, bounds, e -> PowerTargets.hostile(owner, e))) {
            Vec3 feet = target.position();
            double dx = feet.x - center.x;
            double dz = feet.z - center.z;
            if (dx * dx + dz * dz > RADIUS * RADIUS || Math.abs(feet.y - center.y) > 1.6
                || nextHit.containsKey(target.getUUID())) continue;
            Vec3 body = feet.add(0, Math.min(.5, target.getBbHeight() / 2), 0);
            if (trace(level, owner, center, body).getType() != HitResult.Type.MISS) continue;
            nextHit.put(target.getUUID(), now + 20);
            if (Lightning.hit(owner, target, 3)) {
                target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 24, 1), owner);
                if (!landedHit) {
                    Lightning.credit(owner);
                    landedHit = true;
                }
            }
        }
    }

    private void crackle(Player owner, long phase) {
        for (int i = 0; i < 24; i++) {
            Vec3 point = point((i + (phase % 2) * .5) * Math.PI / 12, RADIUS, .12);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z, 1, 0, .08, 0, .02);
        }

        double angle = phase * 2.4;
        LightningBolts.launch(owner, point(angle, RADIUS, .25), point(angle + .42, RADIUS, .3), false);
        LightningBolts.launch(owner, point(angle + 1.8, 1.1, .5), point(angle + 3, 3, .22), false);
    }

    private Vec3 point(double angle, double radius, double height) {
        return center.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
    }

    private static BlockHitResult trace(ServerLevel level, Player owner, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
    }
}
