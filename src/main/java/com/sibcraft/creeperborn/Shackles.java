package com.sibcraft.creeperborn;

import java.util.*;
import com.mojang.math.Transformation;
import com.sibcraft.creeperborn.mixin.PunchDisplayAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class Shackles {
    private static final double ANCHOR_DEPTH = 48;
    private static final double[] SPIKE_JOINS = {0, .22, .64, 1};
    private static final float[] SPIKE_WIDTHS = {1.12f, .82f, .51f};
    private static final String ANCHOR_TAG = "cb_shackle_anchor";
    private record Binding(Player caster, LivingEntity target, ServerLevel level, long starts, long expires,
                           List<Display.BlockDisplay> slabs, List<Display.BlockDisplay> spike) {
        void discard() {
            slabs.forEach(Entity::discard);
            spike.forEach(Entity::discard);
        }
    }
    private static final Map<UUID, Binding> bindings = new HashMap<>();

    private Shackles() {}

    private static boolean valid(Binding b) {
        return Abilities.canTarget(b.caster(), b.target()) && !b.target().isRemoved() && b.caster().isAlive() && !b.caster().isRemoved()
            && b.target().level() == b.level() && b.caster().level() == b.level() && b.level().getGameTime() < b.expires();
    }

    public static boolean rooted(LivingEntity target) {
        return bound(target) || HarmonyMoves.rooted(target) || Dark.rooted(target) || Op.rooted(target) || Gravity.rooted(target);
    }

    public static boolean blocksMovement(LivingEntity target) {
        return rooted(target) || BrushSigils.rooted(target);
    }

    public static boolean bound(LivingEntity target) {
        Binding b = bindings.get(target.getUUID());
        return b != null && b.target() == target && valid(b);
    }

    public static long remaining(LivingEntity target) {
        Binding b = bindings.get(target.getUUID());
        return b == null || b.target() != target || !valid(b) ? 0 : b.expires() - b.level().getGameTime();
    }

    private static double anchorFloor(LivingEntity target) {
        var hit = TerrainSurface.below(target.level(), target, target.position().add(0, .16, 0), ANCHOR_DEPTH);
        return hit == null ? Double.NaN : hit.getLocation().y;
    }

    public static void bind(Player caster, LivingEntity target, int ticks) {
        if (!Abilities.canTarget(caster, target)
                || !(caster.level() instanceof ServerLevel level) || target.level() != level) return;
        double floor = anchorFloor(target);
        if (Double.isNaN(floor)) return;

        Binding old = bindings.remove(target.getUUID());
        if (old != null) old.discard();
        List<Display.BlockDisplay> slabs = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            var slab = Rocks.visual(level, target.position(), .85f);
            slab.setBlockState(Blocks.STONE_SLAB.defaultBlockState());
            slabs.add(slab);
        }
        long now = level.getGameTime();
        var binding = new Binding(caster, target, level, now, now + ticks, slabs, new ArrayList<>());
        bindings.put(target.getUUID(), binding);
        pin(target);
        position(binding, floor);
        if (target instanceof Enemy) Mastery.credit(caster, Element.EARTH);
    }

    private static void pin(LivingEntity target) {
        target.setDeltaMovement(0, 0, 0);
        if (target instanceof Mob mob) mob.getNavigation().stop();
    }

    private static void position(Binding b, double floor) {
        var target = b.target();
        double progress = Rocks.ease((b.level().getGameTime() - b.starts() + 1) / (double)Rocks.RISE_TICKS);
        double radius = Math.max(.48, target.getBbWidth() / 2 + .16) + (1 - progress) * .42;
        boolean airborne = target.getY() - floor > .9;
        double cuffHeight = floor - .15 + (target.getY() + .42 - floor + .15) * progress;

        for (int i = 0; i < 4; i++) {
            double angle = i * Math.PI / 2;
            double x = target.getX() + Math.cos(angle) * radius;
            double z = target.getZ() + Math.sin(angle) * radius;
            double ground = floor;
            if (!airborne) {
                var surface = TerrainSurface.below(b.level(), target, new Vec3(x, target.getY() + .4, z), 4);
                ground = surface == null ? target.getY() : surface.getLocation().y;
            }
            if (b.level().getGameTime() == b.starts() && (!airborne || i == 0)) {
                Rocks.dust(b.level(), airborne ? new Vec3(target.getX(), floor, target.getZ()) : new Vec3(x, ground, z), 7);
            }
            double y = airborne ? cuffHeight : ground - .28 + (target.getY() + .42 - ground + .28) * progress;
            b.slabs().get(i).snapTo(x, y, z);
        }

        if (airborne) {
            growSpike(b, floor, Math.max(floor, cuffHeight) + .12);
        } else if (!b.spike().isEmpty()) {
            b.spike().forEach(Entity::discard);
            b.spike().clear();
        }
    }

    private static void growSpike(Binding binding, double floor, double top) {
        var target = binding.target();
        if (binding.spike().isEmpty()) {
            for (int i = 0; i < 3; i++) {
                var rock = Rocks.visual(binding.level(), target.position(), 1);
                rock.addTag(ANCHOR_TAG);
                ((PunchDisplayAccessor)rock).creeperborn$height((float)ANCHOR_DEPTH);
                rock.setBlockState(i == 0 ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.STONE.defaultBlockState());
                binding.spike().add(rock);
            }
        }
        double height = Math.max(.09, top - floor);
        for (int i = 0; i < 3; i++) {
            var rock = binding.spike().get(i);
            float width = SPIKE_WIDTHS[i];
            float length = (float)(height * (SPIKE_JOINS[i + 1] - SPIKE_JOINS[i]) + .035);
            rock.snapTo(target.getX(), floor + height * SPIKE_JOINS[i] - .02, target.getZ());
            rock.setTransformation(new Transformation(new Vector3f(-width / 2, 0, -width / 2),
                new Quaternionf(), new Vector3f(width, length, width), new Quaternionf()));
        }
    }

    public static void tick() {
        Iterator<Binding> bindingsIterator = bindings.values().iterator();
        while (bindingsIterator.hasNext()) {
            Binding binding = bindingsIterator.next();
            double floor = valid(binding) ? anchorFloor(binding.target()) : Double.NaN;
            if (Double.isNaN(floor)) {
                binding.discard();
                bindingsIterator.remove();
                continue;
            }
            pin(binding.target());
            position(binding, floor);
        }
    }

    public static void forget(Player player) {
        bindings.values().removeIf(binding -> {
            if (binding.caster() != player && binding.target() != player) return false;
            binding.discard();
            return true;
        });
    }

    public static void clear() {
        bindings.values().forEach(Binding::discard);
        bindings.clear();
    }
}
