package com.sibcraft.creeperborn;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

/** Scripted ice/magma never place terrain, liquids or fire blocks. */
public final class ClimatePowers {
    public static final int FIELD_PATCH = 32;
    private static final class State{Player owner;ServerLevel level;String fruit;int held=-1,keys;long press,heartbeat,inputUntil,recent=-1000,slideEnds,cloakEnds,correction=-100;boolean slide,flying;double floor;Vec3 last,lastTrail;Field age,pool;Display.BlockDisplay charge,platform,cloak,column,armor;}
    private static final class Shot{Player owner;ServerLevel level;String fruit;Vec3 at,dir;int kind;float damage,frost,size;double remaining,splash;long ends;boolean ground;Set<UUID> hit=new HashSet<>();Display.BlockDisplay visual;}
    private static final class Field{Player owner;ServerLevel level;String fruit;Vec3 center;double radius;long starts,ends;int kind,visualRadius;Set<UUID> hit=new HashSet<>();Map<Long,Display.BlockDisplay> patches=new HashMap<>();}
    private static final class Frost{Player owner;LivingEntity target;ServerLevel level;float amount,integrity;long last,ends,resist,next;boolean oldNoAi,aiHeld,coffin;Display.BlockDisplay visual;}
    private static final class Meteor{Player owner;ServerLevel level;Vec3 from,peak,target;long starts;Display.BlockDisplay visual;}
    private record Visual(Player owner,Display.BlockDisplay display,long ends){}
    private record ElementHit(Player owner,Element element){}
    private static final ThreadLocal<ElementHit> elementHit=new ThreadLocal<>();
    private static final ThreadLocal<Boolean> frostDamage=ThreadLocal.withInitial(()->false);
    private static UUID clientPlayer;private static int clientFlags,clientKeys;private static long clientCatchReady,clientTick;private static double clientFloor;
    private static final Map<UUID,Integer> sentFlags=new HashMap<>();
    public static void clientState(UUID player,int flags){if((clientFlags&1)!=0&&(flags&1)==0)clientCatchReady=clientTick+20;clientPlayer=player;clientFlags=flags&255;}public static void clearClient(){clientPlayer=null;clientFlags=0;clientKeys=0;clientCatchReady=0;clientFloor=0;}
    private static final Map<UUID,State> states=new HashMap<>();
    private static final Map<UUID,Frost> frost=new HashMap<>();
    private static final Map<UUID,Visual> visuals=new HashMap<>();
    private static final Map<UUID,Long> landing=new HashMap<>();
    private static final Set<UUID> moving=new HashSet<>();
    private static final List<Shot> shots=new ArrayList<>();
    private static final List<Field> fields=new ArrayList<>();
    private static final List<Meteor> meteors=new ArrayList<>();
    private static long now(Entity e){return e.level().getGameTime();}
    public static boolean unlocked(Player p,String f){return (f.equals("ice")||f.equals("magma"))&&p.entityTags().contains("cb_fruit_"+f)&&p.getUUID().equals(FruitClaims.owner(f));}
    public static boolean selected(Player p,String f){return unlocked(p,f)&&p.entityTags().contains("cb_mode_fruit")&&Dark.matches(p,f);}
    public static String current(Player p){return selected(p,"ice")?"ice":selected(p,"magma")?"magma":"";}
    public static int tier(Player p,String f){return unlocked(p,f)?Rubber.progressTier(Mastery.get(p,"cb_"+f+"_uses_"),Mastery.get(p,"cb_"+f+"_time_")):0;}
    public static void grant(Player p,String f,int tier){Mastery.set(p,"cb_"+f+"_uses_",tier==3?40:tier==2?10:0);Mastery.set(p,"cb_"+f+"_time_",tier==3?3600:tier==2?300:0);}
    public static boolean consume(Player p,ItemStack item,String f){if(item.isEmpty()||!Relics.kind(item).equals("fruit:"+f)||!FruitClaims.claimItem(p,item,f))return false;p.addTag("cb_fruit_"+f);grant(p,f,Relics.captureTier(item));p.addTag("cb_mode_fruit");if(Dark.unlocked(p))Dark.selectConsumed(p,f);item.shrink(1);return true;}
    private static int scale(Player p,String f,int a,int b,int c){return tier(p,f)>=3?c:tier(p,f)==2?b:a;}
    private static float bonus(Player p){return Mastery.harmony(p)?1.15f:1;}
    private static boolean usable(Player p,String f){return unlocked(p,f)&&p.isAlive()&&!p.isRemoved()&&!p.isSpectator()&&!Dark.suppressed(p)&&!WaterRules.suppressed(p)&&!StringFruit.controlled(p)&&!PairPowers.rooted(p)&&!rooted(p);}
    private static boolean valid(Player p,ServerLevel level,String f){return usable(p,f)&&p.level()==level;}
    private static State state(Player p,String f){State s=states.get(p.getUUID());if(s!=null&&(!s.fruit.equals(f)||s.level!=p.level())){stopOwned(p);s=null;}if(s==null){s=new State();s.owner=p;s.level=(ServerLevel)p.level();s.fruit=f;states.put(p.getUUID(),s);}return s;}
    private static long saved(Player p,String prefix){for(String t:p.entityTags())if(t.startsWith(prefix))try{return Long.parseLong(t.substring(prefix.length()));}catch(NumberFormatException ignored){}return 0;}
    private static void saved(Player p,String prefix,long value){for(String t:Set.copyOf(p.entityTags()))if(t.startsWith(prefix))p.removeTag(t);p.addTag(prefix+value);}
    private static void credit(Player p,String f){State s=state(p,f);if(now(p)-s.recent>=20)Mastery.set(p,"cb_"+f+"_uses_",Mastery.get(p,"cb_"+f+"_uses_")+1);s.recent=now(p);}
    private static boolean enemy(Player p,LivingEntity e){return e!=p&&e.isAlive()&&!e.isSpectator()&&!p.isAlliedTo(e)&&!StringFruit.isKnight(e)&&(e instanceof Enemy||e instanceof Player);}
    private static boolean hit(Player player, LivingEntity target, float damage, boolean burn) {
        return enemy(player, target) && player.hasLineOfSight(target) && applyHit(player, target, damage, burn);
    }

