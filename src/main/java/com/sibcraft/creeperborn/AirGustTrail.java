package com.sibcraft.creeperborn;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** A rolling head and two thinning ribbons along the already resolved Air Gust path. */
final class AirGustTrail {
    private record Gust(Player caster, ServerLevel level, Vec3 start, Vec3 forward, Vec3 side,
                        Vec3 up, double distance, long starts, int travel) {}
    private final List<Gust> gusts = new ArrayList<>();

    void start(Player caster, Vec3 start, Vec3 end) {
        Vec3 path = end.subtract(start);
        double distance = path.length();
        if (distance < .05) return;
        Vec3 forward = path.scale(1 / distance);
        Vec3 side = forward.cross(new Vec3(0, 1, 0)).normalize();
        if (side.lengthSqr() < .1) side = new Vec3(1, 0, 0);
        ServerLevel level = (ServerLevel) caster.level();
        int travel = Math.clamp((int) Math.ceil(distance / 3.5), 4, 14);
        gusts.add(new Gust(caster, level, start, forward, side, side.cross(forward),
            distance, level.getGameTime(), travel));
    }

    void tick() {
        Iterator<Gust> iterator = gusts.iterator();
        while (iterator.hasNext()) {
            Gust gust = iterator.next();
            long age = gust.level().getGameTime() - gust.starts() + 1;
            if (age > gust.travel() + 4 || !gust.caster().isAlive() || gust.caster().isRemoved()
                || gust.caster().level() != gust.level()) {
                iterator.remove();
                continue;
            }
            double head = gust.distance() * Math.min(1, age / (double) gust.travel());
            if (age <= gust.travel()) {
                Vec3 at = gust.start().add(gust.forward().scale(head));
                gust.level().sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 3, .16, .13, .16, .018);
            }
            for (int i = 0; i < 3; i++) {
                double along = head - (i + Math.max(0, age - gust.travel())) * Math.min(1.55, gust.distance() / 5);
                if (along < 0) continue;
                Vec3 center = gust.start().add(gust.forward().scale(along));
                double phase = along * 1.1 - age * .68;
                double width = .27 + i * .14;
                Vec3 curl = gust.side().scale(Math.cos(phase) * width).add(gust.up().scale(Math.sin(phase) * width));
                for (int sign : new int[]{-1, 1}) {
                    Vec3 at = center.add(curl.scale(sign));
                    gust.level().sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 1, 0, 0, 0, 0);
                }
            }
        }
    }

    void forget(Player player) { gusts.removeIf(gust -> gust.caster() == player); }
    void clear() { gusts.clear(); }
}
