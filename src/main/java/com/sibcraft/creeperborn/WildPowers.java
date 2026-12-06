package com.sibcraft.creeperborn;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class WildPowers {
    static final int FLIGHT_TICKS = 9 * 60 * 20;
    static final int REST_TICKS = 30 * 20;
    private static final int AGGRO_TICKS = 30 * 20;
    public static final int AIRBORNE = 8, ACTING = 16, CLIMBING = 32, IN_WATER = 64, SWIMMING = 128;
    private static final String FUEL = "cb_wild_flight_";
    private static final String REST = "cb_wild_rest_";
    private static final String OWN_FLIGHT = "cb_wild_granted_flight";
    private static final Identifier SPEED = Identifier.fromNamespaceAndPath("creeperborn", "wild_speed");
    private static final Map<UUID, State> states = new HashMap<>();

    private static final class State {
        final Player owner;
        final ServerLevel level;
        final Map<UUID, Long> provoked = new HashMap<>();
        Vec3 lastPosition;
        int held = -1, fuel;
        long pressed, heartbeat, swapReady, actionReady, actionEnds, restUntil;
        State(Player player) {
            owner = player;
            level = (ServerLevel) player.level();
            lastPosition = player.position();
            fuel = player.entityTags().stream().anyMatch(t -> t.startsWith(FUEL)) ? Mastery.get(player, FUEL) : FLIGHT_TICKS;
            restUntil = player.entityTags().stream().filter(t -> t.startsWith(REST))
                .map(t -> t.substring(REST.length())).mapToLong(WildPowers::readTime).max().orElse(0);
        }
    }

    private WildPowers() {}
    public static int flags(Player p) { return ((WildFormData) p).creeperborn$wildFlags(); }
    public static WildForm form(Player p) { return WildForm.fromFlags(flags(p)); }
    public static boolean unlocked(Player p) {
        return p.entityTags().contains("cb_fruit_wild") && p.getUUID().equals(FruitClaims.owner("wild"));
    }
    public static boolean selected(Player p) { return unlocked(p) && p.entityTags().contains("cb_mode_fruit") && Dark.matches(p, "wild"); }
    public static boolean pacifies(Mob mob, LivingEntity target) {
        if (!(target instanceof Player player) || !(mob.level() instanceof ServerLevel)
                || player.level() != mob.level() || form(player) == null) return false;
        var state = states.get(player.getUUID());
        return state != null && state.owner == player && state.provoked.getOrDefault(mob.getUUID(), 0L) <= now(player);
    }

    public static void provoke(LivingEntity target, DamageSource source, float damage) {
        if (!(target instanceof Mob mob) || !(source.getEntity() instanceof Player player) || damage <= 0
                || mob.level() != player.level() || form(player) == null) return;
        var state = states.get(player.getUUID());
        if (state != null && state.owner == player) state.provoked.put(mob.getUUID(), now(player) + AGGRO_TICKS);
    }

    public static boolean aquatic(Player p) { WildForm f = form(p); return f != null && f.aquatic; }
    public static int tier(Player p) { return unlocked(p) ? Rubber.progressTier(Mastery.get(p, "cb_wild_uses_"), Mastery.get(p, "cb_wild_time_")) : 0; }
    public static void grant(Player p, int tier) {
        Mastery.set(p, "cb_wild_uses_", tier == 3 ? 40 : tier == 2 ? 10 : 0);
        Mastery.set(p, "cb_wild_time_", tier == 3 ? 3600 : tier == 2 ? 300 : 0);
    }
    public static boolean consume(Player p, ItemStack stack) {
        if (stack.isEmpty() || !Relics.kind(stack).equals("fruit:wild") || !FruitClaims.claimItem(p, stack, "wild")) return false;
        p.addTag("cb_fruit_wild");
        grant(p, Relics.captureTier(stack));
        p.addTag("cb_mode_fruit");
        if (Dark.unlocked(p)) Dark.selectConsumed(p, "wild");
        stack.shrink(1);
        return true;
    }
    private static long readTime(String value) {
        try { return Long.parseLong(value); }
        catch (NumberFormatException ignored) { return 0; }
    }
    private static long now(Player p) { return p.level().getGameTime(); }
    private static boolean usable(Player p) {
        return p.level() instanceof ServerLevel && selected(p) && p.isAlive() && !p.isRemoved() && !p.isSpectator()
            && !p.isPassenger() && !Dark.suppressed(p) && !StringFruit.controlled(p)
            && !NaturePowers.rooted(p) && !CelestialPowers.rooted(p) && !ClimatePowers.rooted(p) && !PairPowers.rooted(p)
            && !LuffyPowers.rooted(p) && !Shackles.rooted(p);
    }
    private static State state(Player p) {
        State s = states.get(p.getUUID());
        if (s != null && (s.owner != p || s.level != p.level())) { forget(s.owner); s = null; }
        if (s == null) { s = new State(p); states.put(p.getUUID(), s); }
        return s;
    }
    public static void press(Player p, int move) {
        if (!usable(p) || move < 0 || move > 2) return;
        State s = state(p);
        if (s.held >= 0) return;
        s.held = move;
        s.pressed = now(p);
        heartbeat(p);
    }
    public static void heartbeat(Player p) {
        State s = states.get(p.getUUID());
        if (s != null) s.heartbeat = now(p) + 15;
    }
    public static void cancelInput(Player p) {
        State s = states.get(p.getUUID());
        if (s != null) s.held = -1;
    }
    public static void release(Player p, int move) {
        State s = states.get(p.getUUID());
        if (s == null || s.held != move) return;
        s.held = -1;
        Creeperborn.say(p, cast(p, move, now(p) - s.pressed));
    }
    static String cast(Player p, int move, long held) {
        if (!usable(p) || move < 0 || move > 2) return "Wild-Wild powers unavailable.";
        State s = state(p);
        if (now(p) < s.swapReady) return "Give your form a moment before switching.";
        WildForm requested = WildForm.values()[move * 2 + (held >= 7 ? 1 : 0)];
        WildForm next = form(p) == requested ? null : requested;
        if (next != null && !next.aquatic && !Mastery.harmony(p) && WaterRules.immersed(p))
            return "Choose Dolphin or Turtle while submerged.";
        var size = next == null ? net.minecraft.world.entity.EntityDimensions.scalable(.6f, 1.8f) : next.dimensions();
        if (!s.level.noCollision(p, size.makeBoundingBox(p.position()).deflate(.001))) return "Find more room to change forms.";
        FormCarry.replacing(p, "wild");
        s.swapReady = now(p) + (tier(p) >= 3 ? 10 : 16);
        s.actionEnds = 0;
        form(s, next);
        if (next == null) return "Back to human form.";
        sound(p, next, false);
        return next.title + " form" + (next == WildForm.PARROT ? " | double-tap jump to fly" : "");
    }
    private static void form(State s, WildForm next) {
        Player p = s.owner;
        if (next != WildForm.PARROT) recover(p);
        if (next == null) s.provoked.clear();
        ((WildFormData)p).creeperborn$wildFlags(next == null ? 0 : next.code());
        p.refreshDimensions();
        var speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SPEED);
            double factor = next == WildForm.WOLF ? .45 : next == WildForm.BEAR ? -.18 : next == WildForm.TURTLE ? -.36 : 0;
            if (factor != 0) speed.addTransientModifier(new AttributeModifier(SPEED, factor, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        if (next == WildForm.PARROT) flight(s);
    }
    private static void flight(State s) {
        Player p = s.owner;
        if (form(p) != WildForm.PARROT || p.getAbilities().instabuild || p.isSpectator()) return;
        if (s.restUntil > 0 && now(p) >= s.restUntil) {
            s.restUntil = 0;
            s.fuel = FLIGHT_TICKS;
            saveFlight(s);
        }
        if (s.fuel > 0 && s.restUntil == 0 && !p.getAbilities().mayfly) {
            p.addTag(OWN_FLIGHT);
            p.getAbilities().mayfly = true;
            p.onUpdateAbilities();
        }
        if (s.fuel > 0 && p.getAbilities().flying && !p.onGround() && --s.fuel == 0) {
            s.restUntil = now(p) + REST_TICKS;
            saveFlight(s);
            recover(p);
            Creeperborn.say(p, "Parrot needs 30 seconds of rest. Glide down.");
        }
        if (p.getAbilities().flying && now(p) % 200 == 0) {
            saveFlight(s);
            Creeperborn.say(p, "Parrot flight: " + (s.fuel + 19) / 20 + "s left");
        }
    }
    private static void saveFlight(State s) {
        if (unlocked(s.owner)) {
            Mastery.set(s.owner, FUEL, s.fuel);
            for (String tag : java.util.Set.copyOf(s.owner.entityTags())) if (tag.startsWith(REST)) s.owner.removeTag(tag);
            if (s.restUntil > 0) s.owner.addTag(REST + s.restUntil);
        }
    }
    public static void recover(Player p) {
        if (!p.entityTags().contains(OWN_FLIGHT)) return;
        p.removeTag(OWN_FLIGHT);
        if (!p.getAbilities().instabuild && !p.isSpectator()) {
            p.getAbilities().flying = false;
            p.getAbilities().mayfly = false;
            p.onUpdateAbilities();
        }
    }
    public static boolean climb(Player p) {
        return form(p) == WildForm.SPIDER && p.horizontalCollision && !p.isSpectator() && !p.isPassenger();
    }
    public static void travel(Player p) {
        if (form(p) == WildForm.PARROT && !p.getAbilities().flying && !p.isInWater() && !p.onGround()
            && p.getDeltaMovement().y < -.27 && !Shackles.rooted(p))
            p.setDeltaMovement(p.getDeltaMovement().x, -.27, p.getDeltaMovement().z);
    }
    public static boolean swim(Player p, Vec3 input) {
        if (form(p) != WildForm.DOLPHIN || !p.isInWater() || p.isPassenger() || Shackles.rooted(p)) return false;
        p.moveRelative(.07f, input);
        p.move(MoverType.SELF, p.getDeltaMovement());
        p.setDeltaMovement(p.getDeltaMovement().scale(.88));
        return true;
    }
    public static float damage(Player p, DamageSource source, float amount) {
        if (Phoenix.bypass(source) || WaterRules.suppressed(p)) return amount;
        WildForm f = form(p);
        if (f == WildForm.PARROT && source.is(DamageTypeTags.IS_FALL)) return 0;
        if (f == WildForm.TURTLE && (flags(p) & ACTING) != 0) return amount * .2f;
        return f == WildForm.BEAR ? amount * .76f : amount;
    }
    private static void impulse(Player p, Vec3 velocity) {
        p.setDeltaMovement(velocity);
        if (p instanceof ServerPlayer sp && sp.connection != null)
            sp.connection.send(new ClientboundSetEntityMotionPacket(p));
    }
    public static void attack(Player p) {
        if (!usable(p) || WaterRules.suppressed(p)) return;
        WildForm f = form(p);
        if (f == null || f == WildForm.DOLPHIN && !p.isInWater() || f == WildForm.PARROT && p.onGround()) return;
        State s = state(p);
        if (now(p) < s.actionReady) return;
        s.actionReady = now(p) + (f == WildForm.TURTLE ? 120 : 32);
        s.actionEnds = now(p) + (f == WildForm.TURTLE ? 45 : 12);
        int tier = tier(p);
        Vec3 look = p.getLookAngle();
        switch (f) {
            case WOLF -> { impulse(p, look.horizontal().normalize().scale(.65 + tier * .12).add(0, .13, 0)); strike(s, 4, 5 + tier * 2, false); }
            case BEAR -> strike(s, 3, 8 + tier * 2, true);
            case SPIDER -> strike(s, 10, 2 + tier, false);
            case PARROT -> { impulse(p, look.horizontal().normalize().scale(.75).add(0, -.54, 0)); strike(s, 5, 4 + tier * 2, false); }
            case DOLPHIN -> impulse(p, look.scale(.9 + tier * .13));
            case TURTLE -> p.setDeltaMovement(Vec3.ZERO);
        }
        updateFlags(s);
        sound(p, f, true);
        Mastery.set(p, "cb_wild_uses_", Mastery.get(p, "cb_wild_uses_") + 1);
    }
    private static void strike(State s, double range, float damage, boolean sweep) {
        Player p = s.owner;
        Vec3 origin = p.getEyePosition(), direction = p.getLookAngle(), end = origin.add(direction.scale(range));
        var wall = s.level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        LivingEntity first = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (var target : s.level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, end).inflate(sweep ? 2 : .6))) {
            if (target == p || !target.isAlive() || target.isSpectator() || p.isAlliedTo(target)
                || !(target instanceof Enemy || target instanceof Player) || !p.hasLineOfSight(target)) continue;
            var center = target.getBoundingBox().getCenter();
            if (sweep) {
                var delta = center.subtract(origin);
                if (delta.lengthSqr() <= range * range && delta.normalize().dot(direction) > .36)
                    ZoanPowers.poweredHit(p, target, "wild", p.damageSources().playerAttack(p), damage);
                continue;
            }
            var contact = target.getBoundingBox().inflate(.4).clip(origin, end);
            if (contact.isPresent() && contact.get().distanceToSqr(origin) < nearest) {
                nearest = contact.get().distanceToSqr(origin);
                first = target;
            }
        }
        boolean web = form(p) == WildForm.SPIDER;
        if (first != null && ZoanPowers.poweredHit(p, first, "wild", p.damageSources().playerAttack(p), damage) && web)
            first.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 55 + tier(p) * 10, 1));
        if (web) {
            double length = first == null ? origin.distanceTo(end) : Math.sqrt(nearest);
            for (double step = .4; step < length; step += .55) {
                Vec3 at = origin.add(direction.scale(step));
                s.level.sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            }
        }
    }
    private static void sound(Player p, WildForm f, boolean action) {
        SoundEvent sound = switch (f) {
            case WOLF -> {
                var sounds = SoundEvents.WOLF_SOUNDS.get(net.minecraft.world.entity.animal.wolf.WolfSoundVariants.SoundSet.CLASSIC).adultSounds();
                yield (action ? sounds.growlSound() : sounds.ambientSound()).value();
            }
            case BEAR -> action ? SoundEvents.POLAR_BEAR_WARNING : SoundEvents.POLAR_BEAR_AMBIENT;
            case SPIDER -> SoundEvents.SPIDER_AMBIENT;
            case PARROT -> SoundEvents.PARROT_AMBIENT;
            case DOLPHIN -> SoundEvents.DOLPHIN_AMBIENT_WATER;
            case TURTLE -> SoundEvents.TURTLE_AMBIENT_LAND;
        };
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), sound, SoundSource.PLAYERS, .7f, 1);
    }
    private static void updateFlags(State s) {
        Player p = s.owner;
        WildForm f = form(p);
        if (f == null) return;
        boolean moved = s.lastPosition.distanceToSqr(p.position()) > .0003 || p.getDeltaMovement().lengthSqr() > .001;
        s.lastPosition = p.position();
        int flag = f.code();
        if (!p.onGround() && !p.isInWater()) flag |= AIRBORNE;
        if (climb(p)) flag |= CLIMBING;
        if (f.aquatic && p.isInWater()) flag |= IN_WATER | (moved ? SWIMMING : 0);
        if (now(p) < s.actionEnds) flag |= ACTING;
        ((WildFormData)p).creeperborn$wildFlags(flag);
    }
    public static void tick(MinecraftServer server) {
        for (Player p : server.getPlayerList().getPlayers()) tickPlayer(p);
    }
    static int flightRemaining(Player p) {
        State s = states.get(p.getUUID());
        return s == null ? 0 : s.fuel;
    }
    static void tickPlayer(Player p) {
        State s = states.get(p.getUUID());
        if (s == null) return;
        if (s.owner != p || s.level != p.level() || !p.isAlive() || p.isSpectator()
            || !unlocked(p) || Dark.suppressed(p) || WaterRules.suppressed(p) && form(p) != null || p.isPassenger()) {
            forget(s.owner);
            return;
        }
        if (!selected(p) || now(p) > s.heartbeat) s.held = -1;
        if (form(p) != null) {
            if (now(p) % 20 == 0) s.provoked.values().removeIf(until -> until <= now(p));
            flight(s);
            updateFlags(s);
        }
        if (selected(p) && now(p) % 20 == 0)
            Mastery.set(p, "cb_wild_time_", Mastery.get(p, "cb_wild_time_") + 1);
    }
    public static void forget(Player p) {
        State s = states.remove(p.getUUID());
        if (s != null) { saveFlight(s); form(s, null); }
        else recover(p);
    }
    public static void clear() {
        for (State s : java.util.List.copyOf(states.values())) forget(s.owner);
    }
    public static String status(Player p) {
        WildForm f = form(p);
        return "Wild-Wild T" + tier(p) + (f == null ? "" : " • " + f.title)
            + " | Z Wolf / hold Polar Bear | X Spider / hold Parrot | C Dolphin / hold Turtle"
            + "\nRepeat a form to turn human. Left-click uses its specialty. Mobs stay peaceful until hit.";
    }
}
