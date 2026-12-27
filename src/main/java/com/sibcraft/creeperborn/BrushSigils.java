package com.sibcraft.creeperborn;

import java.util.HashMap;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class BrushSigils {
    static final double RADIUS = .85;
    private static final int BIND_TICKS = 40;
    private static final HashMap<UUID, Binding> bindings = new HashMap<>();

    private record Binding(Player owner, LivingEntity target, ServerLevel level, long expires,
                           Vec3 origin, BrushSigilInk ink) {}

    private BrushSigils() {}

    private static boolean eligible(Player owner, LivingEntity target) {
        return !(target instanceof PaintedCreation) && !owner.isAlliedTo(target)
            && PowerTargets.hostile(owner, target);
    }

    static LivingEntity steppedOn(Player owner, ServerLevel level, Vec3 position) {
        var area = new AABB(position.x - RADIUS, position.y - .20, position.z - RADIUS,
                            position.x + RADIUS, position.y + .22, position.z + RADIUS);
        LivingEntity closest = null;
        double distance = Double.MAX_VALUE;
        for (var target : level.getEntitiesOfClass(LivingEntity.class, area,
                entity -> eligible(owner, entity) && !entity.isPassenger()
                    && entity.getY() >= position.y - .20 && entity.getY() <= position.y + .19)) {
            double candidate = target.distanceToSqr(position);
            if (candidate >= distance || level.clip(new ClipContext(position.add(0, .12, 0),
                    target.position().add(0, .12, 0), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, target)).getType() != HitResult.Type.MISS) continue;
            closest = target;
            distance = candidate;
        }
        return closest;
    }

    static void cast(Player owner, LivingEntity target, ServerLevel level, Vec3 origin, BrushSigilInk ink) {
        if (!eligible(owner, target) || level != owner.level() || ZoanPowers.evadePower(owner, target, "brush")) return;
        var point = target.position().add(0, .14, 0);
        for (var color : ink.effects()) spark(level, point, color, 10);
        if (ink.effects().contains(BrushSigilInk.Color.SHOCK)) {
            var source = owner.damageSources().playerAttack(owner);
            ZoanPowers.poweredHit(owner, target, "brush", source, ink.rainbow() ? 1.5f : 3);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z, 12, .35, .3, .35, .08);
        }
        if (!target.isAlive()) return;
        if (ink.effects().contains(BrushSigilInk.Color.FIRE)) target.igniteForSeconds(ink.rainbow() ? 2 : 4);
        if (ink.effects().contains(BrushSigilInk.Color.POISON))
            target.addEffect(new MobEffectInstance(MobEffects.POISON, ink.rainbow() ? 65 : 100), owner);

        if (ink.binds()) {
            var binding = new Binding(owner, target, level, level.getGameTime() + BIND_TICKS, origin, ink);
            bindings.putIfAbsent(target.getUUID(), binding);
            pin(target);
        } else {
            release(owner, target, origin, ink);
        }
    }

    private static void release(Player owner, LivingEntity target, Vec3 origin, BrushSigilInk ink) {
        if (ink.effects().contains(BrushSigilInk.Color.SLOW))
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ink.rainbow() ? 35 : 65, ink.rainbow() ? 0 : 1), owner);
        if (ink.effects().contains(BrushSigilInk.Color.SHOCK)) {
            Vec3 toward = origin.subtract(target.position());
            if (toward.horizontalDistanceSqr() < .001) toward = owner.position().subtract(target.position());
            if (toward.horizontalDistanceSqr() < .001) toward = Vec3.directionFromRotation(0, owner.getYRot()).reverse();
            target.knockback(ink.rainbow() ? .37 : .65, toward.x, toward.z,
                owner.damageSources().playerAttack(owner), 0, true);
        }
    }

    private static void spark(ServerLevel level, Vec3 point, BrushSigilInk.Color color, int count) {
        level.sendParticles(new DustParticleOptions(BrushDrawing.COLORS[color.swatch], 1.35f),
            point.x, point.y, point.z, count, .28, .12, .28, .02);
    }

    private static boolean valid(Binding binding) {
        return binding.owner.isAlive() && !binding.owner.isRemoved() && binding.owner.level() == binding.level
            && binding.target.level() == binding.level && eligible(binding.owner, binding.target);
    }

    public static boolean rooted(LivingEntity target) {
        var binding = bindings.get(target.getUUID());
        return binding != null && binding.target == target && valid(binding)
            && binding.level.getGameTime() < binding.expires;
    }

    static void tick() {
        var iterator = bindings.values().iterator();
        while (iterator.hasNext()) {
            var binding = iterator.next();
            if (!valid(binding)) {
                iterator.remove();
                continue;
            }
            long time = binding.level.getGameTime();
            if (time >= binding.expires) {
                iterator.remove();
                release(binding.owner, binding.target, binding.origin, binding.ink);
                continue;
            }
            pin(binding.target);
            if (time % 4 == 0) drawBinding(binding, time);
        }
    }

    private static void drawBinding(Binding binding, long time) {
        Vec3 feet = binding.target.position();
        double radius = binding.target.getBbWidth() * .5 + .12;
        var colors = binding.ink.effects();
        for (int strand = 0; strand < 4; strand++) {
            for (int step = 0; step < 4; step++) {
                double angle = time * .22 + strand * Math.PI / 2 + step * .28;
                Vec3 point = feet.add(Math.cos(angle) * radius, .06 + step * .18, Math.sin(angle) * radius);
                int swatch = colors.get((strand + step) % colors.size()).swatch;
                binding.level.sendParticles(new DustParticleOptions(BrushDrawing.COLORS[swatch], 1.1f),
                    point.x, point.y, point.z, 1, .015, .015, .015, 0);
            }
        }
    }

    private static void pin(LivingEntity target) {
        target.setDeltaMovement(Vec3.ZERO);
        if (target instanceof Mob mob) mob.getNavigation().stop();
    }

    static void forget(Player player) {
        bindings.values().removeIf(binding -> binding.owner == player || binding.target == player);
    }

    static void clear() {
        bindings.clear();
    }
}