    private static boolean applyHit(Player player, LivingEntity target, float damage, boolean burn) {
        boolean accepted = ZoanPowers.poweredHit(player, target, ZoanPowers.activeFruit(player, "ice", "magma"),
            player.damageSources().playerAttack(player), damage * bonus(player));
        if (accepted && burn) target.setRemainingFireTicks(80);
        return accepted;
    }
    private static Vec3 aim(Player p,double range){Vec3 a=p.getEyePosition(),b=a.add(p.getLookAngle().scale(range));var h=p.level().clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));return h.getType()==HitResult.Type.MISS?b:h.getLocation();}
    private static LivingEntity target(Player p,double range){Vec3 from=p.getEyePosition(),end=aim(p,range);LivingEntity found=null;double best=range;for(var e:p.level().getEntitiesOfClass(LivingEntity.class,new AABB(from,end).inflate(.6))){if(!enemy(p,e))continue;var h=e.getBoundingBox().inflate(.4).clip(from,end);if(h.isPresent()&&from.distanceTo(h.get())<best){best=from.distanceTo(h.get());found=e;}}return found;}
    private static Vec3 flat(Player p){return PairPowers.dodgeDirection(p.getYRot(),1);}
    public static void press(Player p,int move){String f=current(p);if(f.isEmpty()||!selected(p,f)||!usable(p,f)||move<0||move>2)return;State s=state(p,f);if(s.held>=0)return;s.held=move;s.press=now(p);s.heartbeat=now(p)+15;}
    public static void heartbeat(Player p){State s=states.get(p.getUUID());if(s!=null)s.heartbeat=now(p)+15;}
    public static void cancelInput(Player p){State s=states.get(p.getUUID());if(s!=null){s.held=-1;if(s.charge!=null)s.charge.discard();s.charge=null;}}
    public static void input(Player p,int keys){if(keys<0||keys>127)return;Frost cage=frost.get(p.getUUID());if(cage!=null&&cage.coffin&&cage.ends>now(p)&&(keys&64)!=0&&now(p)>=cage.next){cage.next=now(p)+4;crack(cage,12);}String f=current(p);if(f.isEmpty()){State active=states.get(p.getUUID());if(active!=null)f=active.fruit;}if(f.isEmpty()||!usable(p,f))return;State s=state(p,f);s.keys=keys;s.inputUntil=now(p)+15;if(f.equals("ice")&&(keys&32)!=0&&s.slide)endSlide(s);}
    public static void release(Player p,int move){State s=states.get(p.getUUID());if(s==null||s.held!=move)return;long held=now(p)-s.press;String f=s.fruit;cancelInput(p);Creeperborn.say(p,cast(p,f,move,held));}
    public static String cast(Player p,String f,int move,long held){
        if(!selected(p,f)||!usable(p,f)||move<0||move>2)return "Fruit powers unavailable.";State s=state(p,f);boolean ice=f.equals("ice"),hold=held>=7;int slot=move*2+(hold?1:0);String key="cb_"+f+"_ready_"+slot+"_";
        if(ice&&move==2&&!hold&&s.slide){endSlide(s);return "Ice Slide stopped.";}
        if(!ice&&move==2&&hold&&s.cloakEnds>now(p)){endCloak(s);return "Magma Cloak ended.";}
        if(ice&&move==1&&hold&&s.age!=null){removeField(s.age);s.age=null;return "Ice Age ended.";}
        if(!ice&&move==2&&!hold&&s.pool!=null){removeField(s.pool);s.pool=null;return "Magma Field ended.";}
        if(now(p)<saved(p,key))return "Fruit move recovering.";if(hold&&held<(!ice&&move==1?40:20))return "Keep charging for "+(!ice&&move==1?"two seconds.":"one second.");if(p.getFoodData().getFoodLevel()<=6)return "Eat before using your fruit.";
        int cooldown;String result;
        if(ice){
            if(move==0&&!hold){shoot(p,f,p.getEyePosition().add(p.getLookAngle()),p.getLookAngle(),1,scale(p,f,4,6,8),scale(p,f,50,65,100),scale(p,f,20,36,56),scale(p,f,10,18,26)/10f,0,false);cooldown=18;result="Ice Spear!";}
            else if(move==0){int n=scale(p,f,3,5,7);LivingEntity focus=target(p,scale(p,f,28,48,72));Vec3 end=focus==null?aim(p,scale(p,f,28,48,72)):focus.getBoundingBox().getCenter(),side=new Vec3(flat(p).z,0,-flat(p).x);for(int i=0;i<n;i++){Vec3 at=p.getEyePosition().add(side.scale((i-(n-1)/2.0)*.8)).add(0,1.2+Math.abs(i-(n-1)/2.0)*.2,0);shoot(p,f,at,end.subtract(at),2,scale(p,f,4,6,8),scale(p,f,50,65,100),scale(p,f,32,52,80),scale(p,f,12,20,30)/10f,0,false);}cooldown=140;result="Ice Partizan!";}
            else if(move==1&&!hold){shoot(p,f,p.getEyePosition().add(p.getLookAngle()),p.getLookAngle(),3,scale(p,f,5,7,9),scale(p,f,60,80,100),scale(p,f,24,48,72),scale(p,f,2,3,4),0,false);cooldown=100;result="Ice Hawk!";}
            else if(move==1){s.age=field(p,f,fieldOrigin(p),5,scale(p,f,18,40,90),scale(p,f,240,500,1200));cooldown=scale(p,f,400,800,1800);result="Ice Age — glacier and protective armor!";}
            else if(!hold){if(slideSurface(p,p.position())==null)return "Ice Slide needs ground or a water surface.";s.slide=true;s.slideEnds=tier(p,f)>=3?Long.MAX_VALUE:now(p)+scale(p,f,160,300,600);s.platform=display(p,p.position().add(0,-.03,0),19,40);cooldown=20;result="Ice Slide! WASD steers; release movement to stand. Shift dives.";}
            else{LivingEntity e=target(p,scale(p,f,4,6,9));if(e==null)return "Aim at a nearby enemy for Ice Coffin.";if(rooted(e)||PairPowers.rooted(e)||StringFruit.controlled(e)||Paw.airborne(e)||Tremor.airborne(e))return "Target already restrained.";Frost q=frost.get(e.getUUID());if(q!=null&&now(e)<q.resist)return "Target is recovering from frost.";freeze(p,e,200,true);cooldown=300;result="Ice Coffin! Attack to struggle out; allies can break the ice.";}
        }else{
            if(move==0){shoot(p,f,p.getEyePosition(),p.getLookAngle(),hold?7:6,hold?scale(p,f,18,26,36):scale(p,f,10,15,21),0,hold?scale(p,f,12,20,30):scale(p,f,20,32,48),hold?4:3,hold?scale(p,f,5,6,7):scale(p,f,3,4,5),false);cooldown=hold?160:35;result=hold?"Great Eruption!":"Magma Fist!";}
            else if(move==1&&!hold){shoot(p,f,p.position().add(0,.5,0),flat(p),8,scale(p,f,8,12,16),0,scale(p,f,24,36,48),3,0,true);cooldown=120;result="Magma Hound!";}
            else if(move==1){int n=scale(p,f,5,8,12);double radius=scale(p,f,8,14,22);for(int i=0;i<n;i++){double angle=i*Math.PI*2/n,rad=radius*(i%2==0?.55:1);Meteor m=new Meteor();m.owner=p;m.level=(ServerLevel)p.level();m.from=p.getEyePosition();m.target=p.position().add(Math.cos(angle)*rad,0,Math.sin(angle)*rad);m.peak=m.target.add(0,12+i%4*2,0);m.starts=now(p)+i*2;m.visual=display(p,m.from,9,100);meteors.add(m);}cooldown=500;result="Meteor Volcano — rain around the caster!";}
            else if(!hold){Vec3 surface=ground((ServerLevel)p.level(),p.position(),96,p);if(surface==null)return "Magma Field needs ground below you.";s.pool=field(p,f,new Vec3(p.getX(),surface.y+.03,p.getZ()),10,scale(p,f,10,25,45),scale(p,f,200,500,900));cooldown=scale(p,f,400,800,1200);result="Magma Field!";}
            else{var ground=ground((ServerLevel)p.level(),p.position(),96,p);if(ground==null)return "Magma Cloak needs ground below you.";FormCarry.replacing(p,f);s.floor=ground.y;s.cloakEnds=now(p)+scale(p,f,200,400,600);s.cloak=display(p,p.position(),11,40);cooldown=scale(p,f,400,600,900);result="Magma Cloak! Jump rises on a magma column; Shift descends. Ceiling: 20 blocks.";}
        }
        saved(p,key,now(p)+Math.round(cooldown/bonus(p)));p.getFoodData().setFoodLevel(p.getFoodData().getFoodLevel()-(hold?2:1));credit(p,f);return result;
    }
    private static Vec3 ground(ServerLevel level,Vec3 at,double depth,Entity owner){var h=level.clip(new ClipContext(at.add(0,.2,0),at.add(0,-depth,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,owner));return h.getType()==HitResult.Type.MISS?null:h.getLocation();}
    private static void shoot(Player p,String f,Vec3 at,Vec3 dir,int kind,float damage,float buildup,double range,float size,double splash,boolean ground){Shot q=new Shot();q.owner=p;q.level=(ServerLevel)p.level();q.fruit=f;q.at=at;q.dir=dir.normalize();q.kind=kind;q.damage=damage;q.frost=buildup;q.remaining=range;q.size=size;q.splash=splash;q.ground=ground;q.ends=now(p)+100;q.visual=display(p,at,kind,100);shots.add(q);}
    private static Vec3 fieldOrigin(Player player) {
        var floor = TerrainSurface.below(player.level(), player, player.position().add(0, .16, 0), TerrainSurface.HEIGHT);
        return floor == null ? player.position() : floor.getLocation();
    }
    private static Field field(Player player, String fruit, Vec3 center, int kind, double radius, int duration) {
        var field = new Field();
        field.owner = player;
        field.level = (ServerLevel)player.level();
        field.fruit = fruit;
        field.center = center;
        field.kind = kind;
        field.radius = radius;
        field.starts = now(player);
        field.ends = field.starts + duration;
        fields.add(field);
        updateFieldPatches(field, 1);
        return field;
    }
    private static final net.minecraft.resources.Identifier AGE_SPEED=net.minecraft.resources.Identifier.fromNamespaceAndPath("creeperborn","ice_age_speed");
    private static void ageSpeed(Player p,boolean active){var speed=p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);if(speed==null)return;if(active&&!speed.hasModifier(AGE_SPEED))speed.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(AGE_SPEED,2,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));else if(!active&&speed.hasModifier(AGE_SPEED))speed.removeModifier(AGE_SPEED);}
    private static void removeField(Field q){if(q==null)return;q.patches.values().forEach(Entity::discard);q.patches.clear();fields.remove(q);State s=states.get(q.owner.getUUID());if(s!=null){if(s.age==q){ageSpeed(q.owner,false);s.age=null;if(s.armor!=null)s.armor.discard();s.armor=null;}if(s.pool==q)s.pool=null;}}
    public static boolean rooted(LivingEntity e){if(!(e.level() instanceof ServerLevel))return e.getUUID().equals(clientPlayer)&&(clientFlags&4)!=0;Frost q=frost.get(e.getUUID());return q!=null&&q.ends>now(e);}
    public static boolean locked(LivingEntity e){if(moving.contains(e.getUUID()))return false;if(!(e.level() instanceof ServerLevel))return e.getUUID().equals(clientPlayer)&&(clientFlags&7)!=0;if(moving.contains(e.getUUID()))return false;State s=states.get(e.getUUID());return rooted(e)||s!=null&&(s.slide||s.flying);}
    public static boolean sliding(Player p){State s=states.get(p.getUUID());return s!=null&&s.slide;}
    public static boolean cloaked(Player p){State s=states.get(p.getUUID());return s!=null&&s.cloakEnds>now(p)&&usable(p,"magma");}
    public static boolean armored(Player p){State s=states.get(p.getUUID());return s!=null&&s.age!=null&&now(p)<s.age.ends&&valid(p,s.level,"ice");}
    public static boolean inIceAge(Player p){State s=states.get(p.getUUID());if(!armored(p)||s==null)return false;return onFieldSurface(s.age,p,fieldExtent(s.age,now(p)));}
    public static double fieldRadius(Player p,String fruit){State s=states.get(p.getUUID());Field q=s==null?null:fruit.equals("ice")?s.age:s.pool;return q==null?0:q.radius;}
    public static long fieldRemaining(Player p,String fruit){State s=states.get(p.getUUID());Field q=s==null?null:fruit.equals("ice")?s.age:s.pool;return q==null?0:Math.max(0,q.ends-now(p));}
    public static float buildup(LivingEntity e){Frost q=frost.get(e.getUUID());return q==null?0:q.amount;}
    public static float coffinIntegrity(LivingEntity e){Frost q=frost.get(e.getUUID());return q==null?0:q.integrity;}
    private static void buildFrost(Player p,LivingEntity e,float amount,int mobTicks,int playerTicks){if(!enemy(p,e)||PairPowers.rooted(e)||StringFruit.controlled(e)||Paw.airborne(e)||Tremor.airborne(e)||e instanceof Player v&&cloaked(v))return;if(ZoanPowers.evadePower(p,e,"ice"))return;Frost q=frost.get(e.getUUID());if(q!=null&&(q.ends>now(e)||now(e)<q.resist))return;if(q==null){q=new Frost();q.owner=p;q.target=e;q.level=(ServerLevel)p.level();frost.put(e.getUUID(),q);}q.amount=Math.min(100,q.amount+amount);q.last=now(p);e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS,30,q.amount>=60?2:0));if(q.amount>=100)freeze(p,e,e instanceof Player?playerTicks:mobTicks,false);else{if(q.visual==null)q.visual=display(p,e.position(),14,40);}}
    private static void freeze(Player p,LivingEntity e,int duration,boolean coffin){if(ZoanPowers.evadePower(p,e,"ice"))return;Frost q=frost.get(e.getUUID());if(q==null){q=new Frost();frost.put(e.getUUID(),q);}if(q.visual!=null)q.visual.discard();q.owner=p;q.target=e;q.level=(ServerLevel)p.level();q.amount=100;q.ends=now(p)+duration;q.resist=q.ends+80;q.coffin=coffin;q.integrity=coffin?scale(p,"ice",120,160,200):0;q.next=now(p)+4;if(e instanceof Mob m){q.oldNoAi=m.isNoAi();q.aiHeld=true;m.setNoAi(true);}e.setDeltaMovement(Vec3.ZERO);q.visual=display(p,e.position(),coffin?13:12,duration+1);if(e instanceof Player victim)Creeperborn.say(victim,coffin?"Ice Coffin — hold attack to break free!":"Frozen briefly!");}
    private static void thaw(Frost q){if(q.aiHeld&&q.target instanceof Mob m)m.setNoAi(q.oldNoAi);q.aiHeld=false;q.ends=0;q.amount=0;q.integrity=0;q.coffin=false;q.resist=Math.max(q.resist,now(q.target)+80);landing.put(q.target.getUUID(),now(q.target)+60);q.target.setDeltaMovement(Vec3.ZERO);if(q.visual!=null)q.visual.discard();q.visual=null;}
    private static void crack(Frost q,float amount){q.integrity-=amount;flash(q.owner,q.target.getBoundingBox().getCenter(),new Vec3(0,0,1),2,14,10);if(q.integrity<=0)thaw(q);}
    public static boolean interceptCoffin(LivingEntity e,DamageSource source,float amount){Frost q=frost.get(e.getUUID());if(q==null||!q.coffin||q.ends<=now(e)||frostDamage.get())return false;if(source.getEntity() instanceof Player attacker&&attacker!=q.owner&&attacker!=e){crack(q,Math.max(1,amount)*8);return true;}return false;}
    public static void beginElement(Player p,Element e){elementHit.set(new ElementHit(p,e));}public static void endElement(){elementHit.remove();}
    public static boolean masteredElement(DamageSource source){ElementHit h=elementHit.get();return h!=null&&source.getEntity()==h.owner()&&Mastery.tier(h.owner(),h.element())>=3;}
    public static boolean piercing(Player defender,DamageSource source){ElementHit hit=elementHit.get();return cloaked(defender)&&hit!=null&&source.getEntity()==hit.owner()&&Mastery.tier(hit.owner(),hit.element())>=3;}
    public static boolean immune(LivingEntity e,DamageSource source){if(source.is(DamageTypeTags.IS_FALL)&&(locked(e)||now(e)<landing.getOrDefault(e.getUUID(),0L)))return true;if(!(e instanceof Player p)||Phoenix.bypass(source))return false;if(source.typeHolder().equals(p.damageSources().drown().typeHolder()))return false;if(cloaked(p))return !piercing(p,source);return unlocked(p,"magma")&&source.is(DamageTypeTags.IS_FIRE)&&!WaterRules.suppressed(p);}
    public static float damage(Player p,DamageSource source,float amount){if(Phoenix.bypass(source))return amount;if(piercing(p,source)){ElementHit hit=elementHit.get();return amount*(Mastery.harmony(hit.owner())?1:.5f);}return armored(p)?amount*.4f:amount;}
    public static boolean clientSliding(){return (clientFlags&1)!=0;}
    public static boolean clientNeedsInput(){return (clientFlags&131)!=0;}
    public static void clientFloor(int floor){clientFloor=floor/1000.0;}
    public static void clientInput(int keys,long tick){clientKeys=keys&127;clientTick=tick;}
    public static double slideSpeed(int tier,boolean age){return (tier>=3?1.25:tier==2?.65:.4)*(age?1.6:1);}
    private record SlideStep(Vec3 end, boolean supported) {}

    private static SlideStep slideDestination(Player player, int keys, double speed) {
        int forward=((keys&1)!=0?1:0)-((keys&2)!=0?1:0),right=((keys&8)!=0?1:0)-((keys&4)!=0?1:0);
        Vec3 direction=StringFruit.controlDirection(player.getYRot(),forward,right);
        Vec3 end = player.position().add(direction.normalize().scale(speed));
        Double surface = slideSurface(player, end);
        return surface == null ? new SlideStep(end, false)
            : new SlideStep(new Vec3(end.x, surface + .04, end.z), true);
    }

    private static Double slideSurface(Player player, Vec3 at) {
        var floor = groundAny(player, at.add(0,.9,0), 2.5);
        double highest = floor != null && Math.abs(floor.y - player.getY()) <= 1.1 ? floor.y : Double.NaN;
        for (int step = 0; step < 3; step++) {
            BlockPos pos = BlockPos.containing(at.add(0,-.1-step*.5,0));
            var water = player.level().getFluidState(pos);
            if (!water.is(FluidTags.WATER)) continue;
            double surface = pos.getY() + water.getHeight(player.level(),pos);
            if (Math.abs(surface - player.getY()) <= 1.1 && (Double.isNaN(highest) || surface > highest)) highest = surface;
        }
        return Double.isNaN(highest) ? null : highest;
    }
    private static Vec3 magmaDestination(Player p,int keys,int tier,double floor){
        Vec3 direction=StringFruit.controlDirection(p.getYRot(),((keys&1)!=0?1:0)-((keys&2)!=0?1:0),((keys&8)!=0?1:0)-((keys&4)!=0?1:0));
        Vec3 horizontal=direction.lengthSqr()<.001?Vec3.ZERO:direction.normalize().scale(tier>=3?.6:tier==2?.45:.3);
        double dy=(keys&16)!=0?.25:(keys&32)!=0?-.3:0,y=Math.max(floor,Math.min(Math.min(floor+20,p.level().getMaxY()-p.getBbHeight()-1),p.getY()+dy));
        return new Vec3(p.getX()+horizontal.x,y,p.getZ()+horizontal.z);
    }
    private static Vec3 groundAny(Player p,Vec3 at,double depth){var hit=p.level().clip(new ClipContext(at.add(0,.2,0),at.add(0,-depth,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));return hit.getType()==HitResult.Type.MISS?null:hit.getLocation();}
    public static boolean clientTravel(Player p){
        if(p.level() instanceof ServerLevel||!p.getUUID().equals(clientPlayer)||(clientFlags&3)==0||(clientFlags&4)!=0)return false;
        if ((clientFlags & 2) != 0) {
            movePredicted(p,magmaDestination(p,clientKeys,(clientFlags>>3)&3,clientFloor));
        } else {
            SlideStep step = slideDestination(p,clientKeys,slideSpeed((clientFlags>>3)&3,(clientFlags&32)!=0));
            moveSlide(p, step);
            if (!step.supported() && slideSurface(p,p.position()) == null) {
                clientFlags &= ~1;
                clientCatchReady = clientTick + 20;
            }
        }
        return true;
    }

    private static void movePredicted(Player player, Vec3 end) {
        moving.add(player.getUUID());
        try {
            player.move(MoverType.SELF,end.subtract(player.position()));
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
        } finally {
            moving.remove(player.getUUID());
        }
    }

    private static void moveSlideTo(Player player, Vec3 end) {
        if (player.level() instanceof ServerLevel) moveTo(player,end,false);
        else movePredicted(player,end);
    }

    private static void moveSlide(Player player, SlideStep step) {
        Vec3 end = step.end();
        if (end.y < player.getY() - .05) {
            // Moving vertically first collides with the block the rider is leaving.
            moveSlideTo(player,new Vec3(end.x,player.getY(),end.z));
            Double surface = slideSurface(player,player.position());
            if (surface != null) moveSlideTo(player,new Vec3(player.getX(),surface+.04,player.getZ()));
        } else {
            moveSlideTo(player,end);
        }
    }

    public static boolean connectionMove(ServerPlayer p,net.minecraft.network.protocol.game.ServerboundMovePlayerPacket packet){
        State s=states.get(p.getUUID());if(s!=null&&(s.slide||s.flying)){float yaw=packet.getYRot(p.getYRot()),pitch=packet.getXRot(p.getXRot());if(Float.isFinite(yaw)&&Float.isFinite(pitch)){p.setYRot(net.minecraft.util.Mth.wrapDegrees(yaw));p.setXRot(net.minecraft.util.Mth.clamp(pitch,-90,90));}
            Vec3 at=new Vec3(packet.getX(p.getX()),packet.getY(p.getY()),packet.getZ(p.getZ()));if(Double.isFinite(at.x)&&Double.isFinite(at.y)&&Double.isFinite(at.z)&&at.distanceToSqr(p.position())>Math.max(16,Math.pow((s.slide?slideSpeed(tier(p,"ice"),inIceAge(p)):.6)*4,2))&&now(p)-s.correction>=10){s.correction=now(p);p.teleportTo((ServerLevel)p.level(),p.getX(),p.getY(),p.getZ(),Set.of(),p.getYRot(),p.getXRot(),false);}return true;}
        if(!unlocked(p,"ice"))return false;Vec3 at=new Vec3(packet.getX(p.getX()),packet.getY(p.getY()),packet.getZ(p.getZ()));return Double.isFinite(at.x)&&Double.isFinite(at.y)&&Double.isFinite(at.z)&&at.distanceToSqr(p.position())<4096&&beforeMove(p,at.subtract(p.position()));
    }
    public static boolean beforeMove(Entity entity,Vec3 motion){
        if(!(entity instanceof Player p)||moving.contains(p.getUUID())||p.isPassenger()||motion.y>=0)return false;
        boolean server=p.level() instanceof ServerLevel;State s=server?states.get(p.getUUID()):null;
        if(server){if(!usable(p,"ice")||s!=null&&(s.slide||(s.keys&32)!=0&&s.inputUntil>=now(p))||now(p)<saved(p,"cb_ice_catch_ready_"))return false;}
        else if(!p.getUUID().equals(clientPlayer)||(clientFlags&64)==0||clientSliding()||(clientKeys&32)!=0||now(p)<clientCatchReady)return false;
        int steps=Math.min(256,Math.max(1,(int)Math.ceil(motion.length()/.15)));
        for(int i=0;i<=steps;i++){Vec3 sample=p.position().add(motion.scale(i/(double)steps)).add(0,-.05,0);BlockPos block=BlockPos.containing(sample);if(!p.level().hasChunkAt(block))continue;var fluid=p.level().getFluidState(block);if(!fluid.is(FluidTags.WATER))continue;double surface=block.getY()+fluid.getHeight(p.level(),block);Vec3 end=new Vec3(sample.x,surface+.04,sample.z);
            if(p.getY()<surface-.08||p.getY()+motion.y>surface+.12||!p.level().noCollision(p,p.getBoundingBox().move(end.subtract(p.position()))))continue;
            if(server){s=state(p,"ice");if(!catchMove(p,end))continue;s.slide=true;s.slideEnds=tier(p,"ice")>=3?Long.MAX_VALUE:now(p)+scale(p,"ice",160,300,600);s.platform=display(p,end.add(0,-.03,0),19,40);}
            else{if(!catchMove(p,end))continue;clientFlags|=1;}return true;
        }return false;
    }
    /** Sweep the actual diagonal path rather than the large enclosing box at a shoreline. */
    private static boolean catchMove(Player p,Vec3 end){
        Vec3 start=p.position(),delta=end.subtract(start);int steps=Math.max(1,(int)Math.ceil(delta.length()/.15));Vec3 step=delta.scale(1.0/steps);
        for(int i=1;i<=steps;i++){Vec3 at=start.add(step.scale(i));if(!p.level().hasChunkAt(BlockPos.containing(at))||!p.level().getWorldBorder().isWithinBounds(BlockPos.containing(at))||StringFruit.blocked(p,at)||!p.level().noCollision(p,p.getBoundingBox().move(step.scale(i-1)).expandTowards(step)))return false;}
        moving.add(p.getUUID());try{for(int i=0;i<steps;i++)p.move(MoverType.SELF,step);p.setDeltaMovement(Vec3.ZERO);p.resetFallDistance();if(p instanceof ServerPlayer sp)sp.teleportTo((ServerLevel)p.level(),p.getX(),p.getY(),p.getZ(),Set.of(),p.getYRot(),p.getXRot(),false);return true;}finally{moving.remove(p.getUUID());}
    }
    private static boolean moveTo(Player p,Vec3 end){return moveTo(p,end,true);}
    private static boolean moveTo(Player p,Vec3 end,boolean sync){ServerLevel level=(ServerLevel)p.level();Vec3 delta=end.subtract(p.position());if(!level.hasChunkAt(BlockPos.containing(end))||!level.getWorldBorder().isWithinBounds(BlockPos.containing(end))||end.y<level.getMinY()||end.y+p.getBbHeight()>=level.getMaxY()||StringFruit.blocked(p,end)||sync&&!level.noCollision(p,p.getBoundingBox().expandTowards(delta)))return false;moving.add(p.getUUID());try{p.move(MoverType.SELF,delta);p.setDeltaMovement(Vec3.ZERO);p.resetFallDistance();if(p instanceof ServerPlayer sp&&sp.connection!=null){level.getChunkSource().move(sp);sp.connection.resetPosition();if(sync)sp.teleportTo(level,p.getX(),p.getY(),p.getZ(),Set.of(),p.getYRot(),p.getXRot(),false);}return true;}finally{moving.remove(p.getUUID());}}
    private static void slidePlayer(State s, int keys) {
        Player p = s.owner;
        SlideStep step = slideDestination(p,keys,slideSpeed(tier(p,"ice"),inIceAge(p)));
        moveSlide(p,step);
        if (!step.supported() && slideSurface(p,p.position()) == null) {
            endSlide(s);
            return;
        }
        if (s.platform == null || s.platform.isRemoved()) s.platform=display(p,p.position(),19,40);
        position(s.platform,p.position().add(0,-.015,0),new Vec3(0,0,1),2.4f,.2f,2.4f);
        touch(s.platform,p,40);
        if ((keys&15)!=0 && (s.lastTrail==null || s.lastTrail.distanceToSqr(p.position())>3.24)) {
            s.lastTrail=p.position();
            var trail=display(p,p.position().add(0,-.025,0),4,12);
            position(trail,p.position().add(0,-.025,0),new Vec3(0,0,1),1.8f,.12f,1.8f);
        }
    }

    private static void endSlide(State s){s.slide=false;if(s.platform!=null)s.platform.discard();s.platform=null;landing.put(s.owner.getUUID(),now(s.owner)+100);saved(s.owner,"cb_ice_catch_ready_",now(s.owner)+20);}
    private static void endCloak(State s){s.cloakEnds=0;s.flying=false;if(s.cloak!=null)s.cloak.discard();if(s.column!=null)s.column.discard();s.cloak=null;s.column=null;landing.put(s.owner.getUUID(),now(s.owner)+200);}
    public static void tickPlayer(Player p){String fruit=current(p);State old=states.get(p.getUUID());if(old!=null&&FormCarry.carries(p,old.fruit))fruit=old.fruit;if(fruit.isEmpty()&&old!=null)fruit=old.fruit;if(fruit.isEmpty()||!usable(p,fruit)){if(old!=null)stopOwned(p);return;}State s=state(p,fruit);long now=now(p);if(s.held>=0&&(now>s.heartbeat||!selected(p,fruit)))cancelInput(p);int keys=s.inputUntil>=now?s.keys:0;
        if(s.held>=0&&now-s.press>=7){Vec3 at=fruit.equals("magma")?p.position().add(0,p.getBbHeight()+2,0):p.getEyePosition().add(p.getLookAngle().scale(1.6));if(s.charge==null)s.charge=display(p,at,fruit.equals("ice")?15:7,40);float size=fruit.equals("ice")?.6f+Math.min(1,(now-s.press)/20f)*1.8f:2.5f;position(s.charge,at,p.getLookAngle(),size,size,size);touch(s.charge,p,40);}
        if(s.slide){if(now>=s.slideEnds||tier(p,"ice")<3&&p.getFoodData().getFoodLevel()<=6){endSlide(s);}else{
            if(tier(p,"ice")<3&&now%40==0)p.getFoodData().setFoodLevel(p.getFoodData().getFoodLevel()-1);
            if(p instanceof ServerPlayer sp)((com.sibcraft.creeperborn.mixin.AirStepConnectionAccessor)sp.connection).creeperborn$resetAirStepCounter(0);
            slidePlayer(s, keys);
        }}
        if(s.cloakEnds>0){if(now>=s.cloakEnds||p.getFoodData().getFoodLevel()<=6)endCloak(s);else{if(now%40==0)p.getFoodData().setFoodLevel(p.getFoodData().getFoodLevel()-1);if((keys&16)!=0)s.flying=true;if(s.flying){if(p instanceof ServerPlayer sp)((com.sibcraft.creeperborn.mixin.AirStepConnectionAccessor)sp.connection).creeperborn$resetAirStepCounter(0);moveTo(p,magmaDestination(p,keys,tier(p,"magma"),s.floor),false);if(p.getY()<=s.floor+.1&&(keys&32)!=0)s.flying=false;if(s.column==null)s.column=display(p,new Vec3(p.getX(),s.floor,p.getZ()),16,40);position(s.column,new Vec3(p.getX(),s.floor,p.getZ()),new Vec3(0,0,1),2,(float)Math.max(.1,p.getY()-s.floor),2);touch(s.column,p,40);}else if(s.column!=null){s.column.discard();s.column=null;}if(s.cloak==null)s.cloak=display(p,p.position(),11,40);position(s.cloak,p.position(),new Vec3(0,0,1),1.5f,2.2f,1.5f);touch(s.cloak,p,40);}}
        ageSpeed(p,inIceAge(p));
        if(inIceAge(p)){if(s.armor==null||s.armor.isRemoved())s.armor=display(p,p.position(),17,40);position(s.armor,p.position(),flat(p),2,p.getBbHeight()*1.05f,2);touch(s.armor,p,40);}else if(s.armor!=null){s.armor.discard();s.armor=null;}
        if(now%20==0){if(s.recent+200>now||s.slide||s.cloakEnds>now||s.age!=null||s.last!=null&&s.last.distanceToSqr(p.position())>.04)Mastery.set(p,"cb_"+fruit+"_time_",Mastery.get(p,"cb_"+fruit+"_time_")+1);s.last=p.position();}
    }
    private static void burst(Shot shot, Vec3 impact) {
        flash(shot.owner, impact, shot.dir, (float)shot.splash * 2, 18, 16);
        var area = new AABB(impact, impact).inflate(shot.splash);
        for (LivingEntity target : shot.level.getEntitiesOfClass(LivingEntity.class, area)) {
            Vec3 center = target.getBoundingBox().getCenter();
            if (!enemy(shot.owner, target) || shot.hit.contains(target.getUUID())
                    || center.distanceToSqr(impact) >= shot.splash * shot.splash
                    || clipShot(shot, impact, center).getType() != HitResult.Type.MISS) continue;
            shot.hit.add(target.getUUID());
            applyHit(shot.owner, target, shot.damage, true);
        }
    }

    private static BlockHitResult clipShot(Shot shot, Vec3 from, Vec3 to) {
        return shot.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shot.owner));
    }

    private static void removeShot(Shot shot) {
        if (shot.visual != null) shot.visual.discard();
        shots.remove(shot);
    }

    private static void hitWithShot(Shot shot, LivingEntity target) {
        if (!shot.hit.add(target.getUUID())) return;
        boolean magma = shot.fruit.equals("magma");
        boolean accepted = magma
            ? applyHit(shot.owner, target, shot.damage, true)
            : hit(shot.owner, target, shot.damage, false);
        if (accepted && shot.frost > 0) {
            buildFrost(shot.owner, target, shot.frost,
                shot.kind == 3 ? scale(shot.owner,"ice",60,100,160) : scale(shot.owner,"ice",40,80,120),
                shot.kind == 3 ? scale(shot.owner,"ice",30,40,60) : scale(shot.owner,"ice",20,30,40));
        }
    }

    private static void tickShot(Shot shot) {
        if (!valid(shot.owner, shot.level, shot.fruit) || now(shot.owner) >= shot.ends || shot.remaining <= 0) {
            removeShot(shot);
            return;
        }
        double travel = Math.min(1.3, shot.remaining);
        if (shot.ground) {
            if (!advanceHound(shot, travel)) {
                removeShot(shot);
                return;
            }
        } else {
            Vec3 end = shot.at.add(shot.dir.scale(travel));
            if (!shot.level.hasChunkAt(BlockPos.containing(end))) {
                if (shot.kind == 7) burst(shot, shot.at);
                removeShot(shot);
                return;
            }
            var wall = clipShot(shot, shot.at, end);
            boolean blocked = wall.getType() != HitResult.Type.MISS;
            if (blocked) end = wall.getLocation();
            if (shot.splash > 0) {
                LivingEntity target = nearestContact(shot, shot.at, end);
                if (target != null) {
                    hitWithShot(shot, target);
                    burst(shot, target.getBoundingBox().getCenter());
                    removeShot(shot);
                    return;
                }
                if (blocked || shot.kind == 7 && travel >= shot.remaining) {
                    burst(shot, blocked ? end.subtract(shot.dir.scale(.025)) : end);
                    removeShot(shot);
                    return;
                }
            } else {
                hitAlong(shot, shot.at, end);
                if (blocked) {
                    removeShot(shot);
                    return;
                }
            }
            shot.at = end;
        }
        shot.remaining -= travel;
        if (shot.visual == null || shot.visual.isRemoved()) {
            shot.visual = display(shot.owner, shot.at, shot.kind, shot.ends - now(shot.owner) + 1);
        }
        if (shot.visual != null) {
            position(shot.visual, shot.at, shot.dir, shot.size, shot.size, shot.size);
            touch(shot.visual, shot.owner, 40);
        }
        if (shot.kind == 3 && now(shot.owner) % 4 == 0) {
            flash(shot.owner, shot.at.add(0,-1,0), new Vec3(0,0,1), 2, 4, 20);
        }
    }

    private static LivingEntity nearestContact(Shot shot, Vec3 from, Vec3 end) {
        double width = shot.size * .3;
        LivingEntity first = null;
        double closest = Double.POSITIVE_INFINITY;
        for (LivingEntity target : shot.level.getEntitiesOfClass(LivingEntity.class, new AABB(from,end).inflate(width))) {
            if (!enemy(shot.owner,target) || shot.hit.contains(target.getUUID())) continue;
            var box = target.getBoundingBox().inflate(width);
            Vec3 contact = box.contains(from) ? from : box.clip(from,end).orElse(null);
            if (contact == null || from.distanceToSqr(contact) >= closest
                    || clipShot(shot, contact, target.getBoundingBox().getCenter()).getType() != HitResult.Type.MISS) continue;
            first = target;
            closest = from.distanceToSqr(contact);
        }
        return first;
    }

    private static void hitAlong(Shot shot, Vec3 from, Vec3 end) {
        double width = shot.kind >= 6 ? shot.size * .3 : .45;
        for (LivingEntity target : shot.level.getEntitiesOfClass(LivingEntity.class, new AABB(from,end).inflate(width))) {
            if (!enemy(shot.owner,target) || shot.hit.contains(target.getUUID())) continue;
            var box = target.getBoundingBox().inflate(width);
            if (box.contains(from) || box.clip(from,end).isPresent()) hitWithShot(shot,target);
        }
    }

    private static boolean advanceHound(Shot shot, double travel) {
        int steps = (int)Math.ceil(travel / .34);
        Vec3 stride = shot.dir.scale(travel / steps);
        for (int step = 0; step < steps; step++) {
            Vec3 next = shot.at.add(stride);
            var floor = TerrainSurface.below(shot.level, shot.owner, next.add(0, .85, 0), 4);
            if (floor == null) return false;
            next = new Vec3(next.x, floor.getLocation().y + .5, next.z);
            Vec3 turn = next.y > shot.at.y ? new Vec3(shot.at.x, next.y, shot.at.z) : new Vec3(next.x, shot.at.y, next.z);
            if (!houndSegment(shot, shot.at, turn) || !houndSegment(shot, turn, next)) return false;
            shot.at = next;
        }
        return true;
    }

    private static boolean houndSegment(Shot shot, Vec3 from, Vec3 end) {
        if (from.distanceToSqr(end) < 1.0e-8) return true;
        if (clipShot(shot,from,end).getType() != HitResult.Type.MISS) return false;
        hitAlong(shot,from,end);
        return true;
    }

    public static void tickEffects(){
        for(Meteor m:List.copyOf(meteors)){if(!valid(m.owner,m.level,"magma")){if(m.visual!=null)m.visual.discard();meteors.remove(m);continue;}long age=now(m.owner)-m.starts;if(age<0)continue;if(age<12){position(m.visual,m.from.lerp(m.peak,age/12.0),new Vec3(0,1,0),3,3,3);touch(m.visual,m.owner,40);}else{if(m.visual!=null)m.visual.discard();shoot(m.owner,"magma",m.peak,m.target.subtract(m.peak),9,scale(m.owner,"magma",10,15,20),0,40,3,scale(m.owner,"magma",3,4,5),false);meteors.remove(m);}}
        for (Shot shot : List.copyOf(shots)) tickShot(shot);
        for (Field field : List.copyOf(fields)) tickField(field);
        for(Frost q:List.copyOf(frost.values())){if(!valid(q.owner,q.level,"ice")||!q.target.isAlive()||q.target.isRemoved()||q.target.level()!=q.level){thaw(q);frost.remove(q.target.getUUID());continue;}if(q.ends>0&&now(q.target)>=q.ends){if(q.coffin)hit(q.owner,q.target,scale(q.owner,"ice",4,6,8),false);thaw(q);}else if(q.ends>now(q.target)){q.target.setDeltaMovement(Vec3.ZERO);if(q.coffin&&(now(q.owner)%40==0)){frostDamage.set(true);try{hit(q.owner,q.target,scale(q.owner,"ice",1,2,3),false);}finally{frostDamage.set(false);}}if(q.coffin&&q.target instanceof Mob&&now(q.owner)%20==0)crack(q,Math.max(8,q.target.getMaxHealth()*.6f));}else if(now(q.target)-q.last>30)q.amount=Math.max(0,q.amount-1);if(q.amount>0&&q.visual!=null){position(q.visual,q.target.position(),new Vec3(0,0,1),q.target.getBbWidth()*3.2f,q.target.getBbHeight()*1.08f,q.target.getBbWidth()*3.2f);touch(q.visual,q.owner,40);}else if(q.amount==0&&now(q.target)>=q.resist){if(q.visual!=null)q.visual.discard();frost.remove(q.target.getUUID());}}
        for(Visual v:List.copyOf(visuals.values()))if(v.display().isRemoved()||now(v.display())>=v.ends()){v.display().discard();visuals.remove(v.display().getUUID());}
    }
    private static double fieldExtent(Field field, long tick) {
        return Math.min(field.radius, 1 + (tick - field.starts) * 1.5);
    }

    private static boolean onFieldSurface(Field field, LivingEntity target, double extent) {
        Vec3 offset = target.position().subtract(field.center);
        return Math.abs(offset.y) <= TerrainSurface.HEIGHT && offset.horizontalDistanceSqr() <= extent * extent
            && TerrainSurface.nearFloor(target, 1.65);
    }

    private static void tickField(Field field) {
        Player owner = field.owner;
        long tick = now(owner);
        if (!valid(owner, field.level, field.fruit) || tick >= field.ends) {
            removeField(field);
            return;
        }

        double extent = fieldExtent(field, tick);
        int visualRadius = (int)Math.floor(extent);
        if (visualRadius != field.visualRadius || tick % 10 == 0) updateFieldPatches(field, visualRadius);

        long age = tick - field.starts;
        if (field.kind != 5 && age % 20 != 0) return;
        var area = new AABB(field.center, field.center).inflate(extent, TerrainSurface.HEIGHT, extent);
        for (LivingEntity target : field.level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (!enemy(owner, target) || !onFieldSurface(field, target, extent)) continue;
            if (field.kind == 5) {
                if (field.hit.add(target.getUUID())) {
                    applyHit(owner, target, scale(owner, "ice", 2, 3, 4), false);
                    buildFrost(owner, target, 100, scale(owner, "ice", 80, 120, 200), scale(owner, "ice", 40, 60, 80));
                } else if (age % 40 == 0) {
                    buildFrost(owner, target, 15, scale(owner, "ice", 80, 120, 200), scale(owner, "ice", 40, 60, 80));
                }
            } else {
                applyHit(owner, target, scale(owner, "magma", 4, 6, 8), true);
            }
        }
    }
    private static void updateFieldPatches(Field field, int radius) {
        String label = "cb_climate_" + field.kind + "|" + radius + "|" + field.center.x + "|" + field.center.z;
        int minX = (int)Math.floor((field.center.x - radius) / FIELD_PATCH);
        int maxX = (int)Math.floor((field.center.x + radius) / FIELD_PATCH);
        int minZ = (int)Math.floor((field.center.z - radius) / FIELD_PATCH);
        int maxZ = (int)Math.floor((field.center.z + radius) / FIELD_PATCH);
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            int baseX = x * FIELD_PATCH, baseZ = z * FIELD_PATCH;
            double dx = Math.clamp(field.center.x, baseX, baseX + FIELD_PATCH) - field.center.x;
            double dz = Math.clamp(field.center.z, baseZ, baseZ + FIELD_PATCH) - field.center.z;
            if (dx * dx + dz * dz > radius * radius) continue;
            var anchor = new Vec3(baseX + FIELD_PATCH / 2.0, field.center.y, baseZ + FIELD_PATCH / 2.0);
            long key = net.minecraft.world.level.ChunkPos.pack(x, z);
            var visual = field.patches.get(key);
            if (visual == null || visual.isRemoved()) {
                if (!field.level.hasChunkAt(BlockPos.containing(anchor))) continue;
                visual = display(field.owner, anchor, field.kind, field.ends - now(field.owner) + 1);
                if (visual == null) continue;
                ((com.sibcraft.creeperborn.mixin.PunchDisplayAccessor)visual).creeperborn$height(0);
                field.patches.put(key, visual);
                visual.setCustomName(Component.literal(label));
            } else if (radius != field.visualRadius) {
                visual.setCustomName(Component.literal(label));
            }
        }
        field.visualRadius = radius;
    }
    private static Display.BlockDisplay display(Player p,Vec3 at,int kind,long ticks){ServerLevel level=(ServerLevel)p.level();var d=EntityTypes.BLOCK_DISPLAY.create(level,EntitySpawnReason.TRIGGERED);if(d==null)return null;d.addTag("cb_temporary_rock");d.setCustomName(Component.literal("cb_climate_"+kind+((kind==11||kind==16||kind==17||kind==19)?"|"+p.getUUID():"")));d.setCustomNameVisible(false);d.setBlockState(Blocks.STONE.defaultBlockState());var a=(com.sibcraft.creeperborn.mixin.PunchDisplayAccessor)d;a.creeperborn$duration(kind==4||kind==11||kind==16||kind==17||kind==19?2:0);a.creeperborn$positionDuration(kind==4||kind==11||kind==16||kind==17||kind==19?2:0);a.creeperborn$width(256);a.creeperborn$height(80);a.creeperborn$view(6);d.snapTo(at.x,at.y,at.z);if(!level.addFreshEntity(d))return null;visuals.put(d.getUUID(),new Visual(p,d,now(p)+ticks));return d;}
    private static void touch(Display.BlockDisplay d,Player p,long duration){if(d!=null&&visuals.containsKey(d.getUUID()))visuals.put(d.getUUID(),new Visual(p,d,now(p)+duration));}
    private static void position(Display.BlockDisplay d,Vec3 at,Vec3 facing,float x,float y,float z){if(d==null)return;d.snapTo(at.x,at.y,at.z);d.setTransformation(new com.mojang.math.Transformation(new org.joml.Vector3f(),Paw.orientation(facing),new org.joml.Vector3f(x,y,z),new org.joml.Quaternionf()));}
    private static void flash(Player p,Vec3 at,Vec3 facing,float size,int kind,int ticks){var d=display(p,at,kind,ticks);position(d,at,facing,size,size,size);}
    public static void tickVisual(Entity e){if(!(e.level() instanceof ServerLevel)||!(e instanceof Display.BlockDisplay)||e.getCustomName()==null||!e.getCustomName().getString().split("\\|",2)[0].matches("cb_climate_([1-9]|1[0-9])"))return;Visual v=visuals.get(e.getUUID());if(v==null&&e.tickCount>2||v!=null&&now(e)>=v.ends()){e.discard();visuals.remove(e.getUUID());}}
    public static int visualCount(){return visuals.size();}public static int shotCount(){return shots.size();}public static int fieldCount(){return fields.size();}
    public static void tick(MinecraftServer server){for(var p:server.getPlayerList().getPlayers())if(!current(p).isEmpty()||states.containsKey(p.getUUID()))tickPlayer(p);tickEffects();landing.entrySet().removeIf(e->server.overworld().getGameTime()>=e.getValue());for(var p:server.getPlayerList().getPlayers()){State s=states.get(p.getUUID());int flags=(s!=null&&s.slide?1:0)|(s!=null&&s.flying?2:0)|(rooted(p)?4:0)|((s!=null&&s.fruit.equals("magma")?tier(p,"magma"):tier(p,"ice"))<<3)|(s!=null&&s.cloakEnds>now(p)?128:0)|(inIceAge(p)?32:0)|(unlocked(p,"ice")&&!Dark.suppressed(p)&&!WaterRules.suppressed(p)?64:0);if((!Objects.equals(sentFlags.get(p.getUUID()),flags)||now(p)%20==0)&&net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p,ControlPayload.TYPE)){net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p,new ControlPayload(12,(int)Math.round(s==null?0:s.floor*1000)));net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p,new ControlPayload(11,flags));sentFlags.put(p.getUUID(),flags);}}}
    public static void stopOwned(Player p){cancelInput(p);State s=states.remove(p.getUUID());if(s!=null){ageSpeed(p,false);endSlide(s);endCloak(s);}for(Shot q:List.copyOf(shots))if(q.owner==p){if(q.visual!=null)q.visual.discard();shots.remove(q);}for(Field q:List.copyOf(fields))if(q.owner==p)removeField(q);for(Meteor q:List.copyOf(meteors))if(q.owner==p){if(q.visual!=null)q.visual.discard();meteors.remove(q);}for(Frost q:List.copyOf(frost.values()))if(q.owner==p){thaw(q);frost.remove(q.target.getUUID());}for(Visual v:List.copyOf(visuals.values()))if(v.owner()==p){v.display().discard();visuals.remove(v.display().getUUID());}}
    public static void forget(Player p){sentFlags.remove(p.getUUID());stopOwned(p);Frost q=frost.remove(p.getUUID());if(q!=null)thaw(q);}
    static void resetGrace(Player p){landing.remove(p.getUUID());}
    public static void clear(){for(State s:List.copyOf(states.values()))forget(s.owner);for(Frost q:frost.values())thaw(q);frost.clear();for(Visual v:visuals.values())v.display().discard();states.clear();shots.clear();fields.clear();meteors.clear();visuals.clear();landing.clear();moving.clear();elementHit.remove();sentFlags.clear();clearClient();}
    public static String status(Player p,String f){return unlocked(p,f)?(f.equals("ice")?"Ice-Ice":"Magma-Magma")+" tier "+tier(p,f)+"/3 | "+(f.equals("ice")?"Z Spear/Partizan | X Ice Hawk/Ice Age | C Slide/Coffin":"Z Fist/Eruption | X Hound/Meteors | C Field/Cloak"):f+" locked";}
}
