package com.sibcraft.creeperborn;

import java.util.*;
import com.mojang.math.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class Rocks {
    static final int RISE_TICKS = 8;
    private static final float PANEL_HEIGHT = .92f;
    private static final class Boulder {
        Display.BlockDisplay visual; Player caster; Vec3 position, velocity, raisedPosition; float damage; int rise; int life = 25; double remaining=30;
        Boulder(Display.BlockDisplay visual, Player caster, Vec3 position, Vec3 velocity, float damage) {
            this.visual = visual; this.caster = caster; this.position = position; this.velocity = velocity; this.damage = damage;
        }
    }
    private record Guard(Player caster, long starts, long expires, List<Display.BlockDisplay> visuals,
                         net.minecraft.world.level.block.state.BlockState material) {}
    private final List<Boulder> boulders = new ArrayList<>();
    private final Map<UUID, Guard> guards = new HashMap<>();
    public int activeBoulders() { return boulders.size(); }
    public long guardTicks(Player p) {
        Guard guard = guards.get(p.getUUID());
        return guard == null ? 0 : Math.max(0, guard.expires() - p.level().getGameTime());
    }
    public boolean guarded(Player p) { return guards.containsKey(p.getUUID()); }
    public void forget(Player p){for(Boulder b:List.copyOf(boulders))if(b.caster==p){b.visual.discard();boulders.remove(b);}Guard g=guards.remove(p.getUUID());if(g!=null)g.visuals().forEach(Entity::discard);}
    public void clear() {
        boulders.forEach(b -> b.visual.discard()); boulders.clear();
        guards.values().forEach(g -> g.visuals().forEach(v -> v.discard())); guards.clear();
    }
    static Display.BlockDisplay visual(ServerLevel level, Vec3 position, float size) {
        Display.BlockDisplay display = EntityTypes.BLOCK_DISPLAY.create(level, EntitySpawnReason.EVENT);
        if (display == null) throw new IllegalStateException("Block display unavailable");
        display.addTag("cb_temporary_rock");
        display.setBlockState(Blocks.STONE.defaultBlockState());
        display.setTransformation(new Transformation(new Vector3f(-size / 2, -size / 2, -size / 2),
            new Quaternionf(), new Vector3f(size, size, size), new Quaternionf()));
        var interpolation = (com.sibcraft.creeperborn.mixin.PunchDisplayAccessor) display;
        interpolation.creeperborn$positionDuration(1);
        interpolation.creeperborn$width(4);
        interpolation.creeperborn$height(4);
        display.snapTo(position.x, position.y, position.z);
        level.addFreshEntity(display); return display;
    }
    static double ground(ServerLevel level, Entity caster, double x, double z, double feet) {
        if (!level.hasChunkAt(BlockPos.containing(x, feet, z))) return Double.NaN;
        var surface = level.clip(new ClipContext(new Vec3(x, feet + 1.01, z), new Vec3(x, feet - 16, z),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return surface.getType() == HitResult.Type.BLOCK ? surface.getLocation().y : Double.NaN;
    }

    static double ease(double progress) {
        double t = Math.max(0, Math.min(1, progress));
        return t * t * (3 - 2 * t);
    }

    static void dust(ServerLevel level, Vec3 surface, int count) {
        var material = level.getBlockState(BlockPos.containing(surface.subtract(0, .08, 0)));
        if (material.isAir()) material = Blocks.STONE.defaultBlockState();
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, material),
            surface.x, surface.y + .1, surface.z, count, .35, .12, .35, .08);
    }

    public void throwBoulder(Player p, double power) {
        ServerLevel level = (ServerLevel) p.level();
        Vec3 direction = p.getLookAngle();
        Vec3 origin = p.getEyePosition().add(direction.scale(1.2));
        double floor = ground(level, p, origin.x, origin.z, p.getY());
        float size = (float) (1 + .5 * power);
        double surface = Double.isNaN(floor) ? p.getY() : floor;
        Vec3 start = new Vec3(origin.x, Math.min(surface - size * .35, origin.y - .6), origin.z);
        Boulder boulder = new Boulder(visual(level, start, size), p, start, direction.scale(1.2), (float) (8 * power));
        boulder.raisedPosition = origin;
        if (Mastery.harmony(p)) { boulder.life = 42; boulder.remaining = 48.8; }
        boulders.add(boulder);
        if (!Double.isNaN(floor)) dust(level, new Vec3(origin.x, floor, origin.z), 14);
    }

    public void guard(Player p, int duration) {
        Guard previous = guards.remove(p.getUUID());
        if (previous != null) previous.visuals().forEach(Entity::discard);
        ServerLevel level = (ServerLevel) p.level();
        var material = (Mastery.harmony(p) ? Blocks.STONE_BRICKS : Blocks.MUD_BRICKS).defaultBlockState();
        List<Display.BlockDisplay> panels = new ArrayList<>();
        for (int i = 0; i < 6; i++) panels.add(visual(level, p.position(), 1));
        long now = level.getGameTime();
        Guard guard = new Guard(p, now, now + duration, panels, material);
        guards.put(p.getUUID(), guard);
        positionGuard(guard, true);
    }
    public boolean blocks(LivingEntity entity, DamageSource source) {
        Guard guard = guards.get(entity.getUUID());
        if (guard == null || !entity.isAlive() || entity.level() != guard.caster().level()
                || entity.level().getGameTime() >= guard.expires()) return false;
        Vec3 sourcePosition = source.getSourcePosition();
        if (sourcePosition == null || (source.getDirectEntity() == null && source.getEntity() == null)) return false;
        Vec3 toSource = sourcePosition.subtract(entity.position());
        Vec3 horizontal = new Vec3(toSource.x, 0, toSource.z).normalize();
        Vec3 look = entity.getLookAngle(); Vec3 facing = new Vec3(look.x, 0, look.z).normalize();
        boolean front = horizontal.dot(facing) >= .5; // Only the forward 120-degree arc.
        if (front) Mastery.credit(guard.caster(), Element.EARTH);
        return front;
    }
    private void positionGuard(Guard guard, boolean erupt) {
        Player caster = guard.caster();
        ServerLevel level = (ServerLevel) caster.level();
        double yaw = Math.toRadians(caster.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 side = new Vec3(forward.z, 0, -forward.x);
        Vec3 center = caster.position().add(forward.scale(1.5));
        double progress = ease((level.getGameTime() - guard.starts() + 1) / (double) RISE_TICKS);
        double sink = (1 - progress) * PANEL_HEIGHT * 1.65;
        Quaternionf rotation = new Quaternionf().rotationY((float) -yaw);
        Vector3f offset = rotation.transform(new Vector3f(-.46f, 0, -.32f));
        for (int column = 0; column < 3; column++) {
            Vec3 foot = center.add(side.scale((column - 1) * .92));
            double floor = ground(level, caster, foot.x, foot.z, caster.getY());
            boolean supported = !Double.isNaN(floor);
            if (supported && erupt) dust(level, new Vec3(foot.x, floor, foot.z), 8);
            for (int row = 0; row < 2; row++) {
                var panel = guard.visuals().get(column * 2 + row);
                var material = supported ? guard.material() : Blocks.AIR.defaultBlockState();
                if (panel.getBlockState() != material) panel.setBlockState(material);
                panel.setTransformation(new Transformation(offset, rotation, new Vector3f(.92f, PANEL_HEIGHT, .64f), new Quaternionf()));
                Vec3 at = new Vec3(foot.x, supported ? floor + row * PANEL_HEIGHT - sink : caster.getY(), foot.z);
                panel.snapTo(at.x, at.y, at.z);
            }
        }
    }
    public void tick() {
        Iterator<Guard> guardsIterator = guards.values().iterator();
        while (guardsIterator.hasNext()) {
            Guard g = guardsIterator.next();
            if (!g.caster().isAlive() || g.caster().isRemoved() || g.caster().isSpectator()
                    || g.visuals().get(0).level() != g.caster().level() || g.caster().level().getGameTime() >= g.expires()) {
                g.visuals().forEach(v -> v.discard()); guardsIterator.remove();
            } else positionGuard(g, false);
        }
        Iterator<Boulder> iterator = boulders.iterator();
        while (iterator.hasNext()) {
            Boulder b = iterator.next(); ServerLevel level = (ServerLevel)b.visual.level();
            if (b.visual.isRemoved() || !b.caster.isAlive() || b.caster.isRemoved()
                    || b.caster.isSpectator() || b.caster.level() != level) {
                b.visual.discard(); iterator.remove(); continue;
            }
            if (b.rise < RISE_TICKS) {
                Vec3 at = b.position.lerp(b.raisedPosition, ease(++b.rise / (double) RISE_TICKS));
                b.visual.snapTo(at.x, at.y, at.z);
                if (b.rise == RISE_TICKS) b.position = b.raisedPosition;
                continue;
            }
            Vec3 step=b.velocity.scale(Math.min(1,b.remaining/b.velocity.length()));
            Vec3 next = b.position.add(step);
            int x = (int)Math.floor(next.x), z = (int)Math.floor(next.z);
            if (--b.life < 0 || b.remaining<=.0001 || !b.caster.isAlive() || b.caster.level() != level
                    || !level.hasChunksAt(x - 1, z - 1, x + 1, z + 1)) { b.visual.discard(); iterator.remove(); continue; }
            var wall = level.clip(new ClipContext(b.position, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, b.caster));
            Vec3 end = wall.getType() == HitResult.Type.MISS ? next : wall.getLocation();
            LivingEntity victim = null; double closest = b.position.distanceTo(end);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(b.position, end).inflate(.8))) {
                if (Azure.ownedProxy(target,b.caster) || !(target instanceof Enemy) || !target.isAlive() || !b.caster.hasLineOfSight(target)) continue;
                var hit = target.getBoundingBox().inflate(.65).clip(b.position, end);
                if (hit.isPresent() && b.position.distanceTo(hit.get()) <= closest) {
                    closest = b.position.distanceTo(hit.get()); victim = target;
                }
            }
            boolean volumeBlocked = !level.noCollision(b.visual,
                new AABB(next.x - .6, next.y - .6, next.z - .6, next.x + .6, next.y + .6, next.z + .6));
            if (victim != null || wall.getType() != HitResult.Type.MISS || volumeBlocked) {
                if (victim != null) Abilities.strike(level, b.caster, victim, Element.EARTH, b.damage, .4);
                Abilities.particles(level, Element.EARTH, end, 16); b.visual.discard(); iterator.remove();
            } else { b.remaining-=step.length(); b.position = next; b.visual.snapTo(next.x, next.y, next.z); }
        }
    }
}
