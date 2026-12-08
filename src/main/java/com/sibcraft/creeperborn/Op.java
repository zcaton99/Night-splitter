package com.sibcraft.creeperborn;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

/** Server-authoritative operating room; the shell is visual and never changes terrain. */
public final class Op {
    private static final class State {
        Player owner; ServerLevel level; Vec3 center,last; Display.BlockDisplay shell,coating;
        long expandAt, collapseEnds; double visualRadius;
        long ends,press,heartbeat,recent=-1000,charge,coatingEnds; int held=-1; LivingEntity target; float health; Split split;
    }
    private static final Map<UUID,State> states=new HashMap<>();
    private static final int OPEN_TICKS = 14;
    private static final int CLOSE_TICKS = 10;
    private static final DustParticleOptions BLUE=new DustParticleOptions(0x8DDDFF,.9f);
    private static State state(Player p){State s=states.computeIfAbsent(p.getUUID(),id->new State());s.owner=p;return s;}
    private static long now(Player p){return p.level().getGameTime();}
    public static boolean unlocked(Player p){return p.entityTags().contains("cb_fruit_op")&&p.getUUID().equals(FruitClaims.owner("op"));}
    public static boolean selected(Player p){return unlocked(p)&&p.entityTags().contains("cb_mode_fruit")&&Dark.matches(p,"op");}
    public static int uses(Player p){return Mastery.get(p,"cb_op_uses_");}
    public static int seconds(Player p){return Mastery.get(p,"cb_op_time_");}
    public static int tier(Player p){return unlocked(p)?Rubber.progressTier(uses(p),seconds(p)):0;}
    public static void grant(Player p,int tier){Mastery.set(p,"cb_op_uses_",tier==3?40:tier==2?10:0);Mastery.set(p,"cb_op_time_",tier==3?3600:tier==2?300:0);}
    public static boolean consume(Player p,ItemStack item){
        if(item.isEmpty()||!Relics.kind(item).equals("fruit:op")||!FruitClaims.claimItem(p,item,"op"))return false;
        p.addTag("cb_fruit_op");grant(p,Relics.captureTier(item));p.addTag("cb_mode_fruit");
        if(Dark.unlocked(p))Dark.selectConsumed(p,"op");item.shrink(1);return true;
    }
    public static double diameter(Player p){return tier(p)>=3?120:tier(p)==2?70:30;}
    public static int duration(Player p){return tier(p)>=3?1800:tier(p)==2?1200:600;}
    private static int roomCooldown(Player p) {
        return switch (tier(p)) {
            case 3 -> 30;
            case 2 -> 80;
            default -> 100;
        };
    }
    private static String cooldownSeconds(long ticks) {
        return ticks % 20 == 0 ? Long.toString(ticks / 20) : String.format(Locale.ROOT, "%.2f", ticks / 20.0).replaceFirst("0$", "");
    }
    public static int charges(Player p){return tier(p)>=3?5:3;}
    public static boolean room(Player p){State s=states.get(p.getUUID());return s!=null&&s.center!=null&&s.level==p.level()&&p.isAlive()&&now(p)<s.ends;}
    public static boolean inside(Player p,LivingEntity e){
        State s=states.get(p.getUUID());return room(p)&&e.level()==s.level&&e.getBoundingBox().getCenter().distanceToSqr(s.center)<=diameter(p)*diameter(p)/4;
    }
    private static long value(Player p,String prefix){for(String t:p.entityTags())if(t.startsWith(prefix))try{return Long.parseLong(t.substring(prefix.length()));}catch(NumberFormatException ignored){}return 0;}
    private static void value(Player p,String prefix,long n){for(String t:Set.copyOf(p.entityTags()))if(t.startsWith(prefix))p.removeTag(t);p.addTag(prefix+n);}
    private static void credit(Player p){State s=state(p);if(now(p)-s.recent>=20)Mastery.set(p,"cb_op_uses_",uses(p)+1);s.recent=now(p);}
    private static boolean fuel(Player p){if(p.getFoodData().getFoodLevel()<=6)return false;p.getFoodData().setFoodLevel(p.getFoodData().getFoodLevel()-1);return true;}
    public static String toggle(Player p){
        if(room(p)){endRoom(p);return "ROOM dismissed.";}
        State s = state(p);
        if (s.center != null) endRoom(p);
        long cooldownLeft = value(p, "cb_op_room_ready_") - now(p);
        if (cooldownLeft > 0) return "ROOM recovering (" + cooldownSeconds(cooldownLeft) + "s).";
        if(!fuel(p))return "Eat above three food icons for ROOM.";
        discardShell(s);
        s.level = (ServerLevel)p.level();
        s.center = p.position().add(0, 1, 0);
        s.ends = now(p) + duration(p);
        s.expandAt = now(p) + 2;
        s.visualRadius = .23;
        Vec3 hand = LightningBolts.hand(p);
        s.shell = EntityTypes.BLOCK_DISPLAY.create(s.level, EntitySpawnReason.TRIGGERED);
        if (s.shell != null) {
            s.shell.addTag("cb_temporary_rock");
            s.shell.setCustomName(Component.literal("cb_op_room"));
            s.shell.setCustomNameVisible(false);
            s.shell.setBlockState(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            var settings = (com.sibcraft.creeperborn.mixin.PunchDisplayAccessor)s.shell;
            settings.creeperborn$duration(0);
            settings.creeperborn$positionDuration(0);
            settings.creeperborn$width(128);
            settings.creeperborn$height(128);
            settings.creeperborn$view(2);
            s.shell.snapTo(s.center.x, s.center.y, s.center.z);
            shapeShell(s.shell, hand.subtract(s.center), s.visualRadius, 0);
            s.level.addFreshEntity(s.shell);
        }
        roomPulse(s.level, hand);
        credit(p);
        return "ROOM! " + (int)diameter(p) + " block diameter.";
    }

    private static void shapeShell(Display.BlockDisplay shell, Vec3 offset, double radius, int ticks) {
        var settings = (com.sibcraft.creeperborn.mixin.PunchDisplayAccessor)shell;
        settings.creeperborn$duration(ticks);
        settings.creeperborn$delay(0);
        shell.setTransformation(new com.mojang.math.Transformation(
            new org.joml.Vector3f((float)offset.x, (float)offset.y, (float)offset.z),
            new org.joml.Quaternionf(), new org.joml.Vector3f((float)radius), new org.joml.Quaternionf()));
    }

    private static void roomPulse(ServerLevel level, Vec3 hand) {
        level.sendParticles(BLUE, hand.x, hand.y, hand.z, 20, .14, .14, .14, .035);
    }

    private static void discardShell(State s) {
        if (s.shell != null) s.shell.discard();
        s.shell = null;
        s.collapseEnds = 0;
    }

    public static void endRoom(Player p) {
        State s = states.get(p.getUUID());
        if (s == null) return;
        if (s.center != null) {
            value(p, "cb_op_room_ready_", now(p) + roomCooldown(p));
            if (s.shell != null && s.level == p.level() && p.isAlive() && !p.isSpectator()) {
                Vec3 hand = LightningBolts.hand(p);
                // Keep the contraction centered in its original area when the caster has left it.
                Vec3 offset = s.center.distanceToSqr(hand) <= diameter(p) * diameter(p) / 4
                    ? hand.subtract(s.center) : Vec3.ZERO;
                shapeShell(s.shell, offset, .12, CLOSE_TICKS);
                s.collapseEnds = now(p) + CLOSE_TICKS + 2;
                roomPulse(s.level, hand);
            } else discardShell(s);
        }
        if (s.coating != null) s.coating.discard();
        s.coating = null;
        s.coatingEnds = 0;
        s.center = null;
        clearSplit(s);
        cancelInput(p);
    }

    public static void press(Player p,int move){
        if(!selected(p)||Dark.suppressed(p)||WaterRules.suppressed(p)||p.isSpectator()||!p.isAlive()||move<0||move>2)return;
        State s=state(p);if(s.held>=0)return;s.held=move;s.press=now(p);s.heartbeat=now(p)+15;s.health=p.getHealth();
    }
    public static void heartbeat(Player p){State s=states.get(p.getUUID());if(s!=null&&s.held>=0)s.heartbeat=now(p)+15;}
    public static void cancelInput(Player p){State s=states.get(p.getUUID());if(s!=null){if(s.target!=null)s.target.setDeltaMovement(Vec3.ZERO);s.held=-1;s.target=null;s.charge=0;}}
    public static void release(Player p,int move){
        State s=states.get(p.getUUID());if(s==null||s.held!=move)return;
        long held=now(p)-s.press;LivingEntity lifted=s.target;
        if(move==2&&held>=7&&lifted!=null&&valid(p)&&inside(p,lifted)){
            impulse(lifted,p.getLookAngle().scale(1.6).add(0,.25,0));s.target=null;
            value(p,"cb_op_ready_2_true_",now(p)+120);credit(p);cancelInput(p);Creeperborn.say(p,"Takt!");return;
        }
        cancelInput(p);Creeperborn.say(p,cast(p,move,held));
    }
    private static boolean valid(Player p){return selected(p)&&p.isAlive()&&!p.isSpectator()&&!Dark.suppressed(p)&&!WaterRules.suppressed(p)&&inside(p,p);}
    private static boolean enemy(Player p,LivingEntity e){return e!=p&&e.isAlive()&&!e.isSpectator()&&!p.isAlliedTo(e)&&(e instanceof Enemy||e instanceof Player);}
    private record Aim(LivingEntity target, Vec3 point) {}
    private static Aim aim(Player p, double range) {
        Vec3 from = p.getEyePosition(), end = from.add(p.getLookAngle().scale(range));
        // ROOM controls its entire interior; terrain does not shorten its spatial attacks.
        Aim best = null;
        double nearest = range + .001;
        for (var entity : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(.6))) {
            if (!enemy(p, entity) || !inside(p, entity)) continue;
            var hit = entity.getBoundingBox().inflate(.25).clip(from, end);
            if (hit.isEmpty() || from.distanceTo(hit.get()) >= nearest) continue;
            nearest = from.distanceTo(hit.get());
            Vec3 point = entity.getBoundingBox().clip(from, end).orElse(hit.get());
            best = new Aim(entity, point);
        }
        return best;
    }
    static LivingEntity target(Player p, double range) {
        Aim hit = aim(p, range);
        return hit == null ? null : hit.target();
    }
    /** A weapon-sized ROOM only enables direct contact attacks, never spatial operations. */
    private static LivingEntity contactTarget(Player p){
        double reach=p.getMainHandItem().isEmpty()?3.5:4.5;Vec3 from=p.getEyePosition(),end=from.add(p.getLookAngle().scale(reach));
        var wall=p.level().clip(new ClipContext(from,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));if(wall.getType()!=HitResult.Type.MISS)end=wall.getLocation();
        LivingEntity found=null;double nearest=from.distanceTo(end)+.001;
        for(var e:p.level().getEntitiesOfClass(LivingEntity.class,new AABB(from,end).inflate(.6))){if(!enemy(p,e)||Azure.proxy(e)||!p.hasLineOfSight(e))continue;var hit=e.getBoundingBox().inflate(.25).clip(from,end);if(hit.isPresent()&&from.distanceTo(hit.get())<nearest){nearest=from.distanceTo(hit.get());found=e;}}
        return found;
    }
    private static void coat(Player p){
        State s=state(p);s.level=(ServerLevel)p.level();s.coatingEnds=now(p)+12;
        if(s.coating==null||s.coating.isRemoved()){s.coating=EntityTypes.BLOCK_DISPLAY.create(s.level,EntitySpawnReason.TRIGGERED);if(s.coating==null)return;s.coating.addTag("cb_temporary_rock");s.coating.setCustomName(Component.literal("cb_op_room"));s.coating.setCustomNameVisible(false);s.coating.setBlockState(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());var a=(com.sibcraft.creeperborn.mixin.PunchDisplayAccessor)s.coating;a.creeperborn$duration(1);a.creeperborn$positionDuration(1);a.creeperborn$width(4);a.creeperborn$height(4);s.level.addFreshEntity(s.coating);}positionCoating(p,s);
    }
    private static void positionCoating(Player p,State s){boolean armed=!p.getMainHandItem().isEmpty();Vec3 direction=p.getLookAngle(),at=LightningBolts.hand(p).add(direction.scale(armed?.55:.15));s.coating.snapTo(at.x,at.y,at.z);s.coating.setTransformation(new com.mojang.math.Transformation(new org.joml.Vector3f(),Paw.orientation(direction),new org.joml.Vector3f(armed?.16f:.24f,armed?.16f:.24f,armed?.85f:.4f),new org.joml.Quaternionf()));}
    public static boolean coated(Player p){State s=states.get(p.getUUID());return s!=null&&s.coating!=null&&!s.coating.isRemoved()&&now(p)<s.coatingEnds;}
    private static void impulse(LivingEntity e,Vec3 motion){if(e instanceof ServerPlayer sp)Rubber.impulse(sp,motion);else e.setDeltaMovement(motion);}
    private static boolean hurt(Player p,LivingEntity e,float amount){boolean hit=ZoanPowers.poweredHit(p,e,"op",p.damageSources().playerAttack(p),(float)(amount*Mastery.multiplier(p)));if(hit)credit(p);return hit;}
    public static int remaining(Player p){
        if(now(p)>=value(p,"cb_op_swap_refill_"))return charges(p);
        return Math.max(0,charges(p)-(int)value(p,"cb_op_swap_spent_"));
    }
    private static boolean clearAt(LivingEntity e,Vec3 at){
        var level=e.level();BlockPos pos=BlockPos.containing(at);
        if(!level.hasChunkAt(pos)||!level.getWorldBorder().isWithinBounds(pos)||at.y<level.getMinY()||at.y+e.getBbHeight()>=level.getMaxY())return false;
        // A mount may occupy the old seat position; only solid terrain prevents a spatial swap.
        for(var shape:level.getBlockCollisions(e,e.getBoundingBox().move(at.subtract(e.position()))))if(!shape.isEmpty())return false;
        return true;
    }
    private static void free(LivingEntity e){e.stopRiding();e.ejectPassengers();}
    private static void teleport(LivingEntity e,Vec3 at){
        if(e instanceof ServerPlayer sp)sp.teleportTo((ServerLevel)e.level(),at.x,at.y,at.z,Set.of(),e.getYRot(),e.getXRot(),false);
        else e.snapTo(at.x,at.y,at.z);e.setDeltaMovement(Vec3.ZERO);
    }
    public static String swap(Player p,LivingEntity e){
        if(!valid(p)||!enemy(p,e)||!inside(p,e))return "Both targets must be inside ROOM.";
        if(remaining(p)==0)return "Shambles recharging.";
        Vec3 a=p.position(),b=e.position();if(!clearAt(p,b)||!clearAt(e,a))return "Not enough space to swap.";
        if(!fuel(p))return "Eat before using Shambles.";
        int spent=now(p)>=value(p,"cb_op_swap_refill_")?0:(int)value(p,"cb_op_swap_spent_");
        free(p);free(e);teleport(p,b);teleport(e,a);value(p,"cb_op_swap_spent_",spent+1);value(p,"cb_op_swap_refill_",now(p)+100);
        line((ServerLevel)p.level(),a.add(0,1,0),b.add(0,1,0));credit(p);return "Shambles! "+remaining(p)+" swaps left.";
    }
    public static String cast(Player p,int move,long held){
        if(!selected(p)||!p.isAlive()||p.isSpectator())return "Select Op-Op with G.";
        if(Dark.suppressed(p)||WaterRules.suppressed(p))return "Op-Op powers suppressed.";
        boolean hold=held>=7;if(move<0||move>2)return "";
        if(move==0&&hold)return toggle(p);
        if(tier(p)<move+1)return "Move locked: X needs tier 2; C needs tier 3.";
        boolean local=!valid(p);if(local&&(hold||move==2))return "You and your target must be inside ROOM.";
        if(now(p)<value(p,"cb_op_ready_"+move+"_"+hold+"_"))return "Move recovering.";
        if(move==0){
            Aim hit = local ? null : aim(p, diameter(p));
            LivingEntity t = local ? contactTarget(p) : hit == null ? null : hit.target();
            if (t == null) return local ? "Aim at a nearby enemy for a coated Gamma Knife." : "No enemy in your aim inside ROOM.";
            if (!fuel(p)) return "Eat before attacking.";
            coat(p);
            line((ServerLevel)p.level(), LightningBolts.hand(p), local ? t.getEyePosition() : hit.point());
            // Two damage types preserve the armor-bypassing portion of the original strike.
            boolean physicalHit = hurt(p, t, 5);
            t.damageCooldownTime = 0;
            boolean magicHit = t.hurtServer((ServerLevel)p.level(), p.damageSources().magic(), (float)(5 * Mastery.multiplier(p)));
            boolean canSplit = physicalHit || !(t instanceof Player) && magicHit;
            if (hit != null && canSplit && t.isAlive()) split(p, t, hit.point());
            credit(p);value(p,"cb_op_ready_0_false_",now(p)+20);return "Gamma Knife!";
        }
        if(move==1&&hold)return held>=60?"Hold X steadily on an enemy for three seconds.":"Heart Extraction needs a three-second channel.";
        if(move==1){
            LivingEntity contact=local?contactTarget(p):null;if(local&&contact==null)return "Aim at a nearby enemy for a coated Counter Shock.";
            if(!fuel(p))return "Eat before Counter Shock.";coat(p);
            for(var t:p.level().getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(diameter(p))))
                if(enemy(p,t)&&(local?t==contact:inside(p,t))){hurt(p,t,6);stuns.put(t.getUUID(),new Stun(p,t,now(p)+20));impulse(t,Vec3.ZERO);line((ServerLevel)p.level(),p.getEyePosition(),t.getEyePosition());}
            value(p,"cb_op_ready_1_false_",now(p)+120);credit(p);return "Counter Shock!";
        }
        if(!hold){LivingEntity t=target(p,diameter(p));return t==null?"Aim at an enemy inside ROOM.":swap(p,t);}
        return "Hold C to lift an enemy, then release to throw.";
    }
    private record Split(LivingEntity target, long ends) {}

    static int splitDuration(int tier, boolean player) {
        if (tier >= 3) return player ? 80 : 120;
        return player ? 24 + 8 * tier : 40 + 12 * tier;
    }

    private static void split(Player owner, LivingEntity target, Vec3 impact) {
        if (target.getType() == EntityTypes.ENDER_DRAGON || target.getType() == EntityTypes.WITHER
                || target.getType() == EntityTypes.WARDEN || Azure.proxy(target)) return;
        State state = state(owner);
        clearSplit(state);
        float height = (float)((impact.y - target.getBoundingBox().minY) / target.getBbHeight());
        ((RoomSplitData)target).creeperborn$cut(Math.clamp(height, .10f, .90f));
        long now = now(owner);
        state.split = new Split(target, now + splitDuration(tier(owner), target instanceof Player));
        stuns.put(target.getUUID(), new Stun(owner, target, now + 8));
        impulse(target, Vec3.ZERO);
    }

    private static void clearSplit(State state) {
        if (state.split == null) return;
        ((RoomSplitData)state.split.target()).creeperborn$cut(-1);
        state.split = null;
    }

    private record Stun(Player owner,LivingEntity target,long ends){}
    private static final Map<UUID,Stun> stuns=new HashMap<>();
    public static boolean rooted(LivingEntity e){Stun s=stuns.get(e.getUUID());return s!=null&&e.isAlive()&&s.owner().isAlive()&&s.owner().level()==e.level()&&now(s.owner())<s.ends();}
    static void line(ServerLevel level,Vec3 from,Vec3 to){for(int i=0;i<=20;i++){Vec3 at=from.lerp(to,i/20.0);level.sendParticles(BLUE,at.x,at.y,at.z,1,0,0,0,0);}}
    public static void tickPlayer(Player p){
        State s=state(p);long now=now(p);
        if (s.collapseEnds > 0 && (now >= s.collapseEnds || s.level != p.level())) discardShell(s);
        if(!unlocked(p)||!p.isAlive()||p.isSpectator()||s.level!=null&&s.level!=p.level()||WaterRules.suppressed(p)||Dark.suppressed(p)){endRoom(p);return;}
        if (s.split != null && (!selected(p) || now >= s.split.ends() || !valid(p)
                || !s.split.target().isAlive() || !inside(p, s.split.target()))) clearSplit(s);
        if(s.coating!=null){if(now>=s.coatingEnds||!selected(p)){s.coating.discard();s.coating=null;}else positionCoating(p,s);}
        if(s.center!=null){
            if(now>=s.ends){endRoom(p);return;}
            double radius = diameter(p) / 2;
            if (s.shell != null && now >= s.expandAt && s.visualRadius != radius) {
                shapeShell(s.shell, Vec3.ZERO, radius, OPEN_TICKS);
                s.visualRadius = radius;
            }
            if(now%100==0&&!fuel(p)){endRoom(p);return;}
            if(now%20==0)Creeperborn.say(p,"ROOM "+((s.ends-now+19)/20)+"s | "+(int)diameter(p)+" blocks | Shambles "+remaining(p)+"/"+charges(p));
        }
        if(s.held>=0&&(!selected(p)||now>s.heartbeat)){cancelInput(p);return;}
        if(s.held>=1&&now-s.press>=7){
            if(!valid(p)){cancelInput(p);return;}
            if(s.held==1){
                if(tier(p)<2){cancelInput(p);return;}
                if(now<value(p,"cb_op_ready_1_true_")){cancelInput(p);return;}
                if(s.target==null){s.target=target(p,diameter(p));s.charge=now;}
                LivingEntity t=s.target;
                if(t==null||!enemy(p,t)||!inside(p,t)){cancelInput(p);return;}
                line((ServerLevel)p.level(),LightningBolts.hand(p),t.getEyePosition());
                if(now%10==0)Creeperborn.say(p,"Heart Extraction "+Math.min(100,(now-s.charge)*100/60)+"%");
                if(now-s.charge>=60){
                    if(fuel(p)&&Hearts.extract(p,t)){credit(p);value(p,"cb_op_ready_1_true_",now+200);Creeperborn.say(p,"Heart extracted! Right-click cube to squeeze.");}
                    cancelInput(p);
                }
            }else if(s.held==2&&tier(p)>=3){
                if(now<value(p,"cb_op_ready_2_true_")){cancelInput(p);return;}
                if(s.target==null){s.target=target(p,diameter(p));if(s.target==null||!fuel(p)){cancelInput(p);return;}free(s.target);}
                LivingEntity t=s.target;
                if(!t.isAlive()||!inside(p,t)||now-s.press>100){cancelInput(p);return;}
                Vec3 anchor=p.getEyePosition().add(p.getLookAngle().scale(5)).add(0,2,0);
                Vec3 offset=anchor.subtract(s.center);double limit=diameter(p)/2-2;
                if(offset.lengthSqr()>limit*limit)anchor=s.center.add(offset.normalize().scale(limit));
                Vec3 delta=anchor.subtract(t.position());impulse(t,delta.scale(.25).add(0,.08,0));
                if(t instanceof Mob mob)mob.getNavigation().stop();
                if(now%4==0)line((ServerLevel)p.level(),LightningBolts.hand(p),t.getEyePosition());
            }
        }
        if(now%20==0&&selected(p)){
            boolean active=s.last!=null&&s.last.distanceToSqr(p.position())>.04||now-s.recent<200;s.last=p.position();
            if(active){int before=tier(p);Mastery.set(p,"cb_op_time_",seconds(p)+1);if(tier(p)>before)Creeperborn.say(p,"Op-Op mastery increased!");}
        }
    }
    public static void tick(MinecraftServer server){for(var p:server.getPlayerList().getPlayers())tickPlayer(p);stuns.entrySet().removeIf(e->!rooted(e.getValue().target()));}
    public static String status(Player p){return "Op-Op "+(unlocked(p)?"tier "+tier(p)+"/3 | "+uses(p)+" uses | "+seconds(p)+"s | ROOM "+(int)diameter(p)+" blocks / "+duration(p)/20+"s | ROOM cooldown "+cooldownSeconds(roomCooldown(p))+"s | Shambles "+remaining(p)+"/"+charges(p):"locked");}
    public static void forget(Player p){endRoom(p);State s=states.remove(p.getUUID());if(s!=null)discardShell(s);stuns.entrySet().removeIf(e->e.getValue().owner()==p||e.getValue().target()==p);}
    public static void clear(){for(var s:List.copyOf(states.values()))forget(s.owner);states.clear();stuns.clear();}
}
