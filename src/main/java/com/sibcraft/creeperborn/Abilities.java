package com.sibcraft.creeperborn;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;

public final class Abilities {
    private final Map<UUID, Map<String, Long>> lastCasts = new HashMap<>();
    private final Map<UUID, Integer> moves = new HashMap<>();
    public final Rocks rocks = new Rocks();
    public final AirSteps airSteps = new AirSteps();
    public final Vortices vortices = new Vortices();
    private final AirGustTrail gustTrail = new AirGustTrail();
    private static final class Push {
        final LivingEntity caster, target;
        final Vec3 direction;
        Vec3 previous;
        double remaining;
        int ticks = 35;
        Push(LivingEntity caster, LivingEntity target, Vec3 direction, double distance) {
            this.caster = caster;
            this.target = target; this.direction = direction; this.remaining = distance; this.previous = target.position();
        }
    }
    private final Map<UUID, Push> pushes = new HashMap<>();
    public double pushRemaining(LivingEntity target) { Push p = pushes.get(target.getUUID()); return p == null ? 0 : p.remaining; }
    public static double elementRadius(Player p,Element e,double base){return Mastery.harmony(p)?12.5:Mastery.tier(p,e)>=3?10:base;}
    public void forget(Player p){HarmonyMoves.forget(p);lastCasts.remove(p.getUUID());moves.remove(p.getUUID());pushes.remove(p.getUUID());rocks.forget(p);gustTrail.forget(p);Shackles.forget(p);vortices.forget(p);airSteps.forget(p);FireAnimations.forget(p);WaterAnimations.forget(p);}
    public void clear() { HarmonyMoves.clear(); FireAnimations.clear(); WaterAnimations.clear(); lastCasts.clear(); moves.clear(); rocks.clear(); gustTrail.clear(); pushes.clear(); Shackles.clear(); vortices.clear(); airSteps.clear(); }
    public void tick() {
        HarmonyMoves.tick(); rocks.tick(); gustTrail.tick(); Shackles.tick(); vortices.tick(); WaterAnimations.tick(); FireAnimations.tick();
        Iterator<Push> iterator = pushes.values().iterator();
        while (iterator.hasNext()) {
            Push push = iterator.next(); LivingEntity t = push.target;
            if (t instanceof Player && (t.level() != push.caster.level() || !canTarget(push.caster, t))) {
                iterator.remove();
                continue;
            }
            Vec3 delta = t.position().subtract(push.previous);
            push.remaining -= Math.max(0, delta.x * push.direction.x + delta.z * push.direction.z);
            push.previous = t.position();
            if (!t.isAlive() || t.isRemoved() || --push.ticks <= 0 || push.remaining <= .05) {
                if (t.isAlive() && !t.isRemoved()) t.setDeltaMovement(0, t.getDeltaMovement().y, 0);
                iterator.remove(); continue;
            }
            double speed = Math.min(.8, push.remaining);
            t.setDeltaMovement(push.direction.x * speed, t.getDeltaMovement().y, push.direction.z * speed);
        }
    }
    public int move(Player p) { return moves.getOrDefault(p.getUUID(), 0); }
    public void move(Player p, int index) { moves.put(p.getUUID(), index); }
    public String cast(Player p) {
        if (!(p.level() instanceof ServerLevel level) || p.isSpectator() || !p.isAlive()) return "Cannot cast now.";
        if(WaterRules.suppressed(p))return "Fruit weakness: powers are disabled while submerged. Master all four elements to overcome it.";
        Element e = Progress.selected(p);
        if (e == null) return "Consume an elemental creeper heart first.";
        int move = move(p);
        if (!Mastery.allowed(p, e, move)) return e.moves[move] + " locked: move 2 needs 10 meaningful uses + 5 active minutes; move 3 needs 40 uses + 20 active minutes.";
        double power = EnvironmentPower.strength(p, e)*Mastery.collectionBonus(p);
        boolean mastered = Mastery.harmony(p);
        double harmony = Mastery.multiplier(p);
        String key = e.key() + move;
        Map<String, Long> timers = lastCasts.computeIfAbsent(p.getUUID(), id -> new HashMap<>());
        int baseCooldown = e.cooldowns[move];
        int cooldown = mastered ? (baseCooldown + 3) / 4 : baseCooldown;
        long now = level.getGameTime();
        Long previousCast = timers.get(key);
        if (previousCast != null && now < previousCast + cooldown) {
            return "Cooling down: " + ((previousCast + cooldown - now + 19) / 20) + "s.";
        }
        if(e==Element.AIR&&move==1&&!airSteps.use(p,now))
            return "Air Step recharging: "+airSteps.recoverySeconds(p,now)+"s. Master all four elements for unlimited steps.";
        timers.put(key, now);
        if (move == 0 && e == Element.EARTH) rocks.throwBoulder(p, power);
        else if (move == 0) bolt(level, p, e, power);
        else switch (e) {
            case EARTH -> {
                if (move == 1) {
                    EarthLiftPayload.playWall(p);
                    rocks.guard(p, (int)Math.round((mastered ? 160 : 100) * power));
                } else {
                    double radius = mastered ? 15 : 10;
                    int duration = (int)Math.round((mastered ? 180 : 80) * Mastery.collectionBonus(p));
                    for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius))) {
                        if (canTarget(p, target) && target.distanceToSqr(p) <= radius * radius
                                && p.hasLineOfSight(target)) {
                            Shackles.bind(p, target, duration);
                        }
                    }
                }
            }
            case WATER -> {
                if (move == 1) {
                    effect(p, MobEffects.RESISTANCE, (int)Math.round(80 * power * harmony), 0); WaterAnimations.guard(p,elementRadius(p,e,5),()->pulse(level, p, e, elementRadius(p,e,5), (float)(3 * power), 10 * power));
                } else {
                    int foodBefore=p.getFoodData().getFoodLevel();
                    float before = p.getHealth(); p.heal((float)(4 * power * harmony)); p.clearFire();
                    p.getFoodData().setFoodLevel(20);
                    if (p.getHealth() > before || foodBefore<20) Mastery.credit(p, e);
                }
            }
            case FIRE -> {
                if (move == 1) {FireAnimations.ring(p,elementRadius(p,e,4));pulse(level, p, e, elementRadius(p,e,4), (float)(5 * power), 4 * power);}
                else {
                    int protection=(int)Math.round(160 * power * harmony);
                    float before=p.getHealth();p.heal((float)(10*Mastery.collectionBonus(p)*harmony));
                    if(p.getHealth()>before)Mastery.credit(p,e);
                    effect(p, MobEffects.FIRE_RESISTANCE, (int)Math.round(160 * power * harmony), 0);
                    effect(p, MobEffects.RESISTANCE, protection, 0);
                    float extra=(float)(p.getMaxHealth()/2*Mastery.elementalBonus(p)), previous=p.getAbsorptionAmount();
                    if(previous<extra){
                        effect(p,MobEffects.ABSORPTION,protection,Math.max(0,(int)Math.ceil(extra/4)-1));
                        p.setAbsorptionAmount(Math.max(previous,extra));
                    }
                }
            }
            case AIR -> {
                if (move == 1) {
                    Vec3 direction = p.getLookAngle();
                    p.setIgnoreFallDamageFromCurrentImpulse(true, p.position());
                    Vec3 impulse = direction.scale(1.2 * power * harmony);
                    if (p.onGround()) impulse = new Vec3(impulse.x, Math.max(.65 * power * harmony, impulse.y), impulse.z);
                    p.setDeltaMovement(impulse);
                    if (p instanceof ServerPlayer sp) {
                        ((com.sibcraft.creeperborn.mixin.AirStepConnectionAccessor)sp.connection).creeperborn$resetAirStepCounter(0);
                        sp.connection.send(new ClientboundSetEntityMotionPacket(p));
                    }
                } else vortices.start(p,power);
            }
        }
        particles(level, e, p.position().add(0, 1, 0), 20);
        return e.moves[move] + "!";
    }
    public static boolean waterSource(Player p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++)
            if (p.getInventory().getItem(i).is(Items.WATER_BUCKET)) return true;
        BlockPos center = p.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-4, -2, -4), center.offset(4, 2, 4))) {
            int x = pos.getX(), z = pos.getZ();
            if (p.level().hasChunksAt(x, z, x, z) && p.level().getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER)) return true;
        }
        return false;
    }
    private void bolt(ServerLevel level, Player p, Element e, double power) {
        Vec3 origin = p.getEyePosition(), direction = p.getLookAngle();
        double maximum=Mastery.harmony(p)?50:Mastery.tier(p,e)>=3?32:16;
        Vec3 end = origin.add(direction.scale(maximum));
        var block = level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        double range = block.getType() == HitResult.Type.MISS ? maximum : origin.distanceTo(block.getLocation());
        LivingEntity best = null; double closest = range;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(maximum+1))) {
            if (!canTarget(p, target) || !p.hasLineOfSight(target)) continue;
            var intersection = target.getBoundingBox().inflate(0.35).clip(origin, origin.add(direction.scale(range)));
            if (intersection.isPresent()) {
                double d = origin.distanceTo(intersection.get());
                if (d < closest) { closest = d; best = target; }
            }
        }
        if(e==Element.WATER)WaterAnimations.whip(p,origin.add(direction.scale(closest)));
        else if(e==Element.FIRE)FireAnimations.fireball(p,origin.add(direction.scale(closest)));
        else gustTrail.start(p, origin, origin.add(direction.scale(closest)));
        if (best != null) strike(level, p, best, e, (float)((e == Element.AIR ? 2 : 6) * power), (e == Element.AIR ? 1.1 : .35) * power);
    }
    private void pulse(ServerLevel level, LivingEntity caster, Element e, double radius, float damage, double distance) {
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(radius))) {
            if (!canTarget(caster, target) || target.distanceToSqr(caster) > radius * radius || !caster.hasLineOfSight(target)) continue;
            if (!strike(level, caster, target, e, damage, 0)) continue;
            Vec3 delta = target.position().subtract(caster.position());
            Vec3 direction = new Vec3(delta.x, 0, delta.z).normalize();
            pushes.put(target.getUUID(), new Push(caster, target, direction, distance));
            target.setDeltaMovement(direction.x * .8, .15, direction.z * .8);
        }
    }
    private static void area(ServerLevel level, LivingEntity caster, Element e, double radius, float damage, double push) {
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(radius))) {
            if (canTarget(caster, target) && target.distanceToSqr(caster) <= radius * radius
                    && caster.hasLineOfSight(target)) strike(level, caster, target, e, damage, push);
        }
    }
    static boolean canTarget(LivingEntity caster, LivingEntity target) {
        if (caster == target || !target.isAlive() || Azure.ownedProxy(target, caster)) return false;
        if (target instanceof Player victim) {
            return caster instanceof Player attacker && !victim.isCreative() && !victim.isSpectator()
                    && attacker.canHarmPlayer(victim);
        }
        return target instanceof Enemy;
    }

    public static boolean strike(ServerLevel level, LivingEntity caster, LivingEntity target, Element e, float damage, double push) {
        if (Azure.ownedProxy(target, caster)) return false;
        boolean playerCombat = caster instanceof Player && target instanceof Player;
        if (playerCombat && !canTarget(caster, target)) return false;
        if (caster instanceof Player p && target instanceof Enemy && target.isAlive()) Mastery.credit(p, e);
        if (caster instanceof Player p) damage *= (float)Mastery.multiplier(p);
        if(caster instanceof Player p&&e==Element.FIRE)damage*=(float)CelestialPowers.fireBonus(p);
        if (damage > 0) {
            var source = caster instanceof Player p ? caster.damageSources().playerAttack(p) : caster.damageSources().mobAttack(caster);
            boolean damaged = damageElement(level, caster, target, e, source, damage);
            if (ZoanPowers.absorbed(target, source) || (playerCombat && !damaged)) return false;
        }
        if (!target.isAlive()) return false;
        if (e == Element.WATER || e == Element.EARTH) effect(target, MobEffects.SLOWNESS, 50, 0);
        if (e == Element.FIRE) target.setRemainingFireTicks(40);
        Vec3 delta = target.position().subtract(caster.position());
        Vec3 horizontal = new Vec3(delta.x, 0, delta.z).normalize().scale(push);
        target.setDeltaMovement(target.getDeltaMovement().add(horizontal.x, 0.15, horizontal.z));
        particles(level, e, target.position().add(0, 0.7, 0), 8);
        return true;
    }
    static boolean damageElement(ServerLevel level, LivingEntity caster, LivingEntity target, Element element,
                                 net.minecraft.world.damagesource.DamageSource source, float damage) {
        Rubber.fireBending(element == Element.FIRE);
        if (caster instanceof Player player) {
            ClimatePowers.beginElement(player, element);
            NaturePowers.beginElement(player, element);
            CelestialPowers.beginElement(player, element);
        }
        ZoanPowers.beginElement(caster, element);
        try {
            if (target instanceof Player victim && (TimePowers.intercept(victim, source, damage)
                    || LuffyPowers.intercept(victim, source, damage))) return false;
            return target.hurtServer(level, source, damage);
        } finally {
            Rubber.fireBending(false);
            ClimatePowers.endElement();
            NaturePowers.endElement();
            CelestialPowers.endElement();
            ZoanPowers.endElement();
        }
    }

    private static void effect(LivingEntity p, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, int duration, int amp) {
        p.addEffect(new MobEffectInstance(effect, duration, amp));
    }
    public static void particles(ServerLevel level, Element e, Vec3 pos, int count) {
        level.sendParticles(e.particle, pos.x, pos.y, pos.z, count, .2, .3, .2, .02);
    }
}


