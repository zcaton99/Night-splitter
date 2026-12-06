package com.sibcraft.creeperborn;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

/** Quakes never edit blocks, fluids or explosions. All geometry is temporary display data. */
public final class Tremor {
    private static final int PUNCH_LIMIT = 9;
    private static final int PUNCH_SPACING = 6;
    private static final int PUNCH_REST = 30;
    private static final int WAVE_SECTIONS = 7;
    private static final int WAVE_LAYERS = 3;

    private static final class State {Player owner;ServerLevel level;int held=-1;long press,heartbeat,recent=-1000;Vec3 last;Display.BlockDisplay charge,chargeOther,chargeCircle;}
    private static final class Pulse {Player owner;ServerLevel level;Vec3 from,to,normal;int age,duration,kind;double width,height;float damage;Set<UUID> hit=new HashSet<>();Display.BlockDisplay visual;Display.BlockDisplay[][] sections;}
    private static final class Slam {Player owner;ServerLevel level;int age;long ends;}
    private static final class Carry {Player owner;LivingEntity target;ServerLevel level;Vec3 center;long ends,arrived=-1;}
    private record Ground(Display.BlockDisplay display,Vec3 base,long starts,int duration,float size,float lift){}
    private static final Map<UUID,Carry> carries=new HashMap<>();
    private static final List<Ground> groundPieces=new ArrayList<>();
    private static final class Radial {Player owner;ServerLevel level;Vec3 center;long starts;double radius;int ring;boolean terrain;}
    private static final List<Radial> radials=new ArrayList<>();
    private record Visual(Display.BlockDisplay display,long expires){}
    private static final Map<UUID,State> states=new HashMap<>();
    private static final Map<UUID,Visual> visuals=new HashMap<>();
    private static final Map<UUID,UUID> visualOwners=new HashMap<>();
    private static final List<Pulse> pulses=new ArrayList<>();
    private static final Map<UUID,Slam> slams=new HashMap<>();
    private static final Map<UUID,Long> landing=new HashMap<>();
    private static final Set<UUID> moving=new HashSet<>();
    private static State state(Player p){State s=states.computeIfAbsent(p.getUUID(),id->new State());s.owner=p;if(s.level==null)s.level=(ServerLevel)p.level();return s;}
    private static long now(Entity e){return e.level().getGameTime();}
    public static boolean unlocked(Player p){return p.entityTags().contains("cb_fruit_tremor")&&p.getUUID().equals(FruitClaims.owner("tremor"));}
    public static boolean selected(Player p){return unlocked(p)&&p.entityTags().contains("cb_mode_fruit")&&Dark.matches(p,"tremor");}
    public static int tier(Player p){return unlocked(p)?Rubber.progressTier(Mastery.get(p,"cb_tremor_uses_"),Mastery.get(p,"cb_tremor_time_")):0;}
    public static void grant(Player p,int tier){Mastery.set(p,"cb_tremor_uses_",tier==3?40:tier==2?10:0);Mastery.set(p,"cb_tremor_time_",tier==3?3600:tier==2?300:0);}
    public static boolean consume(Player p,ItemStack item){if(item.isEmpty()||!Relics.kind(item).equals("fruit:tremor")||!FruitClaims.claimItem(p,item,"tremor"))return false;p.addTag("cb_fruit_tremor");grant(p,Relics.captureTier(item));p.addTag("cb_mode_fruit");if(Dark.unlocked(p))Dark.selectConsumed(p,"tremor");item.shrink(1);state(p);return true;}
    private static boolean usable(Player p){return selected(p)&&p.isAlive()&&!p.isSpectator()&&!Dark.suppressed(p)&&!WaterRules.suppressed(p)&&!StringFruit.controlled(p);}
    private static boolean valid(Player p,ServerLevel level){return usable(p)&&p.level()==level&&!p.isRemoved();}
    private static int scale(Player p,int a,int b,int c){return tier(p)>=3?c:tier(p)==2?b:a;}
    private static float bonus(Player p){return Mastery.harmony(p)?1.15f:1;}
    private static long saved(Player p,String prefix){for(String t:p.entityTags())if(t.startsWith(prefix))try{return Long.parseLong(t.substring(prefix.length()));}catch(NumberFormatException ignored){}return 0;}
    private static void saved(Player p,String prefix,long value){for(String t:Set.copyOf(p.entityTags()))if(t.startsWith(prefix))p.removeTag(t);p.addTag(prefix+value);}
    private static void credit(Player p){State s=state(p);if(now(p)-s.recent>=20)Mastery.set(p,"cb_tremor_uses_",Mastery.get(p,"cb_tremor_uses_")+1);s.recent=now(p);}
    private static boolean enemy(Player p,LivingEntity e){return e!=p&&e.isAlive()&&!e.isSpectator()&&!p.isAlliedTo(e)&&!StringFruit.isKnight(e)&&(e instanceof Enemy||e instanceof Player);}
    private static boolean hit(Player player, LivingEntity target, float damage, Vec3 push) {
        return player.hasLineOfSight(target) && quakeHit(player, target, damage, push);
    }

