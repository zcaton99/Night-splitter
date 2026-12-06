package com.sibcraft.creeperborn;

import java.util.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket.RandomizationType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;

public final class Vortices {
    private static final class Swirl {
        Player owner; ServerLevel level; Vec3 center; double radius,power; boolean mastered; int ticks;
        Set<UUID> hit=new HashSet<>();
    }
    private final List<Swirl> active=new ArrayList<>();
    public int activeCount(){return active.size();}
    public void forget(Player p){active.removeIf(s->s.owner==p);}
    public void clear(){active.clear();}
    public void start(Player owner,double power){
        if(!(owner.level() instanceof ServerLevel level))return;
        active.removeIf(s->s.owner.getUUID().equals(owner.getUUID()));
        Swirl s=new Swirl();s.owner=owner;s.level=level;s.center=owner.position();
        s.mastered=Mastery.harmony(owner);s.radius=s.mastered?12:10;s.power=power;active.add(s);
    }
    public void tick(){
        Iterator<Swirl> it=active.iterator();
        while(it.hasNext()){
            Swirl s=it.next();
            if(!s.owner.isAlive()||s.owner.isRemoved()||s.owner.isSpectator()||s.owner.level()!=s.level||WaterRules.suppressed(s.owner)){
                it.remove();continue;
            }
            boolean finish=++s.ticks>=100;
            for(LivingEntity target:s.level.getEntitiesOfClass(LivingEntity.class,new AABB(s.center,s.center).inflate(s.radius))){
                if(Azure.ownedProxy(target,s.owner)||!(target instanceof Enemy)||!target.isAlive()||target.position().distanceToSqr(s.center)>s.radius*s.radius)continue;
                Vec3 sight=s.center.add(0,1,0),end=target.position().add(0,target.getBbHeight()/2,0);
                if(s.level.clip(new ClipContext(sight,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,s.owner)).getType()!=HitResult.Type.MISS)continue;
                Vec3 delta=target.position().subtract(s.center);
                double distance=Math.sqrt(delta.x*delta.x+delta.z*delta.z);
                Vec3 outward=distance<.01?new Vec3(1,0,0):new Vec3(delta.x/distance,0,delta.z/distance);
                if(s.hit.add(target.getUUID()))Abilities.strike(s.level,s.owner,target,Element.AIR,(float)(2*s.power),0);
                if(!target.isAlive())continue;
                if(finish){
                    double force=(s.mastered?1.5:1.1)*s.power;
                    target.setDeltaMovement(outward.x*force,(s.mastered?1.1:.8)*s.power,outward.z*force);
                }else{
                    double inward=Math.min(.55,distance*.12)*s.power;
                    double tangent=.28*s.power;
                    target.setDeltaMovement(-outward.x*inward-outward.z*tangent,
                        Math.max(-.15,Math.min(.12,target.getDeltaMovement().y)),
                        -outward.z*inward+outward.x*tangent);
                }
            }
            if (s.ticks % 2 == 0) drawFunnel(s);
            if (finish) {
                s.level.sendParticles(ParticleTypes.CLOUD, s.center.x, s.center.y + .6, s.center.z,
                    26, s.radius * .38, .35, s.radius * .38, .13);
            }
            if(finish)it.remove();
        }
    }
    private static void drawFunnel(Swirl swirl) {
        double height = swirl.radius * .83;
        double phase = swirl.ticks * .32;
        for (int ribbon = 0; ribbon < 2; ribbon++) {
            for (int point = 0; point < 14; point++) {
                double rise = (point + (swirl.ticks % 14) / 14.0) / 14;
                double angle = phase - rise * Math.PI * 4.6 + ribbon * Math.PI;
                double radius = swirl.radius * (.11 + .62 * Math.pow(rise, 1.25));
                double drift = Math.sin(swirl.ticks * .08 + rise * 2) * rise * .8;
                Vec3 at = swirl.center.add(Math.cos(angle) * radius + drift,
                    .4 + rise * height, Math.sin(angle) * radius);
                Vec3 air = new Vec3(-Math.sin(angle) * .15, .09, Math.cos(angle) * .15);
                // Keep a sparse funnel legible on Minimal while letting the optional wisps respect particle settings.
                boolean outline = point % 4 == 0;
                swirl.level.sendParticles(ParticleTypes.CLOUD, outline, outline, at.x, at.y, at.z,
                    0, air.x, air.y, air.z, 1, RandomizationType.DEFAULT);
            }
        }
    }
}
