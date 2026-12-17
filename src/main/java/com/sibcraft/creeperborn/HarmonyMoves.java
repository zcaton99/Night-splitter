package com.sibcraft.creeperborn;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class HarmonyMoves {
    private static final int HOLD_TICKS = 7;
    private static final int LIGHTNING_CHARGE = 10;
    private static final int CHANNEL_TICKS = 60;
    private static final double CHANNEL_RANGE = 16;
    private static final double LIGHTNING_RANGE = 30;
    private static final Vec3 HEAD_SPHERE_CENTER = new Vec3(0, .12, 0);
    private static final EquipmentSlot[] ARMOR = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final DustParticleOptions WATER_GRIP = new DustParticleOptions(0x5797CB, .85f);
    private static final DustParticleOptions AIR_SPHERE = new DustParticleOptions(0xCFEDFF, .80f);
    private static final Map<UUID, Cast> casts = new HashMap<>();
    private static final Map<UUID, EnumMap<Element, Long>> recovery = new HashMap<>();

    private HarmonyMoves() {}

    private static final class Cast {
        final Player caster;
        final ServerLevel level;
        final Element element;
        final long pressed;
        long heartbeat;
        long started = -1;
        LivingEntity target;
        Vec3 origin;
        Vec3 aimAtStart;
        double distance;

        Cast(Player caster, ServerLevel level, Element element) {
            this.caster = caster;
            this.level = level;
            this.element = element;
            pressed = level.getGameTime();
            heartbeat = pressed + 15;
        }
    }

    private record Aim(LivingEntity target, Vec3 point) {}

    public static String name(Element element) {
        return switch (element) {
            case WATER -> "Bloodbending";
            case EARTH -> "Metal Crush";
            case AIR -> "Vacuum";
            case FIRE -> "Blue Lightning";
        };
    }

    static boolean press(Player player, Element element) {
        if (!(player.level() instanceof ServerLevel level) || !Mastery.harmony(player) || element == null) return false;
        casts.putIfAbsent(player.getUUID(), new Cast(player, level, element));
        return true;
    }

    static boolean release(Player player) {
        Cast cast = casts.get(player.getUUID());
        if (cast == null || cast.caster != player) return false;
        long held = cast.level.getGameTime() - cast.pressed;
        if (!valid(cast)) {
            finish(cast);
        } else if (held < HOLD_TICKS) {
            casts.remove(player.getUUID());
            Creeperborn.ABILITIES.move(player, 0);
            Creeperborn.say(player, Creeperborn.ABILITIES.cast(player));
        } else if (cast.element == Element.FIRE && held >= LIGHTNING_CHARGE && ready(cast)) {
            fire(cast);
            finish(cast);
        } else {
            finish(cast);
        }
        return true;
    }

    static void heartbeat(Player player) {
        Cast cast = casts.get(player.getUUID());
        if (cast != null && cast.caster == player) cast.heartbeat = cast.level.getGameTime() + 15;
    }

    public static void interrupt(Player player) {
        Cast cast = casts.get(player.getUUID());
        if (cast != null && cast.caster == player) finish(cast);
    }

    private static boolean valid(Cast cast) {
        Player player = cast.caster;
        return player.isAlive() && !player.isRemoved() && !player.isSpectator() && player.level() == cast.level
            && Mastery.harmony(player) && Progress.selected(player) == cast.element
            && !player.entityTags().contains("cb_mode_fruit") && !WaterRules.suppressed(player)
            && !Shackles.rooted(player) && !StringFruit.locked(player)
            && !CelestialPowers.rooted(player) && !NaturePowers.rooted(player)
            && !PairPowers.rooted(player) && !ClimatePowers.rooted(player);
    }

    private static boolean ready(Cast cast) {
        var cooldowns = recovery.get(cast.caster.getUUID());
        long remaining = cooldowns == null ? 0 : cooldowns.getOrDefault(cast.element, 0L) - cast.level.getGameTime();
        if (remaining <= 0) return true;
        Creeperborn.say(cast.caster, name(cast.element) + " cooling down for " + ((remaining + 19) / 20) + "s.");
        return false;
    }

    private static void finish(Cast cast) {
        casts.remove(cast.caster.getUUID(), cast);
        if (cast.started >= 0) {
            recovery.computeIfAbsent(cast.caster.getUUID(), id -> new EnumMap<>(Element.class))
                .put(cast.element, cast.level.getGameTime() + (cast.element == Element.FIRE ? 500 : 600));
        }
    }

    static void tick() {
        for (Cast cast : List.copyOf(casts.values())) {
            long now = cast.level.getGameTime();
            if (!valid(cast) || now > cast.heartbeat) {
                finish(cast);
                continue;
            }
            if (now - cast.pressed < HOLD_TICKS) continue;
            if (cast.element == Element.FIRE) {
                if (now - cast.pressed >= LIGHTNING_CHARGE && now % 2 == 0) {
                    Vec3 hand = LightningBolts.hand(cast.caster);
                    cast.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, hand.x, hand.y, hand.z, 4, .18, .18, .18, .03);
                    if (now - cast.pressed <= LIGHTNING_CHARGE + 1)
                        cast.level.playSound(null, cast.caster.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, .8f, 1.7f);
                }
                continue;
            }
            if (cast.started < 0) {
                if (!start(cast, now)) finish(cast);
                continue;
            }
            if (now - cast.started >= CHANNEL_TICKS || !targetValid(cast)) {
                finish(cast);
                continue;
            }
            channel(cast, now - cast.started);
        }
    }

    static boolean fullMoon(long clockTime) {
        long tickOfDay = Math.floorMod(clockTime, 24000);
        return Math.floorMod(Math.floorDiv(clockTime, 24000), 8) == 0
            && tickOfDay >= 13000 && tickOfDay < 23000;
    }

    private static boolean start(Cast cast, long now) {
        if (!ready(cast)) return false;
        if (cast.element == Element.WATER && (cast.level.dimension() != Level.OVERWORLD
                || !fullMoon(cast.level.getOverworldClockTime()))) {
            Creeperborn.say(cast.caster, "Bloodbending requires a full-moon night.");
            return false;
        }
        cast.target = aim(cast, CHANNEL_RANGE).target();
        if (cast.target == null || cast.element == Element.EARTH && metalDamage(cast.target) == 0
                || cast.element == Element.WATER && rooted(cast.target)) {
            Creeperborn.say(cast.caster, cast.element == Element.EARTH
                ? "Aim at an enemy wearing metal armor." : "Aim at an enemy to use " + name(cast.element) + ".");
            return false;
        }
        if (cast.element == Element.WATER && cast.target instanceof Player target
                && ZoanPowers.evadePower(cast.caster, target, "water")) return false;
        cast.started = now;
        cast.origin = cast.target.position();
        cast.distance = cast.caster.getEyePosition().distanceTo(cast.target.getEyePosition());
        cast.aimAtStart = cast.caster.getLookAngle().scale(cast.distance).add(cast.caster.getEyePosition());
        if (cast.element == Element.EARTH) EarthLiftPayload.playCrush(cast.caster);
        Creeperborn.say(cast.caster, name(cast.element) + "!");
        channel(cast, 0);
        return true;
    }

    private static boolean targetValid(Cast cast) {
        return PowerTargets.hostile(cast.caster, cast.target) && cast.caster.hasLineOfSight(cast.target)
            && cast.caster.distanceToSqr(cast.target) <= CHANNEL_RANGE * CHANNEL_RANGE
            && (cast.element != Element.EARTH || metalDamage(cast.target) > 0);
    }

    public static boolean rooted(LivingEntity target) {
        return casts.values().stream().anyMatch(cast ->
            cast.element == Element.WATER && cast.started >= 0 && cast.target == target);
    }

    private static void channel(Cast cast, long elapsed) {
        LivingEntity target = cast.target;
        switch (cast.element) {
            case WATER -> {
                target.setDeltaMovement(Vec3.ZERO);
                if (target instanceof net.minecraft.world.entity.Mob mob) mob.getNavigation().stop();
                Vec3 aim = cast.caster.getEyePosition().add(cast.caster.getLookAngle().scale(cast.distance));
                Vec3 drag = aim.subtract(cast.aimAtStart).multiply(1, 0, 1);
                if (drag.lengthSqr() > 4) drag = drag.normalize().scale(2);
                Vec3 step = cast.origin.add(drag).subtract(target.position()).multiply(1, 0, 1);
                if (step.lengthSqr() > .0144) step = step.normalize().scale(.12);
                Vec3 destination = target.position().add(step);
                if (step.lengthSqr() > .0001 && cast.level.hasChunkAt(net.minecraft.core.BlockPos.containing(destination))
                        && cast.level.getWorldBorder().isWithinBounds(net.minecraft.core.BlockPos.containing(destination))
                        && !StringFruit.blocked(target, destination)
                        && cast.level.noCollision(target, target.getBoundingBox().move(step))) {
                    if (target instanceof ServerPlayer player) {
                        player.connection.teleport(destination.x, destination.y, destination.z, target.getYRot(), target.getXRot());
                    } else {
                        target.setPos(destination.x, destination.y, destination.z);
                    }
                }
                if (elapsed % 3 == 0) {
                    Vec3 at = target.position().add(0, .65, 0);
                    cast.level.sendParticles(WATER_GRIP, at.x, at.y, at.z, 8, .35, .45, .35, .015);
                }
            }
            case EARTH -> {
                if (elapsed % 3 == 0 && metalDamage(target) > 0)
                    target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 5, 0), cast.caster);
                if (elapsed % 20 == 0) {
                    Abilities.damageElement(cast.level, cast.caster, target, Element.EARTH,
                        cast.caster.damageSources().playerAttack(cast.caster), metalDamage(target));
                    cast.level.playSound(null, target.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, .38f, 1.55f);
                }
            }
            case AIR -> {
                if (elapsed % 3 == 0) sphere(cast.level, target.getEyePosition().add(HEAD_SPHERE_CENTER), elapsed);
                if (elapsed % 20 == 0) {
                    DamageSource suffocation = new DamageSource(cast.caster.damageSources().inWall().typeHolder(), cast.caster);
                    Abilities.damageElement(cast.level, cast.caster, target, Element.AIR, suffocation, 2);
                }
            }
            case FIRE -> {}
        }
    }

    static float metalDamage(LivingEntity target) {
        float damage = 0;
        for (EquipmentSlot slot : ARMOR) {
            var id = BuiltInRegistries.ITEM.getKey(target.getItemBySlot(slot).getItem());
            if (!id.getNamespace().equals("minecraft")) continue;
            String material = id.getPath().split("_", 2)[0];
            damage += switch (material) {
                case "iron", "chainmail", "golden", "copper" -> .5f;
                case "netherite" -> .25f;
                default -> 0;
            };
        }
        return damage;
    }

    private static void sphere(ServerLevel level, Vec3 center, long elapsed) {
        for (int i = 0; i < 14; i++) {
            double y = 1 - (i + .5) * 2 / 14;
            double ring = Math.sqrt(1 - y * y);
            double angle = i * 2.39996 + elapsed * .21;
            Vec3 point = center.add(.46 * ring * Math.cos(angle), .46 * y, .46 * ring * Math.sin(angle));
            level.sendParticles(AIR_SPHERE, point.x, point.y, point.z, 1, 0, 0, 0, 0);
        }
    }

    private static void fire(Cast cast) {
        Aim hit = aim(cast, LIGHTNING_RANGE);
        Player player = cast.caster;
        LightningBolts.launch(player, LightningBolts.hand(player), hit.point(), false);
        cast.level.playSound(null, hit.point().x, hit.point().y, hit.point().z,
            SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, .7f, 1.4f);
        cast.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, hit.point().x, hit.point().y, hit.point().z, 14, .2, .2, .2, .08);
        if (hit.target() != null) {
            DamageSource bolt = new DamageSource(player.damageSources().lightningBolt().typeHolder(), player);
            Abilities.damageElement(cast.level, player, hit.target(), Element.FIRE, bolt, 10);
        }
        cast.started = cast.level.getGameTime();
        Creeperborn.say(player, "Blue Lightning!");
    }

    private static Aim aim(Cast cast, double range) {
        Player caster = cast.caster;
        Vec3 from = caster.getEyePosition();
        Vec3 far = from.add(caster.getLookAngle().scale(range));
        var block = cast.level.clip(new ClipContext(from, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        Vec3 end = block.getType() == HitResult.Type.MISS ? far : block.getLocation();
        Vec3 point = end;
        LivingEntity closest = null;
        double nearest = from.distanceToSqr(end);
        for (var entity : cast.level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(.45))) {
            if (!PowerTargets.hostile(caster, entity) || !caster.hasLineOfSight(entity)) continue;
            var intersection = entity.getBoundingBox().inflate(.20).clip(from, end);
            if (intersection.isPresent() && from.distanceToSqr(intersection.get()) < nearest) {
                point = intersection.get();
                nearest = from.distanceToSqr(point);
                closest = entity;
            }
        }
        return new Aim(closest, point);
    }

    static void forget(Player player) {
        for (Cast cast : List.copyOf(casts.values())) {
            if (cast.caster == player || cast.target == player) finish(cast);
        }
        recovery.remove(player.getUUID());
    }

    static void clear() {
        casts.clear();
        recovery.clear();
    }
}