    private static boolean quakeHit(Player player, LivingEntity target, float damage, Vec3 push) {
        if (!enemy(player, target) || !ZoanPowers.poweredHit(player, target, "tremor",
                player.damageSources().playerAttack(player), damage * bonus(player))) return false;
        target.setDeltaMovement(push);
        if (target instanceof ServerPlayer sp) {
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(target));
        }
        return true;
    }

    private static boolean weapon(Player p){String name=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).getPath();return name.endsWith("_sword")||name.endsWith("_axe")||name.equals("trident")||name.equals("mace");}
    private static Vec3 heading(Player p){Vec3 v=p.getLookAngle().multiply(1,0,1).normalize();return v.lengthSqr()<.01?new Vec3(0,0,1):v;}
    private static Vec3 aim(Player p,double range){Vec3 a=p.getEyePosition(),b=a.add(p.getLookAngle().scale(range));var h=p.level().clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));return h.getType()==HitResult.Type.MISS?b:h.getLocation();}
    public static boolean clickPunch(Player p) {
        if (!usable(p) || !p.getMainHandItem().isEmpty() || p.getFoodData().getFoodLevel() <= 6
            || LuffyPowers.rooted(p) || CelestialPowers.rooted(p) || NaturePowers.rooted(p)
            || NaturePowers.phased(p) || PairPowers.rooted(p) || ClimatePowers.rooted(p)) return false;
        long time = now(p);
        if (time < saved(p, "cb_tremor_click_ready_")) return false;

        FormCarry.useSelected(p);
        int punches = (int) saved(p, "cb_tremor_click_count_") + 1;
        boolean resting = punches >= PUNCH_LIMIT;
        saved(p, "cb_tremor_click_count_", resting ? 0 : punches);
        saved(p, "cb_tremor_click_ready_", time + (resting ? PUNCH_REST : PUNCH_SPACING));
        quakePunch(p, scale(p, 4, 5, 6), scale(p, 5, 7, 9), .55, scale(p, 2, 3, 4), 10);
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
        p.causeFoodExhaustion(.15f);
        credit(p);
        if (resting) Creeperborn.say(p, "Quake punches recovering for 1.5s");
        return true;
    }

    private static void quakePunch(Player p, double range, float damage, double knockback, float size, int duration) {
        Vec3 start = p.getEyePosition();
        Vec3 end = aim(p, range);
        LivingEntity target = null;
        double nearest = start.distanceTo(end);
        for (var entity : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(.6))) {
            if (!enemy(p, entity)) continue;
            var contact = entity.getBoundingBox().inflate(.4).clip(start, end);
            if (contact.isPresent() && start.distanceTo(contact.get()) < nearest) {
                target = entity;
                nearest = start.distanceTo(contact.get());
                end = contact.get();
            }
        }
        if (target != null) hit(p, target, damage, p.getLookAngle().scale(knockback).add(0, .3, 0));
        flash(p, end, p.getLookAngle(), size, 1, duration);
    }

    public static void press(Player p,int move){if(!usable(p)||move<0||move>2)return;State s=state(p);if(s.held>=0)return;s.held=move;s.press=now(p);s.heartbeat=now(p)+15;}
    public static void heartbeat(Player p){State s=states.get(p.getUUID());if(s!=null)s.heartbeat=now(p)+15;}
    public static void cancelInput(Player p){State s=states.get(p.getUUID());if(s!=null){s.held=-1;if(s.charge!=null)s.charge.discard();if(s.chargeOther!=null)s.chargeOther.discard();if(s.chargeCircle!=null)s.chargeCircle.discard();s.charge=null;s.chargeOther=null;s.chargeCircle=null;}}
    public static void release(Player p,int move){State s=states.get(p.getUUID());if(s==null||s.held!=move)return;long held=now(p)-s.press;cancelInput(p);Creeperborn.say(p,cast(p,move,held));}
    public static String cast(Player p,int move,long held){
        if(!usable(p)||move<0||move>2)return "Tremor powers unavailable.";boolean hold=held>=7;int slot=move*2+(hold?1:0);String key="cb_tremor_ready_"+slot+"_";
        if(now(p)<saved(p,key))return "Tremor move recovering.";
        if(hold&&held<(move==2?40:20))return "Charge "+(move==2?"Island Shaking for two seconds.":"the quake for one second.");
        if(p.getFoodData().getFoodLevel()<=6)return "Eat before using Tremor.";
        ServerLevel level=(ServerLevel)p.level();Vec3 forward=heading(p);String result;int cooldown;
        if(move==0){
            if(!hold){
                quakePunch(p, scale(p, 5, 7, 9), scale(p, 7, 10, 14), 1.2, scale(p, 3, 5, 7), 16);
                result=!weapon(p)?"Quake Punch — air shattered!":"Kabutowari — quake-coated strike!";
                cooldown=20;
            }
            else{Vec3 center=p.position().add(0,1,0);burst(p,center,scale(p,4,7,10),scale(p,12,18,26));Radial q=new Radial();q.owner=p;q.level=level;q.center=p.position().add(0,.35,0);q.starts=now(p);q.radius=scale(p,4,7,10);radials.add(q);radialGround(q);result="Gekishin!";cooldown=160;}
        }else if(move==1){
            if(!hold){pulse(p,p.getEyePosition().add(p.getLookAngle().scale(1)),p.getLookAngle(),scale(p,24,36,48),24,2,1.4,1.4,scale(p,7,10,14));result="Shock Ball!";cooldown=50;}
            else{flash(p,p.getEyePosition().add(forward.scale(2)),forward,8,1,20);Vec3 side=new Vec3(forward.z,0,-forward.x);Vec3 center=p.position().add(forward.scale(scale(p,6,9,12)));double offset=scale(p,10,15,20);wave(p,center.add(side.scale(offset)),side.scale(-1),offset,40,scale(p,10,16,24),4,scale(p,10,14,18));wave(p,center.add(side.scale(-offset)),side,offset,40,scale(p,10,16,24),4,scale(p,10,14,18));result="Kaishin — opposing ground tremors!";cooldown=500;}
        }else if(!hold){if(Paw.airborne(p)||airborne(p)||StringFruit.locked(p))return "Finish your current flight first.";Slam s=new Slam();s.owner=p;s.level=level;s.ends=now(p)+400;slams.put(p.getUUID(),s);landing.put(p.getUUID(),now(p)+200);result="Gurash — quake descent!";cooldown=120;}
        else {
            double radius = scale(p, 8, 14, 22);
            islandBurst(p, radius, scale(p, 10, 16, 24));
            Radial quake = new Radial();
            quake.owner = p;
            quake.level = level;
            quake.center = p.position();
            quake.starts = now(p);
            quake.radius = radius;
            quake.terrain = true;
            radials.add(quake);
            radialGround(quake);
            result = "Shima Yurashi — Island Shaking!";
            cooldown = 600;
        }
        saved(p,key,now(p)+Math.round(cooldown/bonus(p)));p.getFoodData().setFoodLevel(p.getFoodData().getFoodLevel()-(hold?3:1));credit(p);return result;
    }
    private static void burst(Player p,Vec3 center,double radius,float damage){for(var e:p.level().getEntitiesOfClass(LivingEntity.class,new AABB(center,center).inflate(radius)))if(e.getBoundingBox().getCenter().distanceToSqr(center)<=radius*radius)hit(p,e,damage,e.position().subtract(center).multiply(1,0,1).normalize().scale(1.5).add(0,.8,0));flash(p,center,p.getLookAngle(),(float)radius,1,20);flash(p,center,new Vec3(0,1,0),(float)radius*2,4,20);}
    private static void islandBurst(Player player, double radius, float damage) {
        Vec3 center = player.position();
        var level = (ServerLevel) player.level();
        var area = new AABB(center, center).inflate(radius, TerrainSurface.HEIGHT, radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area)) {
            Vec3 offset = target.position().subtract(center);
            if (!enemy(player, target) || Math.abs(offset.y) > TerrainSurface.HEIGHT
                    || offset.horizontalDistanceSqr() > radius * radius || !TerrainSurface.nearFloor(target, 2)) continue;
            quakeHit(player, target, damage, offset.horizontal().normalize().scale(1.5).add(0, .8, 0));
        }
    }

    private static void wave(Player p,Vec3 from,Vec3 direction,double distance,int duration,double width,double height,float damage){pulse(p,from,direction,distance,duration,3,width,height,damage);}
    private static void pulse(Player player, Vec3 from, Vec3 direction, double distance, int duration,
                              int kind, double width, double height, float damage) {
        Pulse pulse = new Pulse();
        pulse.owner = player;
        pulse.level = (ServerLevel) player.level();
        pulse.from = from;
        pulse.normal = direction.normalize();
        pulse.to = from.add(pulse.normal.scale(distance));
        pulse.duration = duration;
        pulse.kind = kind;
        pulse.width = width;
        pulse.height = height;
        pulse.damage = damage;
        if (kind == 3) {
            pulse.sections = new Display.BlockDisplay[WAVE_SECTIONS][WAVE_LAYERS];
        } else {
            pulse.visual = display(player, from, direction, kind);
            transform(pulse.visual, from, direction, (float)width, (float)height, 1.4f);
        }
        pulses.add(pulse);
    }

    private static Display.BlockDisplay display(Player p,Vec3 at,Vec3 facing,int kind){ServerLevel level=(ServerLevel)p.level();var d=EntityTypes.BLOCK_DISPLAY.create(level,EntitySpawnReason.TRIGGERED);if(d==null)return null;d.addTag("cb_temporary_rock");d.setCustomName(Component.literal(kind==6?"cb_tremor_ground":"cb_tremor_"+kind));d.setCustomNameVisible(false);d.setBlockState(Blocks.STONE.defaultBlockState());var a=(com.sibcraft.creeperborn.mixin.PunchDisplayAccessor)d;a.creeperborn$duration(0);a.creeperborn$positionDuration(0);a.creeperborn$width(128);a.creeperborn$height(128);a.creeperborn$view(4);d.snapTo(at.x,at.y,at.z);if(!level.addFreshEntity(d))return null;visuals.put(d.getUUID(),new Visual(d,now(p)+40));visualOwners.put(d.getUUID(),p.getUUID());return d;}
    private static void transform(Display.BlockDisplay d,Vec3 at,Vec3 direction,float x,float y,float z){if(d==null)return;d.snapTo(at.x,at.y,at.z);d.setTransformation(new com.mojang.math.Transformation(new org.joml.Vector3f(),Paw.orientation(direction),new org.joml.Vector3f(x,y,z),new org.joml.Quaternionf()));}
    private static void flash(Player p,Vec3 at,Vec3 facing,float size,int kind,int duration){var d=display(p,at,facing,kind);if(d!=null){transform(d,at,facing,size,size,size);visuals.put(d.getUUID(),new Visual(d,now(p)+duration));}}
    private static void radialGround(Radial quake) {
        double radius = quake.radius * (quake.ring + 1) / 4;
        if (quake.terrain) {
            int samples = 16 + quake.ring * 8;
            for (int i = 0; i < samples; i++) {
                double angle = i * Math.PI * 2 / samples;
                Vec3 column = quake.center.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
                for (var floor : TerrainSurface.layers(quake.level, column, WAVE_LAYERS)) {
                    groundPiece(quake.owner, floor, 1, 24, 1.8f);
                }
            }
        } else {
            flash(quake.owner, quake.center, new Vec3(0,1,0), (float)radius * 2, 8, 14);
        }
        quake.ring++;
    }
    public static int radialCount(){return radials.size();}
    private static void groundPiece(Player p, BlockHitResult hit, float size, int duration, float lift) {
        ServerLevel level = (ServerLevel)p.level();
        BlockPos block = hit.getBlockPos();
        var state = level.getBlockState(block);
        if (state.isAir()) return;
        Vec3 base = new Vec3(block.getX() + .5, hit.getLocation().y + .02, block.getZ() + .5);
        var display = display(p, base, new Vec3(0, 0, 1), 6);
        if (display == null) return;
        display.setBlockState(state);
        visuals.put(display.getUUID(), new Visual(display, now(p) + duration));
        groundPieces.add(new Ground(display, base, now(p), duration, size, lift));
    }
    public static java.util.List<net.minecraft.world.level.block.state.BlockState> groundStates(){return groundPieces.stream().filter(g->!g.display().isRemoved()).map(g->g.display().getBlockState()).toList();}
    private static void carry(Pulse q,LivingEntity e){Carry old=carries.get(e.getUUID());if(old!=null)return;Carry c=new Carry();c.owner=q.owner;c.target=e;c.level=q.level;c.center=q.to;c.ends=now(q.owner)+70;carries.put(e.getUUID(),c);}
    private static void endCarry(Carry c){carries.remove(c.target.getUUID());c.target.setDeltaMovement(Vec3.ZERO);c.target.resetFallDistance();landing.put(c.target.getUUID(),now(c.target)+40);}
    public static void tickVisual(Entity e){if(!(e.level() instanceof ServerLevel)||!(e instanceof Display.BlockDisplay)||e.getCustomName()==null||!e.getCustomName().getString().matches("cb_tremor_([1-8]|ground)"))return;Visual v=visuals.get(e.getUUID());if(v==null&&e.tickCount>2||v!=null&&now(e)>=v.expires()){e.discard();visuals.remove(e.getUUID());visualOwners.remove(e.getUUID());}}
    public static boolean airborne(LivingEntity p){return slams.containsKey(p.getUUID())||carries.containsKey(p.getUUID());}
    public static boolean locked(LivingEntity p){return airborne(p)&&!moving.contains(p.getUUID());}
    public static boolean immune(LivingEntity p,DamageSource source){return source.is(DamageTypeTags.IS_FALL)&&(airborne(p)||now(p)<landing.getOrDefault(p.getUUID(),0L));}
    public static int pulseCount(){return pulses.size();}public static int visualCount(){return visuals.size();}
    public static Vec3 chargeCirclePosition(Player p){State s=states.get(p.getUUID());return s==null||s.chargeCircle==null?null:s.chargeCircle.position();}
    public static int chargeCount(Player p){State s=states.get(p.getUUID());return s==null?0:(s.charge!=null&&!s.charge.isRemoved()?1:0)+(s.chargeOther!=null&&!s.chargeOther.isRemoved()?1:0);}
    public static java.util.List<Vec3> chargePositions(Player p){State s=states.get(p.getUUID());if(s==null)return java.util.List.of();var list=new java.util.ArrayList<Vec3>();if(s.charge!=null)list.add(s.charge.position());if(s.chargeOther!=null)list.add(s.chargeOther.position());return list;}
    public static void tickPlayer(Player p){State s=state(p);if(!valid(p,s.level)){forget(p);return;}if(s.held>=0&&now(p)>s.heartbeat)cancelInput(p);
        if(s.held>=0&&now(p)-s.press>=7){
            Vec3 side=new Vec3(heading(p).z,0,-heading(p).x);Vec3 hands=p.getEyePosition().add(p.getLookAngle().scale(.7)).add(0,-.45,0);boolean dual=s.held==0||s.held==1;Vec3 at=dual?hands.add(side.scale(.55)):p.position().add(0,.3,0);Vec3 facing=dual?p.getLookAngle():new Vec3(0,1,0);
            if(s.charge==null)s.charge=display(p,at,facing,dual?5:7);float growth=dual?.4f+Math.min(1,(now(p)-s.press)/20f)*.7f:2+Math.min(1,(now(p)-s.press)/40f)*scale(p,14,26,42);
            if(s.charge!=null){transform(s.charge,at,facing,growth,growth,growth);visuals.put(s.charge.getUUID(),new Visual(s.charge,now(p)+40));}
            if(dual){Vec3 other=hands.add(side.scale(-.55));if(s.chargeOther==null)s.chargeOther=display(p,other,p.getLookAngle(),5);if(s.chargeOther!=null){transform(s.chargeOther,other,p.getLookAngle(),growth,growth,growth);visuals.put(s.chargeOther.getUUID(),new Visual(s.chargeOther,now(p)+40));}}
            if(s.held==0){Vec3 circle=p.position().add(0,.3,0);if(s.chargeCircle==null)s.chargeCircle=display(p,circle,new Vec3(0,1,0),7);float diameter=2+Math.min(1,(now(p)-s.press)/20f)*(scale(p,8,14,20)-2);if(s.chargeCircle!=null){transform(s.chargeCircle,circle,new Vec3(0,1,0),diameter,diameter,diameter);visuals.put(s.chargeCircle.getUUID(),new Visual(s.chargeCircle,now(p)+40));}}
            if(now(p)%10==0)Creeperborn.say(p,s.held==2?"Grab the air — Island Shaking "+Math.min(100,(now(p)-s.press)*100/40)+"%":"Both hands — tremor charge "+Math.min(100,(now(p)-s.press)*100/20)+"%");}

        if(now(p)%20==0){if(s.recent+200>now(p)||s.last!=null&&s.last.distanceToSqr(p.position())>.04)Mastery.set(p,"cb_tremor_time_",Mastery.get(p,"cb_tremor_time_")+1);s.last=p.position();}}
    private static void tickPulse(Pulse pulse) {
        if (!valid(pulse.owner, pulse.level) || pulse.age >= pulse.duration
                || pulse.sections == null && (pulse.visual == null || pulse.visual.isRemoved())) {
            removePulse(pulse);
            return;
        }
        Vec3 from = pulse.from.lerp(pulse.to, pulse.age / (double)pulse.duration);
        Vec3 next = pulse.from.lerp(pulse.to, ++pulse.age / (double)pulse.duration);
        if (!pulse.level.hasChunkAt(BlockPos.containing(next)) || !pulse.level.getWorldBorder().isWithinBounds(BlockPos.containing(next))) {
            removePulse(pulse);
            return;
        }
        if (pulse.sections != null) {
            waveAt(pulse, from, next);
            return;
        }
        var wall = pulse.level.clip(new ClipContext(from, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, pulse.owner));
        boolean blocked = wall.getType() != HitResult.Type.MISS;
        if (blocked) next = wall.getLocation();
        for (LivingEntity target : pulse.level.getEntitiesOfClass(LivingEntity.class, new AABB(from, next).inflate(1))) {
            var box = target.getBoundingBox().inflate(1);
            if (!pulse.hit.contains(target.getUUID()) && (box.clip(from, next).isPresent() || box.contains(from))
                    && hit(pulse.owner, target, pulse.damage, pulse.normal.scale(1.4).add(0, .7, 0))) {
                flash(pulse.owner, target.getBoundingBox().getCenter(), pulse.normal, 4, 1, 14);
                blocked = true;
            }
        }
        if (blocked) removePulse(pulse);
        else {
            transform(pulse.visual, next, pulse.normal, (float)pulse.width, (float)pulse.height, 1.4f);
            visuals.put(pulse.visual.getUUID(), new Visual(pulse.visual, now(pulse.owner) + 40));
        }
    }

    private static void waveAt(Pulse pulse, Vec3 from, Vec3 next) {
        Vec3 side = new Vec3(pulse.normal.z, 0, -pulse.normal.x);
        var area = new AABB(from, next).inflate(pulse.width / 2 + 1, TerrainSurface.HEIGHT, pulse.width / 2 + 1);
        for (LivingEntity target : pulse.level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (pulse.hit.contains(target.getUUID()) || !enemy(pulse.owner, target)) continue;
            Vec3 offset = target.position().subtract(next);
            if (Math.abs(offset.dot(side)) > pulse.width / 2 || Math.abs(offset.dot(pulse.normal)) > 2
                    || Math.abs(offset.y) > TerrainSurface.HEIGHT || !TerrainSurface.nearFloor(target, pulse.height)) continue;
            if (quakeHit(pulse.owner, target, pulse.damage, pulse.normal.scale(.6).add(0, .05, 0))) {
                carry(pulse, target);
                pulse.hit.add(target.getUUID());
                flash(pulse.owner, target.getBoundingBox().getCenter(), pulse.normal, 4, 1, 14);
            }
        }

        float width = (float)(pulse.width / WAVE_SECTIONS);
        for (int i = 0; i < WAVE_SECTIONS; i++) {
            Vec3 column = next.add(side.scale((i + .5) * width - pulse.width / 2));
            var surfaces = TerrainSurface.layers(pulse.level, column, WAVE_LAYERS);
            for (int layer = 0; layer < WAVE_LAYERS; layer++) {
                var display = pulse.sections[i][layer];
                if (layer >= surfaces.size()) {
                    if (display != null) display.discard();
                    pulse.sections[i][layer] = null;
                    continue;
                }
                var surface = surfaces.get(layer);
                Vec3 base = surface.getLocation();
                if (display == null || display.isRemoved()) {
                    display = display(pulse.owner, base, pulse.normal, 3);
                    pulse.sections[i][layer] = display;
                }
                if (display != null) {
                    transform(display, base, pulse.normal, width * 1.08f, (float)pulse.height, 2);
                    visuals.put(display.getUUID(), new Visual(display, now(pulse.owner) + 40));
                }
                if (pulse.age % 5 == 0 && i % 2 == 0) groundPiece(pulse.owner, surface, 1.2f, 10, .8f);
            }
        }
    }

    private static void removePulse(Pulse pulse) {
        if (pulse.visual != null) pulse.visual.discard();
        if (pulse.sections != null) {
            for (var section : pulse.sections) {
                for (var display : section) if (display != null) display.discard();
            }
        }
        pulses.remove(pulse);
    }

    public static void tickEffects(){
        for(Radial q:List.copyOf(radials)){if(!valid(q.owner,q.level)){radials.remove(q);continue;}while(q.ring<4&&now(q.owner)>=q.starts+q.ring*6)radialGround(q);if(q.ring>=4)radials.remove(q);}

        for (Pulse pulse : List.copyOf(pulses)) tickPulse(pulse);
        for(Carry c:List.copyOf(carries.values())){LivingEntity e=c.target;
            if(!valid(c.owner,c.level)||!e.isAlive()||e.isRemoved()||e.level()!=c.level||now(e)>=c.ends){endCarry(c);continue;}
            Vec3 toward=c.center.subtract(e.position()).multiply(1,0,1);double distance=toward.length();
            if(distance<=.6){if(c.arrived<0)c.arrived=now(e);if(now(e)-c.arrived>=10){hit(c.owner,e,scale(c.owner,6,8,10),Vec3.ZERO);flash(c.owner,e.getBoundingBox().getCenter(),new Vec3(0,0,1),4,1,12);endCarry(c);}continue;}
            Vec3 motion=toward.normalize().scale(Math.min(.75,distance));if(!c.level.getWorldBorder().isWithinBounds(BlockPos.containing(e.position().add(motion)))||StringFruit.blocked(e,e.position().add(motion))||!c.level.noCollision(e,e.getBoundingBox().expandTowards(motion))){endCarry(c);continue;}
            moving.add(e.getUUID());try{e.move(MoverType.SELF,motion);e.setDeltaMovement(Vec3.ZERO);e.resetFallDistance();if(e instanceof ServerPlayer sp)sp.teleportTo(c.level,e.getX(),e.getY(),e.getZ(),Set.of(),e.getYRot(),e.getXRot(),false);}finally{moving.remove(e.getUUID());}
        }
        for(Ground g:List.copyOf(groundPieces)){var d=g.display();if(d.isRemoved()||now(d)-g.starts()>=g.duration()){d.discard();groundPieces.remove(g);continue;}float lift=(float)Math.sin((now(d)-g.starts())/(double)g.duration()*Math.PI);d.snapTo(g.base().x,g.base().y+lift*g.lift(),g.base().z);d.setTransformation(new com.mojang.math.Transformation(new org.joml.Vector3f(-g.size()/2,0,-g.size()/2),new org.joml.Quaternionf().rotationXYZ(lift*.24f,0,lift*.17f),new org.joml.Vector3f(g.size(),.3f,g.size()),new org.joml.Quaternionf()));}
        for(Slam s:List.copyOf(slams.values())){Player p=s.owner;if(!valid(p,s.level)||now(p)>=s.ends){endSlam(s,false);continue;}Vec3 motion=new Vec3(0,s.age++<8?.55:-1.1,0);boolean blocked=!s.level.noCollision(p,p.getBoundingBox().expandTowards(motion))||StringFruit.blocked(p,p.position().add(motion))||p.getY()+motion.y<s.level.getMinY()||p.getY()+motion.y+p.getBbHeight()>=s.level.getMaxY();
            if(blocked){if(motion.y<0)endSlam(s,true);else s.age=8;continue;}moving.add(p.getUUID());try{p.move(MoverType.SELF,motion);p.setDeltaMovement(Vec3.ZERO);p.resetFallDistance();if(p instanceof ServerPlayer sp)sp.teleportTo(s.level,p.getX(),p.getY(),p.getZ(),Set.of(),p.getYRot(),p.getXRot(),false);}finally{moving.remove(p.getUUID());}
            if(s.age>=320)endSlam(s,false);
        }
        for(Visual v:List.copyOf(visuals.values()))if(v.display().isRemoved()||now(v.display())>=v.expires()){v.display().discard();visuals.remove(v.display().getUUID());visualOwners.remove(v.display().getUUID());}
    }
    private static void endSlam(Slam s,boolean impact){slams.remove(s.owner.getUUID());landing.put(s.owner.getUUID(),now(s.owner)+200);s.owner.setDeltaMovement(Vec3.ZERO);s.owner.resetFallDistance();if(impact)burst(s.owner,s.owner.position().add(0,1,0),scale(s.owner,5,8,12),scale(s.owner,8,12,18));}
    public static void tick(MinecraftServer server){for(var p:server.getPlayerList().getPlayers())if(unlocked(p)||states.containsKey(p.getUUID()))tickPlayer(p);tickEffects();landing.entrySet().removeIf(e->server.overworld().getGameTime()>=e.getValue());}
    public static void forget(Player p){radials.removeIf(q->q.owner==p);for(Carry c:List.copyOf(carries.values()))if(c.owner==p||c.target==p)endCarry(c);for(var id:List.copyOf(visualOwners.keySet()))if(p.getUUID().equals(visualOwners.get(id))){Visual v=visuals.remove(id);if(v!=null)v.display().discard();visualOwners.remove(id);}
        cancelInput(p);states.remove(p.getUUID());Slam s=slams.get(p.getUUID());if(s!=null)endSlam(s,false);for(Pulse q:List.copyOf(pulses))if(q.owner==p)removePulse(q);}
    static void resetGrace(Player p){landing.remove(p.getUUID());}
    public static void clear(){for(State s:List.copyOf(states.values()))forget(s.owner);for(Pulse q:List.copyOf(pulses))removePulse(q);radials.clear();slams.clear();for(Carry c:List.copyOf(carries.values()))endCarry(c);carries.clear();groundPieces.clear();for(Visual v:visuals.values())v.display().discard();visuals.clear();visualOwners.clear();landing.clear();moving.clear();}
    public static String status(Player p){return unlocked(p)?"Tremor tier "+tier(p)+"/3 | Z Quake Punch/Gekishin | X Shock Ball/Seaquake | C Gurash/Island Shaking\nEmpty-hand left-click: 9 quake punches, then 1.5s rest":"Tremor locked";}
}
