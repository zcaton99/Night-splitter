package com.sibcraft.creeperborn;

import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;

public final class WaterRules {
    private static UUID clientPlayer;
    private static int clientFlags;
    private static final Map<UUID,Integer> sent=new HashMap<>();
    private WaterRules(){}
    public static void clientState(UUID id,int flags){clientPlayer=id;clientFlags=flags&31;}
    public static void clearClient(){clientPlayer=null;clientFlags=0;}
    public static int flags(Player p){
        if(!(p.level() instanceof ServerLevel))return p.getUUID().equals(clientPlayer)?clientFlags:0;
        return ((BrushPowers.unlocked(p)||WildPowers.unlocked(p)||GasPowers.unlocked(p)||TimePowers.unlocked(p)||ZoanPowers.owns(p)||CelestialPowers.unlocked(p,"flame")||CelestialPowers.unlocked(p,"buddha")||CelestialPowers.unlocked(p,"glint")||CelestialPowers.unlocked(p,"straw")||NaturePowers.unlocked(p,"tree")||NaturePowers.unlocked(p,"petal")||Azure.unlocked(p)||Rubber.unlocked(p)||DoorFruit.unlocked(p)||Phoenix.unlocked(p)||Lightning.unlocked(p)||Dark.unlocked(p)||Op.unlocked(p)||Gravity.unlocked(p)||StringFruit.unlocked(p)||Paw.unlocked(p)||Tremor.unlocked(p)||PairPowers.unlocked(p,"love")||PairPowers.unlocked(p,"sand")||ClimatePowers.unlocked(p,"ice")||ClimatePowers.unlocked(p,"magma"))?1:0)|(Mastery.harmony(p)?2:0)|(DoorSpace.active(p)?4:0)|(ZoanPowers.aquatic(p)||WildPowers.aquatic(p)?8:0)|(BrushPowers.scuba(p)?16:0);
    }
    public static boolean fruitOwner(Player p){return (flags(p)&1)!=0;}
    public static boolean mastered(Player p){return (flags(p)&2)!=0;}
    public static boolean aquatic(Player p){return (flags(p)&8)!=0;}
    public static boolean scuba(Player p){return (flags(p)&16)!=0;}
    public static boolean protectedWater(Player p){return mastered(p)||aquatic(p)||scuba(p);}
    public static boolean vulnerable(Player p){return fruitOwner(p)&&!protectedWater(p)&&p.isAlive()&&!p.isSpectator();}
    /** Eye below actual source/flowing-water surface. Rain and ankle-deep water do not qualify. */
    public static boolean submerged(Player p){
        Vec3 eye=p.getEyePosition();BlockPos pos=BlockPos.containing(eye);
        var fluid=p.level().getFluidState(pos);
        return fluid.is(FluidTags.WATER)&&eye.y<pos.getY()+fluid.getHeight(p.level(),pos);
    }
    public static boolean immersed(Player p){
        if(submerged(p))return true;
        // Check the body as well as the eyes: large Fox heads can remain above deep water.
        BlockPos pos=p.blockPosition();var fluid=p.level().getFluidState(pos);
        return fluid.is(FluidTags.WATER)&&p.getY()<pos.getY()+fluid.getHeight(p.level(),pos)-.35;
    }
    public static boolean suppressed(Player p){return vulnerable(p)&&immersed(p);}
    public static Vec3 sinkingVelocity(Vec3 motion){return new Vec3(motion.x*.8,Math.max(-.18,Math.min(-.08,motion.y-.025)),motion.z*.8);}
    /** Run in both normal client prediction and server travel; collision remains vanilla. */
    public static void travel(Player p,Vec3 input){
        p.setSwimming(false);p.setSprinting(false);
        p.moveRelative(.008f,new Vec3(input.x,0,input.z));
        p.setDeltaMovement(sinkingVelocity(p.getDeltaMovement()));
        p.move(MoverType.SELF,p.getDeltaMovement());
    }
    public static void forget(Player p){sent.remove(p.getUUID());}
    public static void clear(){sent.clear();clearClient();}
    public static void tick(MinecraftServer server){
        for(ServerPlayer p:server.getPlayerList().getPlayers()){
            int flags=flags(p);
            if(!Objects.equals(sent.get(p.getUUID()),flags)&&ServerPlayNetworking.canSend(p,WaterStatePayload.TYPE)){
                ServerPlayNetworking.send(p,new WaterStatePayload(flags));sent.put(p.getUUID(),flags);
            }
            apply(p);
        }
    }
    public static void apply(Player p){
        if(!p.isAlive()||p.isSpectator())return;
        if(Mastery.harmony(p)){p.clearFire();p.setTicksFrozen(0);}
        if(protectedWater(p)){p.setAirSupply(p.getMaxAirSupply());return;}
        if(!suppressed(p))return;
        if(WildPowers.form(p)!=null)WildPowers.forget(p);
        BrushPowers.forget(p);GasPowers.forget(p);TimePowers.forget(p);ZoanPowers.forget(p);CelestialPowers.forget(p);NaturePowers.forget(p);Azure.stopOwned(p);Rubber.suspendInWater(p);Phoenix.end(p);Phoenix.cancelInput(p);Lightning.end(p);Lightning.cancelInput(p);Dark.endMantle(p);Dark.cancelInput(p);Op.endRoom(p);Gravity.forget(p);StringFruit.forget(p);Paw.forget(p);Tremor.forget(p);PairPowers.stopOwned(p);ClimatePowers.stopOwned(p);
        p.setSwimming(false);p.setSprinting(false);
        p.setDeltaMovement(sinkingVelocity(p.getDeltaMovement()));
        if(p instanceof ServerPlayer sp)sp.connection.send(new ClientboundSetEntityMotionPacket(p));
    }
}


