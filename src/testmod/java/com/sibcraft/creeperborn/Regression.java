package com.sibcraft.creeperborn;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Display;
import net.minecraft.world.InteractionHand;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.List;
import java.util.ArrayList;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

public final class Regression implements ModInitializer {
    private MinecraftServer server;
    private int ticks;
    private double y;
    private Player rubberLive;
    private Zombie rubberTarget;
    private int rubberTicks;
    private Zombie slabNormal,slabMaster;
    @Override public void onInitialize() {
        if(Boolean.getBoolean("creeperborn.multiplayer"))return;
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            server = s; Creeperborn.config().naturalCreepers = false; Creeperborn.config().limitSpecialSpawns = false;
            for (int x = -1; x <= 0; x++) for (int z = -1; z <= 2; z++) s.overworld().setChunkForced(x, z, true);
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (server == null || ++ticks < 30) return;
            if (rubberLive != null) {
                try {
                    if (runRubberLive()) { EndgameRegression.run(s); System.out.println("CREEPERBORN_REGRESSION_PASSED"); server=null; s.halt(false); }
                } catch (Throwable error) { error.printStackTrace(); server=null; s.halt(false); }
                return;
            }
            boolean ready = true;
            for (int x = -1; x <= 0; x++) for (int z = -1; z <= 2; z++)
                ready &= s.overworld().areEntitiesActuallyLoadedAndTicking(new net.minecraft.world.level.ChunkPos(x,z));
            if (!ready && ticks < 600) return;
            try { run(s.overworld()); startRubberLive(s.overworld()); }
            catch (Throwable error) { error.printStackTrace(); server=null; s.halt(false); }
        });
    }

    private void checkVortex(ServerLevel level){
        Player caster=player(level);caster.snapTo(-8,y+12,8);
        Zombie inside=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);
        inside.snapTo(1,y+12,8);level.addFreshEntity(inside);
        Zombie outside=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);
        outside.snapTo(3,y+12,8);level.addFreshEntity(outside);
        Vortices v=new Vortices();v.start(caster,1);v.tick();
        check(inside.getDeltaMovement().x<0,"Vortex pulls hostile nine blocks from its fixed center");
        check(outside.getDeltaMovement().lengthSqr()==0,"Normal vortex excludes targets beyond ten blocks");
        inside.setDeltaMovement(0,0,0);v.tick();
        check(inside.getDeltaMovement().x<0,"Vortex applies repeated inward force");
        for(int i=2;i<99;i++)v.tick();
        check(v.activeCount()==1&&inside.getDeltaMovement().x<0,"Vortex keeps swirling through tick 99");
        v.tick();
        check(v.activeCount()==0&&inside.getDeltaMovement().x>0&&inside.getDeltaMovement().y>0,"Vortex launches outward and upward at five seconds");
        for(Element e:Element.values()){Mastery.set(caster,"cb_uses_"+e.key()+"_",40);Mastery.set(caster,"cb_time_"+e.key()+"_",1200);}
        // Unlock tags as well as progress are required for Harmony.
        for(Element e:Element.values())Progress.consume(caster,Relics.heart(e));
        v.start(caster,1);v.tick();
        check(outside.getDeltaMovement().x<0,"Harmony vortex includes hostile eleven blocks away");
        caster.setHealth(0);v.tick();check(v.activeCount()==0,"Caster death cancels vortex");
        inside.discard();outside.discard();v.clear();
    }


    private void checkElementAreasOnTerraces(ServerLevel level) {
        double feet = y + 28;
        double x = -7.5, z = -7.5;
        List<BlockPos> fixture = List.of(
            BlockPos.containing(x, feet - 1, z),
            BlockPos.containing(x + 3, feet + 2, z),
            BlockPos.containing(x, feet - 4, z + 3),
            BlockPos.containing(x - 2, feet + 1, z),
            BlockPos.containing(x - 2, feet, z),
            BlockPos.containing(x - 2, feet - 1, z)
        );
        var previous = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (BlockPos position : fixture) {
            previous.put(position, level.getBlockState(position));
            level.setBlockAndUpdate(position, Blocks.STONE.defaultBlockState());
        }
        try {
            for (Element element : List.of(Element.WATER, Element.FIRE, Element.AIR)) {
                Player caster = player(level);
                caster.snapTo(x, feet, z);
                Mastery.grant(caster, element, 3);
                Progress.select(caster, element);
                if (element == Element.WATER) caster.addItem(new ItemStack(Items.WATER_BUCKET));
                Zombie high = tremorTarget(level, x + 3, feet + 3, z);
                Zombie low = tremorTarget(level, x, feet - 3, z + 3);
                Zombie covered = tremorTarget(level, x - 4, feet, z);
                var abilities = new Abilities();
                try {
                    int slot = element == Element.AIR ? 2 : 1;
                    abilities.move(caster, slot);
                    String move = element.moves[slot];
                    check(caster.hasLineOfSight(high) && caster.hasLineOfSight(low)
                        && !caster.hasLineOfSight(covered), move + " terrace fixture uses a clear route and a separate wall");
                    check(abilities.cast(caster).equals(move + "!"), move + " casts between the terraces");
                    int ticks = element == Element.WATER ? WaterAnimations.GUARD_WINDUP : 1;
                    for (int i = 0; i < ticks; i++) {
                        clock(level, level.getGameTime() + 1);
                        abilities.tick();
                    }
                    boolean pulls = element == Element.AIR;
                    check(high.getHealth() < 200 && low.getHealth() < 200,
                        move + " hits an upper and a lower hostile in a single cast");
                    check((pulls ? -1 : 1) * high.getDeltaMovement().x > 0
                        && (pulls ? -1 : 1) * low.getDeltaMovement().z > 0,
                        move + " applies its horizontal force at both elevations");
                    check(covered.getHealth() == 200 && covered.getDeltaMovement().lengthSqr() == 0,
                        move + " respects full-block cover on level ground");
                } finally {
                    abilities.clear();
                    for (Zombie target : List.of(high, low, covered)) target.discard();
                }
            }
        } finally {
            previous.forEach(level::setBlockAndUpdate);
        }
        System.out.println("CREEPERBORN_ELEMENT_TERRACES_PASSED");
    }

    private void checkAirSteps(ServerLevel level){
        Player p=player(level);AirSteps steps=new AirSteps();
        for(int i=0;i<5;i++)check(steps.use(p,100+i*4),"Five Air Steps available in a burst");
        check(!steps.use(p,120)&&steps.remaining(p,120)==0,"Sixth Air Step blocked");
        check(!steps.use(p,175),"Air Step recharge lasts full three seconds after fifth step");
        check(steps.use(p,176)&&steps.remaining(p,176)==4,"Air Step fully refills at recharge boundary");
        check(steps.remaining(p,236)==5,"Partial burst also refills after three seconds without stepping");
        for(Element e:Element.values())Mastery.grant(p,e,3);
        for(int i=0;i<30;i++)check(steps.use(p,240+i),"All-four mastery permits unlimited Air Steps");
        check(steps.remaining(p,270)==-1,"Mastered Air Step status is unlimited");
        Player routed=player(level);Mastery.grant(routed,Element.AIR,2);Progress.select(routed,Element.AIR);
        Creeperborn.ABILITIES.move(routed,1);
        for(int i=0;i<5;i++)check(Creeperborn.ABILITIES.cast(routed).equals("Air Step!"),"Actual cast accepts five steps");
        routed.setDeltaMovement(0,0,0);
        check(Creeperborn.ABILITIES.cast(routed).startsWith("Air Step recharging")&&routed.getDeltaMovement().lengthSqr()==0,
            "Exhausted Air Step cast does not launch player");
        routed.setOnGround(true);double grounded=EnvironmentPower.strength(routed,Element.AIR);
        routed.setOnGround(false);
        check(grounded==.75&&EnvironmentPower.strength(routed,Element.AIR)==1.25,"Air has enhanced airborne environmental strength");
        Player diving = player(level);
        Mastery.grant(diving,Element.AIR,2);
        Progress.select(diving,Element.AIR);
        diving.setOnGround(false);
        Creeperborn.ABILITIES.move(diving,1);
        for (float pitch : new float[]{-45, 0, 45, 90}) {
            diving.setXRot(pitch);
            check(Creeperborn.ABILITIES.cast(diving).equals("Air Step!")
                && diving.getDeltaMovement().normalize().dot(diving.getLookAngle()) > .9999,
                "Air Step follows the full midair aim at pitch " + pitch);
        }
        Creeperborn.ABILITIES.clear();
    }


    private void checkGuardMaterials(ServerLevel level){
        Player p=player(level);p.snapTo(-10.5,y+14,22.5);
        for (int x = -13; x <= -8; x++) for (int z = 21; z <= 27; z++)
            level.setBlockAndUpdate(new BlockPos(x, (int)y + 13, z), Blocks.STONE.defaultBlockState());
        Rocks rocks=new Rocks();rocks.guard(p,100);
        var area=p.getBoundingBox().inflate(4);
        var walls=level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class,area);
        check(walls.size()==6&&walls.stream().allMatch(d->d.getBlockState().is(Blocks.MUD_BRICKS)),
            "Basic guard raises two rows of three mud-brick panels");
        check(walls.stream().mapToDouble(d -> d.getY()).min().orElseThrow() < p.getY(),
            "Stone Guard begins below the ground surface");
        clock(level, level.getGameTime() + Rocks.RISE_TICKS);
        rocks.tick();
        check(walls.stream().filter(d -> Math.abs(d.getY() - p.getY()) < .01).count() == 3
            && walls.stream().filter(d -> Math.abs(d.getY() - p.getY() - .92) < .01).count() == 3,
            "Stone Guard lower row sits on terrain and the upper row touches it");
        rocks.clear();
        for(Element e:Element.values())Mastery.grant(p,e,3);
        rocks.guard(p,160);
        walls=level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class,area);
        check(walls.size()==6&&walls.stream().allMatch(d->d.getBlockState().is(Blocks.STONE_BRICKS)),
            "All-four mastered guard upgrades to stone bricks");
        check(rocks.guardTicks(p)==160,"Mastered guard retains requested eight-second duration");
        Zombie attacker=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);
        attacker.snapTo(-10,y+14,25);
        check(rocks.blocks(p,attacker.damageSources().mobAttack(attacker)),"Mastered guard blocks frontal hit");
        attacker.snapTo(-10,y+14,19);
        check(!rocks.blocks(p,attacker.damageSources().mobAttack(attacker)),"Mastered guard still allows rear hits");
        rocks.clear();
        attacker.snapTo(-10.5, y + 14, 25.5);
        level.addFreshEntity(attacker);
        Shackles.bind(p, attacker, 80);
        var slabs = level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class, area,
            d -> d.getBlockState().is(Blocks.STONE_SLAB));
        check(slabs.size() == 4 && slabs.stream().allMatch(d -> d.getY() < attacker.getY()),
            "Shackles start below the ground around a real target");
        clock(level, level.getGameTime() + Rocks.RISE_TICKS);
        Shackles.tick();
        check(Shackles.rooted(attacker) && slabs.stream().allMatch(d -> Math.abs(d.getY() - attacker.getY() - .42) < .01),
            "Slabs rise to ankle height while the hostile stays shackled");
        Shackles.forget(p);
        attacker.discard();
    }


    private void checkAirborneShackle(ServerLevel level) {
        Player caster = player(level);
        double floor = y + 8;
        caster.snapTo(9.5, floor + 5, 22.5);
        Zombie airborne = tremorTarget(level, 13.5, floor + 6, 22.5);
        Zombie unsupported = tremorTarget(level, 14.5, floor + 9, 24.5);
        BlockPos support = new BlockPos(13, (int)floor - 1, 22);
        var previous = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (Zombie target : List.of(airborne, unsupported)) {
            var column = target.blockPosition();
            for (int drop = 0; drop <= 48; drop++) {
                BlockPos pos = column.below(drop);
                var block = level.getBlockState(pos);
                if (!block.isAir()) {
                    previous.put(pos, block);
                    level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                }
            }
        }
        level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        Mastery.grant(caster, Element.EARTH, 3);
        Progress.select(caster, Element.EARTH);
        var abilities = new Abilities();
        abilities.move(caster, 2);
        check(abilities.cast(caster).equals("Slab Shackles!") && Shackles.remaining(airborne) == 80
            && Shackles.remaining(unsupported) == 0, "Airborne Shackles bind only where stone can anchor: supported="
                + Shackles.remaining(airborne) + ", unsupported=" + Shackles.remaining(unsupported));

        clock(level, level.getGameTime() + Rocks.RISE_TICKS);
        Shackles.tick();
        var spike = level.getEntitiesOfClass(Display.BlockDisplay.class, airborne.getBoundingBox().inflate(10),
            display -> display.entityTags().contains("cb_shackle_anchor"));
        check(spike.size() == 3 && spike.stream().anyMatch(section -> Math.abs(section.getY() - floor) < .1)
            && spike.stream().anyMatch(section -> section.getY() > floor + 3.5),
            "The multisection spike grows from terrain to the suspended mob");
        level.setBlockAndUpdate(support, Blocks.AIR.defaultBlockState());
        Shackles.tick();
        check(!Shackles.rooted(airborne) && spike.stream().allMatch(Display.BlockDisplay::isRemoved),
            "Removing the spike's floor releases the target and clears the anchor visuals");
        abilities.clear();
        airborne.discard();
        unsupported.discard();
        previous.forEach(level::setBlockAndUpdate);
    }

    private void checkShackleArea(ServerLevel level) {
        Player caster = player(level);
        double feet = y + 22;
        caster.snapTo(.5, feet, 22.5);
        Zombie front = tremorTarget(level, .5, feet + 3, 30.5);
        Zombie rear = tremorTarget(level, .5, feet - 4, 15.5);
        var highShackleFloor = new BlockPos(0, (int)feet + 2, 30);
        var lowShackleFloor = new BlockPos(0, (int)feet - 5, 15);
        level.setBlockAndUpdate(highShackleFloor, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(lowShackleFloor, Blocks.STONE.defaultBlockState());
        Zombie harmonyRange = tremorTarget(level, 15.5, feet, 22.5);
        Zombie outside = tremorTarget(level, .5, feet, 37.625);
        Zombie obstructed = tremorTarget(level, -5.5, feet, 22.5);
        BlockPos cover = new BlockPos(-2, (int)feet + 1, 22);
        BlockPos edgeFloor = new BlockPos(15, (int)feet - 1, 22);
        BlockPos outsideFloor = new BlockPos(0, (int)feet - 1, 37);
        BlockPos coverFloor = new BlockPos(-6, (int)feet - 1, 22);
        for (BlockPos fixture : List.of(cover, edgeFloor, outsideFloor, coverFloor)) {
            level.setBlockAndUpdate(fixture, Blocks.STONE.defaultBlockState());
        }
        Abilities abilities = new Abilities();
        Mastery.grant(caster, Element.EARTH, 3);
        Progress.select(caster, Element.EARTH);
        abilities.move(caster, 2);
        check(abilities.cast(caster).equals("Slab Shackles!") && Shackles.remaining(front) == 80 && Shackles.remaining(rear) == 80,
            "One Slab Shackles cast roots hostiles on both an upper and a lower terrace");
        var mixedHeightSlabs = level.getEntitiesOfClass(Display.BlockDisplay.class, caster.getBoundingBox().inflate(12),
            slab -> slab.getBlockState().is(Blocks.STONE_SLAB));
        check(mixedHeightSlabs.stream().anyMatch(slab -> slab.getY() > feet + 2)
            && mixedHeightSlabs.stream().anyMatch(slab -> slab.getY() < feet - 3),
            "Shackle visuals rise separately at the upper and lower targets' feet");
        check(Shackles.remaining(harmonyRange) == 0 && Shackles.remaining(obstructed) == 0,
            "Mastered Earth respects its area and terrain cover");
        for (Element element : Element.values()) Mastery.grant(caster, element, 3);
        clock(level, level.getGameTime() + 40);
        check(abilities.cast(caster).equals("Slab Shackles!") && Shackles.remaining(harmonyRange) == 234
                && Shackles.remaining(front) == 234 && Shackles.remaining(rear) == 234,
            "Harmony shackles a hostile exactly 15 blocks away and uses the shorter cooldown");
        check(Shackles.remaining(outside) == 0 && Shackles.remaining(obstructed) == 0,
            "Harmony excludes a hostile just beyond 15 blocks and respects terrain cover");
        abilities.clear();
        for (Zombie target : new Zombie[]{front, rear, harmonyRange, outside, obstructed}) target.discard();
        for (BlockPos fixture : List.of(cover, highShackleFloor, lowShackleFloor, edgeFloor, outsideFloor, coverFloor)) {
            level.setBlockAndUpdate(fixture, Blocks.AIR.defaultBlockState());
        }
    }

    private void checkElementCooldowns(ServerLevel level) {
        Abilities abilities = new Abilities();
        for (boolean harmony : new boolean[]{false, true}) {
            for (Element element : Element.values()) {
                Player caster = player(level);
                caster.snapTo(.5, y + 22, 22.5);
                if (harmony) {
                    for (Element mastery : Element.values()) Mastery.grant(caster, mastery, 3);
                } else {
                    Mastery.grant(caster, element, 3);
                }
                Progress.select(caster, element);
                for (int slot = 0; slot < element.cooldowns.length; slot++) {
                    abilities.move(caster, slot);
                    String name = element.moves[slot];
                    int base = element.cooldowns[slot];
                    int wait = harmony ? base / 4 : base;
                    check(abilities.cast(caster).equals(name + "!"), name + " accepts the initial cast");
                    if (wait > 0) {
                        clock(level, level.getGameTime() + wait - 1);
                        check(abilities.cast(caster).startsWith("Cooling down"), name + " rejects the tick before recharge");
                        clock(level, level.getGameTime() + 1);
                    }
                    check(abilities.cast(caster).equals(name + "!"), name + " recharges after " + wait + " ticks");
                }
                abilities.clear();
            }
        }
    }

    private void checkQuietMastery(ServerLevel level){
        int[] sounds={0};
        Player p=new Player(level,new GameProfile(UUID.randomUUID(),"QuietMaster")){
            @Override public GameType gameMode(){return GameType.SURVIVAL;}
            @Override protected void playHurtSound(net.minecraft.world.damagesource.DamageSource source){sounds[0]++;}
        };
        p.snapTo(.5,y+10,.5);p.setHealth(20);
        for(Element e:Element.values())Mastery.grant(p,e,3);
        for(var source:new net.minecraft.world.damagesource.DamageSource[]{
            p.damageSources().lava(),p.damageSources().onFire(),p.damageSources().fall(),p.damageSources().drown(),p.damageSources().freeze()
        }){
            p.damageCooldownTime=0;p.hurtTime=0;p.setDeltaMovement(.1,0,.2);
            var before=p.getDeltaMovement();
            check(!p.hurtServer(level,source,4),"Mastered environmental damage is rejected as an actual hit");
            check(p.getHealth()==20&&p.hurtTime==0&&sounds[0]==0,"Immune hit has no health loss, flinch or hurt sound");
            check(p.getDeltaMovement().equals(before),"Immune hit adds no knockback");
        }
        p.damageCooldownTime=0;
        check(p.hurtServer(level,p.damageSources().generic(),4)&&p.getHealth()<20&&sounds[0]>0,
            "Ordinary nonimmune damage still hurts and makes sound");
        Mastery.grant(p,Element.AIR,2);p.damageCooldownTime=0;int previous=sounds[0];
        check(p.hurtServer(level,p.damageSources().fall(),4)&&sounds[0]>previous,
            "Losing mastery restores normal hurt feedback for fall damage");
        check(Element.EARTH.moves[0].equals("Boulder Smash"),"Earth first move uses Boulder Smash display name");
    }


    private net.minecraft.server.level.ServerPlayer doorPlayer(ServerLevel level,String name){
        var p=new net.minecraft.server.level.ServerPlayer(server,level,new GameProfile(UUID.randomUUID(),name),net.minecraft.server.level.ClientInformation.createDefault()){
            private GameType mode=GameType.SURVIVAL;
            @Override public GameType gameMode(){return mode==null?GameType.SURVIVAL:mode;}
            @Override public boolean setGameMode(GameType value){mode=value;getAbilities().mayfly=value==GameType.SPECTATOR;getAbilities().flying=value==GameType.SPECTATOR;return true;}
            @Override public void onUpdateAbilities(){}
            @Override public boolean isInvulnerableTo(ServerLevel destination,net.minecraft.world.damagesource.DamageSource source){return isSpectator()||isCreative();}
            @Override public void sendOverlayMessage(Component message){}
            @Override public void sendSystemMessage(Component message){}
            @Override public void snapTo(double x,double yy,double z){setPos(x,yy,z);}
            @Override public void teleportTo(double x,double yy,double z){snapTo(x,yy,z);}
            @Override public boolean teleportTo(ServerLevel destination,double x,double yy,double z,java.util.Set<net.minecraft.world.entity.Relative> relative,float yaw,float pitch,boolean resetCamera){
                if(destination!=level)throw new AssertionError("Unexpected test dimension");snapTo(x,yy,z);setYRot(yaw);setXRot(pitch);return true;
            }
        };
        p.snapTo(-10.5,y+20,22.5);p.setHealth(20);p.setYRot(0);p.setXRot(0);return p;
    }
    private void checkDoorFruit(ServerLevel level){
        DoorSpace.clear();DoorFruit.clear();
        for(int x=-14;x<=-2;x++)for(int z=18;z<=35;z++){
            level.setBlockAndUpdate(new BlockPos(x,(int)y+19,z),Blocks.STONE.defaultBlockState());
            for(int dy=20;dy<=23;dy++)level.setBlockAndUpdate(new BlockPos(x,(int)y+dy,z),Blocks.AIR.defaultBlockState());
        }
        var owner=doorPlayer(level,"DoorOwner");var friend=doorPlayer(level,"DoorFriend");friend.snapTo(-9.5,y+20,22.5);
        check(DoorFruit.consume(owner,Relics.doorFruit()),"Door fruit claims and consumes");
        check(DoorFruit.selected(owner)&&CombatNetwork.selection(owner)==5,"G selection distinguishes Door from Rubber");
        check(!Rubber.consume(owner,Relics.fruit()),"Door owner cannot consume a second fruit");
        check(!DoorFruit.consume(friend,Relics.doorFruit()),"A fruit has only one living owner per world");
        check((WaterRules.flags(owner)&1)!=0&&WaterRules.vulnerable(owner),"Door fruit carries the existing water curse");
        FruitClaims.load(server);check(FruitClaims.ownsDoor(owner),"Door ownership survives world claim reload");
        check(DoorFruit.tier(owner)==1&&DoorFruit.cast(owner,1).contains("locked"),"Door progression starts at Passage only");
        DoorFruit.grant(owner,2);check(DoorFruit.tier(owner)==2&&DoorFruit.seconds(owner)==300,"Door tier two uses five-minute progression");
        DoorFruit.grant(owner,3);
        check(DoorSpace.duration(0,false)==400&&DoorSpace.duration(1,false)==120&&DoorSpace.duration(2,false)==600,"Door travel timers match twenty, six and thirty seconds");
        check(DoorSpace.range(0,true)==96&&DoorSpace.range(2,true)==144&&DoorSpace.duration(2,true)==900,"All-four mastery extends time and range by fifty percent");
        check(DoorSpace.admission(false)==100&&DoorSpace.admission(true)==160,"Shared entrance window grows from five to eight seconds");
        check(DoorFruit.cooldown(0)==200&&DoorFruit.cooldown(1)==600&&DoorFruit.cooldown(2)==900,"Door cooldowns are ten, thirty and forty-five seconds");
        var start=owner.position();check(DoorSpace.safe(level,owner,start),"Clear floor is valid Door exit");
        level.setBlockAndUpdate(owner.blockPosition().above(),Blocks.STONE.defaultBlockState());
        check(!DoorSpace.safe(level,owner,start),"Solid head space rejects exit");level.setBlockAndUpdate(owner.blockPosition().above(),Blocks.AIR.defaultBlockState());
        check(!DoorSpace.safe(level,owner,start.add(0,5,0))&&DoorSpace.fits(level,owner,start.add(0,5,0)),"Midair fits a deliberate exit but is not a safe automatic return");
        check(DoorFruit.cast(owner,1).startsWith("Rescue Door!")&&DoorSpace.active(owner)&&owner.isSpectator(),"Rescue immediately enters bounded spectator-backed travel");
        check(owner.entityTags().stream().anyMatch(t->t.startsWith("cb_door_return_")),"Travel saves a persistent recovery snapshot");
        check(DoorFruit.ready(owner,1)==0,"Cooldown does not begin while passage is active");
        owner.snapTo(15,y+20,22.5);DoorSpace.tick(server);
        check(owner.position().distanceTo(start)<.01,"Travel beyond Rescue range returns to last in-range point");
        owner.snapTo(-10.5,y+20,26.5);owner.setYRot(123);owner.setXRot(-22);
        check(DoorSpace.exit(owner).startsWith("Exit opened")&&!DoorSpace.active(owner)&&owner.gameMode()==GameType.SURVIVAL,"Valid exit restores Survival");
        check(owner.getYRot()==123&&owner.getXRot()==-22,"Door exit preserves owner current yaw and pitch");
        owner.setYRot(0);owner.setXRot(0);
        check(DoorFruit.ready(owner,1)==level.getGameTime()+600,"Rescue cooldown starts when passage ends");
        check(owner.entityTags().stream().noneMatch(t->t.startsWith("cb_door_return_")),"Exit removes recovery marker");
        check(DoorFruit.cast(owner,1).contains("recovering"),"Immediate rescue reuse is blocked");
        owner.snapTo(-10.5,y+20,22.5);
        long unusedReady=DoorFruit.ready(owner,0);int unusedUses=DoorFruit.uses(owner);
        check(DoorFruit.cast(owner,0).startsWith("Door opened"),"Normal Passage creates a walk-through entrance");
        check(DoorSpace.exit(owner).equals("Door closed.")&&!DoorSpace.ownsSession(owner),"Unused entrance can be cancelled before walking in");
        check(DoorFruit.ready(owner,0)==unusedReady&&DoorFruit.uses(owner)==unusedUses,"Cancelling unused door spends neither cooldown nor progression use");
        check(DoorFruit.cast(owner,0).startsWith("Door opened"),"Cancelled unused Door can be reopened immediately");
        check(!DoorSpace.active(owner),"Normal Passage does not enter before walking through");
        owner.snapTo(-10.5,y+20,24.2);check(DoorSpace.tryEnter(owner),"Walking into entrance starts travel");
        owner.snapTo(12,y+20,24.2);DoorSpace.tick(server);
        // Normal range is 64, so this location remains in range; unloaded-world bounds may restore the last position.
        DoorSpace.forget(owner);check(!DoorSpace.active(owner)&&!DoorSpace.ownsSession(owner)&&owner.gameMode()==GameType.SURVIVAL,"Disconnect cleanup restores owner state");
        owner.snapTo(-10.5,y+20,22.5);
        check(Rubber.consume(friend,Relics.fruit()),"A different fruit owner can join shared Door travel");
        Rubber.grant(friend,3);friend.getFoodData().setFoodLevel(20);Rubber.cast(friend,2,0);
        check(Rubber.gear(friend)&&friend.getAbilities().mayfly,"Shared passenger begins in Gear flight");
        check(DoorFruit.cast(owner,2).startsWith("Door opened"),"Shared Passage creates entrance");
        owner.snapTo(-10.5,y+20,24.2);check(DoorSpace.tryEnter(owner),"Shared owner enters first");
        friend.snapTo(-10.5,y+20,24.2);check(DoorSpace.tryEnter(friend)&&DoorSpace.active(friend),"Friend voluntarily joins shared entrance");
        check(!Rubber.gear(friend),"Entering shared travel ends temporary Gear flight before snapshot");
        owner.snapTo(-10.5,y+20,28.5);check(DoorSpace.exit(owner).startsWith("Exit opened"),"Owner places group exit");
        check(!DoorSpace.active(owner)&&DoorSpace.active(friend),"Passenger may independently reach the exit");
        friend.snapTo(-10.5,y+20,28.5);friend.setYRot(-75);friend.setXRot(18);DoorSpace.tick(server);
        check(!DoorSpace.active(friend)&&friend.gameMode()==GameType.SURVIVAL&&!friend.getAbilities().mayfly,"Passenger returns to Survival without retaining temporary Gear flight");
        check(friend.getYRot()==-75&&friend.getXRot()==18,"Shared exit preserves each passenger current facing");
        FruitClaims.releaseOnDeath(friend);
        check(!DoorSpace.ownsSession(owner)&&DoorFruit.ready(owner,2)>level.getGameTime(),"Shared cooldown begins after final passenger exits");
        // Simulate a server restart: snapshot recovery must work without the in-memory session.
        ((net.minecraft.world.level.storage.ServerLevelData)level.getLevelData()).setGameTime(level.getGameTime()+601);owner.snapTo(-10.5,y+20,22.5);
        DoorFruit.cast(owner,1);check(DoorSpace.active(owner),"Recovery fixture enters rescue");
        DoorSpace.recover(owner);DoorSpace.forget(owner);
        check(owner.gameMode()==GameType.SURVIVAL&&!DoorSpace.active(owner),"Recovery snapshot restores Survival and safe return");
        ((net.minecraft.world.level.storage.ServerLevelData)level.getLevelData()).setGameTime(level.getGameTime()+601);
        owner.snapTo(-10.5,y+20,22.5);owner.setYRot(0);owner.setXRot(0);var timeoutStart=owner.position();
        DoorFruit.cast(owner,1);owner.snapTo(-8.5,y+21,26.5);owner.setYRot(90);owner.setXRot(35);
        ((net.minecraft.world.level.storage.ServerLevelData)level.getLevelData()).setGameTime(level.getGameTime()+121);
        DoorSpace.tick(server);
        check(!DoorSpace.active(owner)&&owner.gameMode()==GameType.SURVIVAL&&owner.position().distanceTo(timeoutStart)<.01,
            "Rescue timer expiry returns safely to saved entrance, not current indoor position");
        check(owner.getYRot()==0&&owner.getXRot()==0,"Timeout return restores saved entrance facing");
        ((net.minecraft.world.level.storage.ServerLevelData)level.getLevelData()).setGameTime(level.getGameTime()+901);
        owner.snapTo(-10.5,y+20,22.5);DoorFruit.cast(owner,2);owner.snapTo(-10.5,y+20,24.2);DoorSpace.tryEnter(owner);
        friend.snapTo(-10.5,y+20,24.2);DoorSpace.tryEnter(friend);
        owner.snapTo(-8.5,y+21,26.5);friend.snapTo(-7.5,y+21,27.5);
        ((net.minecraft.world.level.storage.ServerLevelData)level.getLevelData()).setGameTime(level.getGameTime()+601);
        DoorSpace.tick(server);
        check(!DoorSpace.active(owner)&&!DoorSpace.active(friend)&&owner.gameMode()==GameType.SURVIVAL&&friend.gameMode()==GameType.SURVIVAL,
            "Shared timer expiry restores both owner and guest without stranding either");
        FruitClaims.releaseOnDeath(owner);
        check(FruitClaims.doorAvailable()&&!DoorFruit.unlocked(owner),"Death releases Door and clears only its fruit progression");
        check(Rubber.consume(friend,Relics.fruit())&&!DoorFruit.consume(friend,Relics.doorFruit()),"Rubber owner also cannot eat Door");
        FruitClaims.releaseOnDeath(friend);DoorSpace.clear();DoorFruit.clear();
    }


    private void checkDangerousDoors(ServerLevel level){
        DoorSpace.clear();DoorFruit.clear();
        var p=doorPlayer(level,"DangerDoor");p.snapTo(-6.5,y+20,22.5);
        check(DoorFruit.consume(p,Relics.doorFruit()),"Dangerous-exit fixture owns Door");DoorFruit.grant(p,3);
        for(var fluid:new net.minecraft.world.level.block.Block[]{Blocks.WATER,Blocks.LAVA}){
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)for(int dy=0;dy<3;dy++)
                level.setBlockAndUpdate(new BlockPos(-7+dx,(int)y+20+dy,29+dz),fluid.defaultBlockState());
            var point=new net.minecraft.world.phys.Vec3(-6.5,y+20,29.5);
            check(DoorSpace.fits(level,p,point)&&!DoorSpace.safe(level,p,point),"Fluid permits deliberate exits but not automatic returns: "+fluid);
            check(DoorSpace.open(p,1).startsWith("Rescue Door!"),"Rescue enters before dangerous exit test");
            p.snapTo(point.x,point.y,point.z);
            check(DoorSpace.exit(p).startsWith("Exit opened")&&!DoorSpace.active(p)&&p.position().distanceTo(point)<.001,
                "Chosen fluid exit uses exact position without rerouting to dry land");
            check(p.gameMode()==GameType.SURVIVAL&&!Mastery.harmony(p),"Dangerous exit restores nonimmune Survival");
            p.damageCooldownTime=0;float before=p.getHealth();
            p.hurtServer(level,fluid==Blocks.LAVA?p.damageSources().lava():p.damageSources().drown(),2);
            check(p.getHealth()<before,"Door exit does not grant lava or drowning immunity");
            p.setHealth(20);p.clearFire();p.snapTo(-6.5,y+20,22.5);
            DoorSpace.clear();
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)for(int dy=0;dy<3;dy++)
                level.setBlockAndUpdate(new BlockPos(-7+dx,(int)y+20+dy,29+dz),Blocks.AIR.defaultBlockState());
        }
        DoorSpace.open(p,1);p.snapTo(-6.5,y+24,24.5);var airborne=p.position();
        check(DoorSpace.exit(p).startsWith("Exit opened")&&p.position().distanceTo(airborne)<.001,"Unsupported air exit stays at chosen height");
        p.damageCooldownTime=0;float before=p.getHealth();p.hurtServer(level,p.damageSources().fall(),4);
        check(p.getHealth()<before,"Door exit does not grant fall immunity");p.setHealth(20);DoorSpace.clear();
        p.snapTo(-6.5,y+20,22.5);DoorSpace.open(p,1);
        p.snapTo(-6.5,y+20,24.5);level.setBlockAndUpdate(p.blockPosition().above(),Blocks.STONE.defaultBlockState());
        check(DoorSpace.exit(p).startsWith("Exit blocked")&&DoorSpace.active(p),"Solid block at head still prevents exit");
        level.setBlockAndUpdate(p.blockPosition().above(),Blocks.AIR.defaultBlockState());DoorSpace.forget(p);DoorSpace.clear();
        p.snapTo(-6.5,y+24,22.5);
        check(DoorSpace.open(p,0).startsWith("Door opened"),"Door entrance can be placed without supporting ground");
        DoorSpace.forget(p);DoorSpace.clear();
        for(var fluid:new net.minecraft.world.level.block.Block[]{Blocks.WATER,Blocks.LAVA}){
            p.snapTo(-6.5,y+20,22.5);
            for(int dz=1;dz<=3;dz++)for(int dy=0;dy<2;dy++)level.setBlockAndUpdate(new BlockPos(-7,(int)y+20+dy,22+dz),fluid.defaultBlockState());
            check(DoorSpace.open(p,0).startsWith("Door opened"),"Door entrance can be placed in fluid: "+fluid);
            DoorSpace.forget(p);DoorSpace.clear();
            for(int dz=1;dz<=3;dz++)for(int dy=0;dy<2;dy++)level.setBlockAndUpdate(new BlockPos(-7,(int)y+20+dy,22+dz),Blocks.AIR.defaultBlockState());
        }
        FruitClaims.releaseOnDeath(p);DoorFruit.clear();
    }
    private void checkTridentCuring(ServerLevel level){
        Player owner=player(level),healer=player(level);
        for(Element e:Element.values()){Mastery.grant(owner,e,1);Mastery.grant(healer,e,1);}
        Villager guard=EntityTypes.VILLAGER.create(level,EntitySpawnReason.EVENT);
        guard.snapTo(-3.5,y+20,32.5);guard.setNoAi(true);guard.setVillagerDataFinalized(true);
        guard.setVillagerData(guard.getVillagerData().withProfession(level.registryAccess(),net.minecraft.world.entity.npc.villager.VillagerProfession.CLERIC));
        guard.setVillagerXp(23);
        var offers=new net.minecraft.world.item.trading.MerchantOffers();
        offers.add(new net.minecraft.world.item.trading.MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.EMERALD,2),new ItemStack(Items.BREAD,3),12,5,.05f));
        guard.setOffers(offers);level.addFreshEntity(guard);
        check(Creeperborn.GUARDIANS.assign(owner,guard,Element.FIRE),"Cure fixture is a Fire guardian");
        BlockPos post=new BlockPos(-4,(int)y+20,32);Creeperborn.GUARDIANS.post(guard,post);
        Progress.select(healer,Element.WATER);
        Zombie infector=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);
        infector.snapTo(-3.5,y+20,34.5);infector.setNoAi(true);
        check(infector.convertVillagerToZombieVillager(level,guard),"Native zombification succeeds");
        var area=new AABB(-5,y+19,31,-2,y+24,34);
        var zombies=level.getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.ZombieVillager.class,area);
        check(zombies.size()==1,"Zombified guardian found");
        var zombie=zombies.getFirst();
        check(Guardians.element(zombie)==Element.FIRE&&zombie.entityTags().contains("cb_owner_"+owner.getUUID()),
            "Native zombification preserves guardian element and owner");
        check(!Creeperborn.GUARDIANS.cure(player(level),zombie),"Trident curing requires all four unlocked elements");
        check(Creeperborn.GUARDIANS.cure(healer,zombie),"Trident instantly performs native zombie-villager cure");
        var restored=level.getEntitiesOfClass(Villager.class,area);
        check(restored.size()==1,"Cured villager found");Villager v=restored.getFirst();
        check(Guardians.element(v)==Element.FIRE&&Guardians.owns(owner,v)&&!Guardians.owns(healer,v),
            "Cure retains original Fire faction and owner rather than healer selected Water");
        check(Creeperborn.GUARDIANS.post(v).equals(post),"Guardian post survives zombification and cure");
        check(v.getVillagerXp()==23&&v.getOffers().size()==1&&v.getOffers().getFirst().getResult().is(Items.BREAD)
            &&v.getOffers().getFirst().getResult().getCount()==3,"Native cure preserves stored experience and trade offers");
        Zombie enemy=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);enemy.snapTo(-3.5,y+20,29.5);enemy.setNoAi(true);level.addFreshEntity(enemy);
        Creeperborn.GUARDIANS.tick();
        check(enemy.getHealth()<enemy.getMaxHealth()&&enemy.isOnFire(),"Restored Fire guardian resumes elemental defense");
        enemy.discard();v.discard();infector.discard();Creeperborn.GUARDIANS.clear();
        var ordinary=EntityTypes.ZOMBIE_VILLAGER.create(level,EntitySpawnReason.EVENT);
        ordinary.snapTo(-3.5,y+20,32.5);ordinary.setNoAi(true);level.addFreshEntity(ordinary);
        check(Creeperborn.GUARDIANS.cure(healer,ordinary),"Trident also cures ordinary zombie villagers");
        var normal=level.getEntitiesOfClass(Villager.class,area);
        check(normal.size()==1&&Guardians.element(normal.getFirst())==null,"Ordinary cure does not invent elemental powers");
        normal.forEach(net.minecraft.world.entity.Entity::discard);
    }
    private void checkExplicitFruitCommands(ServerLevel level){
        var p=doorPlayer(level,"FruitCommands");
        CommandChecks.execute(server, p.createCommandSourceStack().withPermission(net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS), "creeperborn testfruit");
        check(count(p,"fruit:rubber")==0&&count(p,"fruit:door")==0,"Bare testfruit command grants no default fruit");
        CommandChecks.execute(server, p.createCommandSourceStack().withPermission(net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS), "creeperborn testfruit rubber");
        CommandChecks.execute(server, p.createCommandSourceStack().withPermission(net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS), "creeperborn testfruit door");
        CommandChecks.execute(server, p.createCommandSourceStack().withPermission(net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS), "creeperborn testfruit phoenix");
        check(count(p,"fruit:rubber")==1&&count(p,"fruit:door")==1&&count(p,"fruit:phoenix")==1,"Explicit fruit commands grant requested fruit only");
        var source=p.createCommandSourceStack().withPermission(net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS);
        check(CommandChecks.execute(server, source, "creeperborn fruitmastery 3")==0,"Generic mastery refuses to grant an uneaten fruit");
        for(int fruit=0;fruit<4;fruit++){
            check(fruit==0?Rubber.consume(p,Relics.fruit()):fruit==1?DoorFruit.consume(p,Relics.doorFruit()):fruit==2?Phoenix.consume(p,Relics.phoenixFruit()):Lightning.consume(p,Relics.lightningFruit()),"Command test eats its own fruit");
            for(int tier:new int[]{2,3,1}){
                check(CommandChecks.execute(server, source, "creeperborn fruitmastery "+tier)==1,"Generic fruitmastery accepts tier");
                check((fruit==0?Rubber.tier(p):fruit==1?DoorFruit.tier(p):fruit==2?Phoenix.tier(p):Lightning.tier(p))==tier,"Generic mastery applies to the owned fruit");
            }
            FruitClaims.releaseOnDeath(p);
        }
    }


    private void clock(ServerLevel level,long time){((net.minecraft.world.level.storage.ServerLevelData)level.getLevelData()).setGameTime(time);}
    private void checkPhoenixTalonForm(ServerLevel level,Player p,int range){
        check(Phoenix.talonRange(p)==range,"Talon range follows active Phoenix form");
        Zombie target=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);
        target.setNoAi(true);target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
        target.snapTo(p.getX(),p.getY(),p.getZ()+range-1);level.addFreshEntity(target);
        clock(level,level.getGameTime()+101);
        check(Phoenix.cast(p,0,0).equals("Phoenix Talon!")&&Math.abs(target.getHealth()-14)<.001,"Transformed Talon hits near boosted reach without increasing damage");
        target.snapTo(p.getX(),p.getY(),p.getZ()+range+1);target.setHealth(20);target.damageCooldownTime=0;
        clock(level,level.getGameTime()+21);Phoenix.cast(p,0,0);
        check(target.getHealth()==20,"Transformed Talon cannot exceed its own range cap");
        target.discard();
    }
    private void checkPhoenixMarker(ServerLevel level,Player p,boolean hidden){
        try{
            var field=net.minecraft.world.entity.Entity.class.getDeclaredField("firstTick");field.setAccessible(true);field.setBoolean(p,false);
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
        var viewer=doorPlayer(level,"PhoenixViewer");viewer.snapTo(p.getX()+2,p.getY(),p.getZ());
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.WAYPOINT_TRANSMIT_RANGE).setBaseValue(128);
        viewer.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.WAYPOINT_RECEIVE_RANGE).setBaseValue(128);
        check(p.makeWaypointConnectionWith(viewer).isEmpty()==hidden,"Locator marker follows full Phoenix form only");
    }
    private void checkPhoenix(ServerLevel level){
        Phoenix.clear();FruitCreepers.clear();
        Player p=player(level);p.snapTo(-12.5,y+20,20.5);p.setYRot(0);p.setXRot(0);
        check(Phoenix.consume(p,Relics.phoenixFruit())&&Phoenix.tier(p)==1,"Phoenix fruit unlocks independently at tier one");
        check(CombatNetwork.selection(p)==6&&!Rubber.consume(p,Relics.fruit())&&!DoorFruit.consume(p,Relics.doorFruit()),"Phoenix selection and one-fruit cap");
        FruitClaims.load(server);check(Phoenix.unlocked(p),"Phoenix ownership persists across claim reload");
        check((WaterRules.flags(p)&1)!=0&&WaterRules.vulnerable(p),"Phoenix inherits the fruit water curse");
        check(Phoenix.cast(p,1,0).contains("needs")&&Phoenix.cast(p,1,8).contains("needs"),"Mastery gates partial and full flight");
        Zombie target=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);target.snapTo(-12.5,y+20,24.5);target.setNoAi(true);
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);level.addFreshEntity(target);
        check(Phoenix.cast(p,0,0).equals("Phoenix Talon!")&&Math.abs(target.getHealth()-14)<.001,"Talon deals six damage to an aimed hostile");
        check(Phoenix.uses(p)==1&&Phoenix.cast(p,0,0).contains("recovering"),"Successful Talon credits mastery and observes cooldown");
        target.snapTo(-12.5,y+20,29.5);target.setHealth(20);target.damageCooldownTime=0;clock(level,level.getGameTime()+21);
        Phoenix.cast(p,0,0);check(Math.abs(target.getHealth()-14)<.001,"Talon reaches hostile nine blocks away");
        target.snapTo(-12.5,y+20,31.5);target.setHealth(20);target.damageCooldownTime=0;clock(level,level.getGameTime()+21);
        Phoenix.cast(p,0,0);check(target.getHealth()==20,"Talon excludes hostile beyond ten blocks");
        target.snapTo(-12.5,y+20,29.5);
        for(int dy=20;dy<=22;dy++)level.setBlockAndUpdate(new BlockPos(-13,(int)y+dy,25),Blocks.STONE.defaultBlockState());
        clock(level,level.getGameTime()+21);Phoenix.cast(p,0,0);
        check(target.getHealth()==20,"Longer Talon still cannot attack through a wall");
        for(int dy=20;dy<=22;dy++)level.setBlockAndUpdate(new BlockPos(-13,(int)y+dy,25),Blocks.AIR.defaultBlockState());
        target.snapTo(-12.5,y+20,24.5);
        target.setHealth(20);target.damageCooldownTime=0;clock(level,level.getGameTime()+21);
        Phoenix.cast(p,0,8);
        for(int i=0;i<8;i++){clock(level,level.getGameTime()+1);Phoenix.tickPlayer(p);p.move(net.minecraft.world.entity.MoverType.SELF,p.getDeltaMovement());}
        check(target.getHealth()<20,"Swept Phoenix Dive hits a hostile along movement path");
        p.snapTo(-12.5,y+20,20.5);target.setHealth(20);target.damageCooldownTime=0;clock(level,level.getGameTime()+101);
        for(int dy=20;dy<=22;dy++)level.setBlockAndUpdate(new BlockPos(-13,(int)y+dy,22),Blocks.STONE.defaultBlockState());
        Phoenix.cast(p,0,8);
        for(int i=0;i<8;i++){clock(level,level.getGameTime()+1);Phoenix.tickPlayer(p);p.move(net.minecraft.world.entity.MoverType.SELF,p.getDeltaMovement());}
        check(target.getHealth()==20,"Solid wall stops Phoenix Dive before a hostile");
        for(int dy=20;dy<=22;dy++)level.setBlockAndUpdate(new BlockPos(-13,(int)y+dy,22),Blocks.AIR.defaultBlockState());
        target.discard();p.snapTo(-12.5,y+20,20.5);
        Phoenix.grant(p,2);check(Phoenix.cast(p,1,0).startsWith("Wing Flight!")&&Phoenix.wing(p)&&p.getAbilities().flying,"Tap X grants wing flight at tier two");
        checkPhoenixMarker(level,p,false);
        checkPhoenixTalonForm(level,p,15);
        clock(level,level.getGameTime()+601);Phoenix.tickPlayer(p);
        check(!Phoenix.wing(p)&&!p.getAbilities().mayfly&&!p.getAbilities().flying,"Thirty-second flight expires and restores permissions");
        check(Phoenix.talonRange(p)==10,"Ending flight restores normal Talon reach");
        check(Phoenix.cast(p,1,0).contains("recovering"),"Wing Flight has five-second recovery");
        Phoenix.grant(p,3);p.getFoodData().setFoodLevel(20);
        check(Phoenix.cast(p,1,8).startsWith("Phoenix Form!")&&Phoenix.form(p),"Hold X activates full Phoenix form at tier three");
        checkPhoenixMarker(level,p,true);
        checkPhoenixTalonForm(level,p,20);
        check(Phoenix.damage(p,p.damageSources().generic(),10)==5,"Normal form reduces ordinary damage by half");
        p.damageCooldownTime=0;p.setHealth(20);p.hurtServer(level,p.damageSources().generic(),4);
        check(Math.abs(p.getHealth()-18)<.001,"Native damage path applies normal-form mitigation");
        check(Phoenix.immune(p,p.damageSources().lava())&&Phoenix.immune(p,p.damageSources().fall()),"Phoenix grants fire and fall immunity without elemental mastery");
        check(!Phoenix.revive(p,p.damageSources().fellOutOfWorld())&&!Phoenix.spent(p),"Void bypasses revival without consuming it");
        p.setHealth(10);clock(level,(level.getGameTime()/40+1)*40);Phoenix.tickPlayer(p);
        check(Math.abs(p.getHealth()-11)<.001,"Phoenix Form passively heals half a heart every two seconds");
        Villager near=EntityTypes.VILLAGER.create(level,EntitySpawnReason.EVENT),far=EntityTypes.VILLAGER.create(level,EntitySpawnReason.EVENT);
        near.snapTo(-12.5,y+20,29);far.snapTo(-12.5,y+20,32);near.setNoAi(true);far.setNoAi(true);near.setHealth(10);far.setHealth(10);level.addFreshEntity(near);level.addFreshEntity(far);
        p.setHealth(10);Phoenix.press(p,2);clock(level,level.getGameTime()+1);Phoenix.release(p,2);
        check(Phoenix.healing(p),"Tap C toggles Healing Flames on without holding");
        clock(level,(level.getGameTime()/40+1)*40);Phoenix.tickPlayer(p);
        check(Phoenix.healing(p)&&Math.abs(p.getHealth()-12)<.001,"Channel healing replaces rather than stacks passive self healing");
        check(Math.abs(near.getHealth()-12)<.001&&far.getHealth()==10,"Healing Flames reaches ten-block radius only");
        Phoenix.press(p,2);clock(level,level.getGameTime()+40);Phoenix.heartbeat(p);Phoenix.tickPlayer(p);
        check(Phoenix.blessings()==1,"Holding C applies a timed blessing to nearby allies");
        Phoenix.release(p,2);
        near.setHealth(10);near.snapTo(-12.5,y+20,34);
        clock(level,level.getGameTime()+40);Phoenix.tickBlessings();
        check(Math.abs(near.getHealth()-11.5)<.001,"Blessing follows allies beyond the circle at seventy-five percent healing strength");
        near.snapTo(-12.5,y+20,29);near.setHealth(10);p.setHealth(20);
        clock(level,(level.getGameTime()/40+1)*40);Phoenix.tickPlayer(p);Phoenix.tickBlessings();
        check(Math.abs(near.getHealth()-12)<.001,"Circle healing and lingering blessing do not stack");
        check(Phoenix.cast(p,2,0).contains("stopped")&&!Phoenix.healing(p),"Second C tap stops Healing Flames");
        Phoenix.cancelInput(p);near.discard();far.discard();
        Mastery.set(p,"cb_phoenix_fuel_",0);p.getFoodData().setFoodLevel(20);
        for(int i=0;i<60;i++){clock(level,(level.getGameTime()/20+1)*20);Phoenix.tickPlayer(p);}
        check(p.getFoodData().getFoodLevel()==19,"Flight consumes half a hunger icon per minute of active flight");
        clock(level,level.getGameTime()+601);Phoenix.tickPlayer(p);
        check(!Phoenix.form(p)&&Phoenix.cast(p,1,8).contains("recovering"),"Normal full form stops at ninety seconds and starts thirty-second recovery");
        for(Element e:Element.values())Mastery.grant(p,e,3);
        clock(level,level.getGameTime()+601);p.getFoodData().setFoodLevel(20);Phoenix.cast(p,1,8);
        clock(level,level.getGameTime()+18000);Phoenix.tickPlayer(p);
        check(Phoenix.form(p),"All-four mastered Phoenix Form has no duration cap");
        p.setHealth(20);p.damageCooldownTime=0;p.hurtTime=0;
        check(!p.hurtServer(level,p.damageSources().generic(),100)&&p.getHealth()==20&&p.hurtTime==0,"Attacks pass through all-four mastered Phoenix Form without hurt feedback");
        check(!Phoenix.immune(p,p.damageSources().genericKill()),"Even mastered Phoenix does not block kill command");
        Player attacker=player(level);p.damageCooldownTime=0;p.setHealth(20);
        check(!p.hurtServer(level,p.damageSources().playerAttack(attacker),4)&&p.getHealth()==20,"Unmastered player cannot pierce mastered Phoenix immunity");
        for(Element e:Element.values())Mastery.grant(attacker,e,3);
        p.damageCooldownTime=0;
        check(p.hurtServer(level,p.damageSources().playerAttack(attacker),4)&&Math.abs(p.getHealth()-18)<.001,"All-four master melee pierces full Phoenix immunity at half damage");
        var arrow=EntityTypes.ARROW.create(level,EntitySpawnReason.EVENT);arrow.setOwner(attacker);
        p.damageCooldownTime=0;p.hurtServer(level,p.damageSources().arrow(arrow,attacker),4);
        check(Math.abs(p.getHealth()-16)<.001,"Projectile inherits its owner's all-four mastery");
        Mastery.grant(attacker,Element.EARTH,2);p.damageCooldownTime=0;
        check(!p.hurtServer(level,p.damageSources().arrow(arrow,attacker),4)&&Math.abs(p.getHealth()-16)<.001,"Losing a mastery immediately removes projectile bypass");
        arrow.discard();

        Mastery.grant(attacker,Element.EARTH,3);p.damageCooldownTime=0;
        p.hurtServer(level,p.damageSources().playerAttack(attacker),100);
        check(p.isAlive()&&Math.abs(p.getHealth()-10)<.001&&Phoenix.spent(p)&&Phoenix.unlocked(p),"Native fatal hit triggers one resurrection at half health without losing fruit");
        check(!Phoenix.form(p)&&!p.getAbilities().mayfly&&Phoenix.recovery(p)==300&&Phoenix.strength(p)==.5,"Rebirth ends form and starts five active minutes at half strength");
        check(Phoenix.immune(p,p.damageSources().generic()),"Rebirth grants three-second protection");
        checkPhoenixMarker(level,p,false);
        Mastery.grant(p,Element.EARTH,2);
        Phoenix.forget(p);FruitClaims.load(server);
        check(Phoenix.spent(p)&&Phoenix.recovery(p)==300&&Phoenix.strength(p)==.5,"Logout/reload cannot reset revival or skip recovery");
        for(int i=0;i<6;i++){p.snapTo(p.getX()+.3,p.getY(),p.getZ());clock(level,(level.getGameTime()/20+1)*20);Phoenix.tickPlayer(p);}
        check(Phoenix.recovery(p)<300&&Phoenix.recovery(p)>290,"Recovery decreases only with active online play");
        Mastery.set(p,"cb_phoenix_recovery_",0);check(Phoenix.spent(p)&&Phoenix.strength(p)==1,"Recovery restores strength without recharging resurrection");
        clock(level,level.getGameTime()+601);p.getFoodData().setFoodLevel(20);p.setHealth(20);Phoenix.cast(p,1,8);
        p.damageCooldownTime=0;p.hurtServer(level,p.damageSources().generic(),100);
        check(!p.isAlive()&&FruitClaims.phoenixAvailable()&&!Phoenix.unlocked(p),"Second fatal hit causes real death and releases Phoenix");
        check(Progress.unlocked(p,Element.AIR),"Actual fruit death preserves elemental progress");
        Player next=player(level);check(Phoenix.consume(next,Relics.phoenixFruit()),"Phoenix can be eaten by next owner after death");Phoenix.grant(next,3);Phoenix.cast(next,1,8);
        next.damageCooldownTime=0;next.hurtServer(level,next.damageSources().genericKill(),1000);
        check(!next.isAlive()&&FruitClaims.phoenixAvailable(),"Native kill bypasses fresh Phoenix resurrection");
        Phoenix.clear();FruitCreepers.clear();
    }

    private Player player(ServerLevel level) { return player(level,UUID.randomUUID()); }
    private Player player(ServerLevel level,UUID id) {
        Player p = new Player(level, new GameProfile(id, "BenderTest")) {
            @Override public GameType gameMode() { return GameType.SURVIVAL; }
        };
        p.snapTo(.5, y, .5); p.setHealth(20); p.setYRot(0); p.setXRot(0); return p;
    }
    private void checkLightning(ServerLevel level){
        Lightning.clear();FruitCreepers.clear();
        Player p=player(level);p.snapTo(-12.5,y+26,8.5);p.setYRot(0);p.setXRot(0);
        check(Lightning.consume(p,Relics.lightningFruit())&&Lightning.tier(p)==1,"Lightning fruit unlocks tier one");
        check(CombatNetwork.selection(p)==7&&WaterRules.vulnerable(p),"Lightning uses fruit controls and inherits the water curse");
        check(!Phoenix.consume(p,Relics.phoenixFruit())&&!Lightning.consume(player(level),Relics.lightningFruit()),"Lightning obeys personal and world ownership limits");
        FruitClaims.load(server);check(Lightning.unlocked(p),"Lightning claim persists across reload");
        check(Lightning.cast(p,1,0).contains("needs")&&Lightning.cast(p,2,7).contains("needs"),"Movement and Storm are mastery gated");
        Zombie target=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT),chain=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);
        target.snapTo(-12.5,y+26,20.5);chain.snapTo(-10.5,y+26,21.5);
        for(Zombie e:new Zombie[]{target,chain}){e.setNoAi(true);e.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);level.addFreshEntity(e);}
        check(Lightning.cast(p,0,0).equals("Lightning Bolt!")&&Math.abs(target.getHealth()-12)<.001,"Aimed bolt reaches twelve blocks and deals eight damage");
        check(Math.abs(chain.getHealth()-16)<.001&&Lightning.uses(p)==1,"Lightning chains at half damage and credits one successful cast");
        check(Lightning.cast(p,0,0).contains("recovering"),"Bolt cooldown is enforced");
        check(LightningBolts.activeCount()==2,"Tap bolt and chained hit create visible lightning arcs");
        var boltDisplays=level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class,p.getBoundingBox().inflate(32)).stream()
            .filter(d->d.getCustomName()!=null&&LightningBolts.variant(d.getCustomName().getString())>=0).toList();
        check(boltDisplays.size()==2&&boltDisplays.stream().noneMatch(net.minecraft.world.entity.Entity::shouldBeSaved),"Bolt displays are temporary and excluded from world saves");
        check(boltDisplays.stream().anyMatch(d->d.position().distanceToSqr(LightningBolts.hand(p))<.0001),"Primary bolt originates at the casting hand");
        for(int i=0;i<6;i++)LightningBolts.tick();
        check(LightningBolts.activeCount()==0,"Bolt visual expires after six ticks");
        clock(level,level.getGameTime()+9);check(Lightning.cast(p,0,0).contains("recovering"),"Tap Z still recovers before half a second");
        clock(level,level.getGameTime()+1);target.damageCooldownTime=0;
        check(Lightning.cast(p,0,0).equals("Lightning Bolt!"),"Tap Z recovers at half a second");

        target.setHealth(20);chain.setHealth(20);target.damageCooldownTime=chain.damageCooldownTime=0;
        clock(level,level.getGameTime()+21);
        for(int dy=26;dy<=28;dy++)level.setBlockAndUpdate(new BlockPos(-13,(int)y+dy,15),Blocks.STONE.defaultBlockState());
        Lightning.cast(p,0,0);check(target.getHealth()==20&&chain.getHealth()==20,"Walls block initial lightning targeting");
        for(int dy=26;dy<=28;dy++)level.setBlockAndUpdate(new BlockPos(-13,(int)y+dy,15),Blocks.AIR.defaultBlockState());
        clock(level,level.getGameTime()+21);Lightning.press(p,0);clock(level,level.getGameTime()+159);Lightning.release(p,0);
        check(target.getHealth()==20,"Judgment released before eight seconds cancels without damage");
        Lightning.press(p,0);clock(level,level.getGameTime()+160);Lightning.heartbeat(p);Lightning.tickPlayer(p);Lightning.release(p,0);
        check(!target.isAlive()&&!chain.isAlive(),"Eight-second charged strike hits its target and impact area");
        check(!level.getBlockState(new BlockPos(-13,(int)y+26,20)).is(Blocks.FIRE),"Lightning attack does not set terrain on fire");
        target.discard();chain.discard();
        Lightning.grant(p,2);
        for(int dy=26;dy<=28;dy++)level.setBlockAndUpdate(new BlockPos(-13,(int)y+dy,12),Blocks.STONE.defaultBlockState());
        check(Lightning.flashDestination(p,20).z<11.8,"Flash Step checks full body clearance before a wall");
        check(Lightning.cast(p,1,0).startsWith("Flash Step!")&&p.getZ()<11.8&&p.getZ()>8.5,"Flash Step moves to the last clear position");
        check(Lightning.flashCharges(p)==2,"One Flash Step spends one of three normal charges");
        check(LightningBolts.wakeCount()==2,"Flash Step creates a branching wake along the completed jump");
        p.snapTo(-12.5,y+26,11.65);
        check(Lightning.cast(p,1,0).startsWith("No clear space")&&LightningBolts.wakeCount()==2&&Lightning.flashCharges(p)==2,
            "Blocked Flash Step adds no wake and spends no charge");
        for(int i=0;i<LightningBolts.WAKE_TICKS;i++)LightningBolts.tick();
        check(LightningBolts.wakeCount()==0,"Flash Step wake expires after eight ticks");
        for(int dy=26;dy<=28;dy++)level.setBlockAndUpdate(new BlockPos(-13,(int)y+dy,12),Blocks.AIR.defaultBlockState());
        p.snapTo(-12.5,y+26,8.5);Lightning.press(p,1);clock(level,level.getGameTime()+7);Lightning.heartbeat(p);Lightning.tickPlayer(p);
        check(p.getDeltaMovement().z>1,"Held X starts fast forward Lightning Rush");
        check(LightningBolts.wakeCount()==0,"Rush starts without drawing a trail before the player moves");
        p.snapTo(-12.5,y+26,9.9);clock(level,level.getGameTime()+2);Lightning.heartbeat(p);Lightning.tickPlayer(p);
        check(LightningBolts.wakeCount()==1,"Rush leaves a streak along the player's actual movement");
        Lightning.release(p,1);check(p.getDeltaMovement().lengthSqr()==0,"Releasing Rush stops its movement immediately");
        for(int i=0;i<LightningBolts.WAKE_TICKS;i++)LightningBolts.tick();
        p.snapTo(-12.5,y+26,10.5);Lightning.tickPlayer(p);
        check(LightningBolts.wakeCount()==0,"Ordinary movement after Rush produces no wake");
        check(Lightning.ready(p,"rush")>level.getGameTime(),"Releasing Rush starts recovery");
        Lightning.grant(p,3);p.getFoodData().setFoodLevel(20);
        check(Lightning.cast(p,2,7).startsWith("Storm Form!")&&Lightning.storm(p)&&p.getAbilities().flying,"Storm Form grants flight at tier three");
        check(Lightning.duration(p)==1200&&Lightning.damage(p,p.damageSources().generic(),10)==5,"Unmastered Storm lasts sixty seconds and halves damage");
        target=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);target.snapTo(-12.5,y+26,30.5);target.setNoAi(true);
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);target.setHealth(100);level.addFreshEntity(target);
        clock(level,level.getGameTime()+301);Lightning.cast(p,0,0);
        check(Math.abs(target.getHealth()-86)<.001,"Storm aims powerful fourteen-damage strikes over twenty blocks");
        Lightning.end(p);check(!p.getAbilities().mayfly&&!p.getAbilities().flying,"Ending Storm restores original flight permissions");
        for(Element element:Element.values())Mastery.grant(p,element,3);
        clock(level,level.getGameTime()+901);Lightning.cast(p,2,7);
        check(Lightning.duration(p)==1800&&Lightning.storm(p),"All-four mastery extends Storm to ninety seconds");
        target.setHealth(100);target.damageCooldownTime=0;Lightning.cast(p,0,0);
        check(Math.abs(target.getHealth()-82.5)<.001,"Mastered Storm boosts strike damage by twenty-five percent");
        p.setHealth(20);p.damageCooldownTime=0;
        check(!p.hurtServer(level,p.damageSources().generic(),4)&&p.getHealth()==20,"Ordinary attacks pass through mastered Storm");
        Player attacker=player(level);for(Element element:Element.values())Mastery.grant(attacker,element,3);
        p.damageCooldownTime=0;p.hurtServer(level,p.damageSources().playerAttack(attacker),4);
        check(Math.abs(p.getHealth()-18)<.001,"All-four master can hurt Storm at half damage");
        Lightning.forget(p);FruitClaims.load(server);
        check(Lightning.unlocked(p)&&Lightning.tier(p)==3&&!p.getAbilities().mayfly&&Lightning.ready(p,"storm")>level.getGameTime(),"Logout keeps ownership/mastery and recovery without leaked flight");
        Mastery.grant(p,Element.EARTH,2);clock(level,level.getGameTime()+901);p.getFoodData().setFoodLevel(20);Lightning.cast(p,2,7);
        clock(level,level.getGameTime()+1201);Lightning.tickPlayer(p);
        check(!Lightning.storm(p)&&!p.getAbilities().mayfly,"Unmastered Storm expires at sixty seconds");
        clock(level,level.getGameTime()+901);p.getFoodData().setFoodLevel(20);Lightning.cast(p,2,7);
        level.setBlockAndUpdate(p.blockPosition().above(),Blocks.WATER.defaultBlockState());
        check(WaterRules.suppressed(p),"Lightning water curse returns without all-four mastery");
        WaterRules.apply(p);check(!Lightning.storm(p)&&!p.getAbilities().mayfly,"Submersion ends Storm and restores flight");
        level.setBlockAndUpdate(p.blockPosition().above(),Blocks.AIR.defaultBlockState());
        p.damageCooldownTime=0;p.hurtServer(level,p.damageSources().genericKill(),1000);
        check(!p.isAlive()&&FruitClaims.lightningAvailable()&&!Lightning.unlocked(p),"Actual death releases Lightning and clears its powers");
        check(Progress.unlocked(p,Element.AIR),"Lightning death preserves elemental progression");
        target.discard();Lightning.clear();
    }

    private void holdJudgment(ServerLevel level,Player p,int ticks){
        Lightning.press(p,0);
        for(int i=1;i<=ticks;i++){
            clock(level,level.getGameTime()+1);
            if(i%4==0)Lightning.heartbeat(p);
            Lightning.press(p,0); // Repeated key-downs cannot restart a held charge.
            Lightning.tickPlayer(p);
        }
    }
    private void checkLightningChargeAndFlashes(ServerLevel level){
        Lightning.clear();Player p=player(level);p.snapTo(-12.5,y+28,8.5);p.setYRot(0);p.setXRot(0);
        check(Lightning.consume(p,Relics.lightningFruit()),"Fresh owner obtains Lightning for charge tests");
        p.setHealth(6);p.getFoodData().setFoodLevel(0);
        Zombie target=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);target.snapTo(-12.5,y+28,20.5);target.setNoAi(true);
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);target.setHealth(100);level.addFreshEntity(target);
        holdJudgment(level,p,159);
        check(Lightning.chargeTicks(p)==159,"Low health and empty hunger do not reset normal Judgment charge");
        Lightning.release(p,0);check(target.getHealth()==100,"Judgment still cannot fire one tick early");
        holdJudgment(level,p,160);check(Lightning.chargeTicks(p)==160,"Normal Judgment reaches full charge with repeated key-downs");
        Lightning.release(p,0);check(Math.abs(target.getHealth()-76)<.001,"Low-health hungry caster can fire normal Judgment");
        clock(level,level.getGameTime()+301);Lightning.press(p,0);clock(level,level.getGameTime()+16);Lightning.tickPlayer(p);
        check(Lightning.chargeTicks(p)==0,"Missing heartbeat still cancels stale held input");
        p.getFoodData().setFoodLevel(20);Lightning.grant(p,3);
        check(Lightning.cast(p,2,7).startsWith("Storm Form!"),"Low health does not block Storm Form");
        target.setHealth(100);target.damageCooldownTime=0;
        holdJudgment(level,p,160);Lightning.release(p,0);
        check(Math.abs(target.getHealth()-60)<.001,"Storm Judgment retains its eight-second charge and damage");
        Lightning.end(p);p.getFoodData().setFoodLevel(20);
        check(Lightning.flashCapacity(p)==3&&Lightning.flashCharges(p)==3,"Normal Flash Step starts with three charges");
        for(int i=0;i<3;i++){
            p.snapTo(-12.5,y+28,8.5);check(Lightning.cast(p,1,0).startsWith("Flash Step!"),"Normal player chains three Flash Steps without delay");
        }
        check(Lightning.flashCharges(p)==0&&Lightning.cast(p,1,0).contains("recovering"),"Fourth normal jump waits for recharge");
        clock(level,level.getGameTime()+59);check(Lightning.flashCharges(p)==0,"Flash charge refill takes three full seconds");
        clock(level,level.getGameTime()+1);check(Lightning.flashCharges(p)==3,"All normal charges refill after three seconds without jumping");
        for(Element element:Element.values())Mastery.grant(p,element,3);
        check(Lightning.flashCapacity(p)==5&&Lightning.flashCharges(p)==5,"All-four mastery grants five Flash Step charges");
        for(int i=0;i<5;i++){
            p.snapTo(-12.5,y+28,8.5);check(Lightning.cast(p,1,0).startsWith("Flash Step!"),"Master chains five jumps");
        }
        check(Lightning.flashCharges(p)==0,"Sixth mastered jump is unavailable");
        Lightning.forget(p);FruitClaims.load(server);check(Lightning.flashCharges(p)==0,"Logout cannot reset spent Flash Step charges");
        clock(level,level.getGameTime()+60);check(Lightning.flashCharges(p)==5,"Mastered Flash Step refills five charges");
        Mastery.grant(p,Element.EARTH,2);check(Lightning.flashCapacity(p)==3&&Lightning.flashCharges(p)==3,"Losing all-four mastery restores normal charge capacity");
        check(LightningBolts.variant("cb_lightning_bolt|6|20")==6&&LightningBolts.variant("cb_lightning_bolt|7|20")==-1,
            "Wake frames are accepted within their declared range");
        check(LightningBolts.variant("cb_lightning_bolt|2|30")==2&&LightningBolts.variant("cb_lightning_bolt|0|NaN")==-1,"Bolt metadata rejects invalid ray lengths");
        target.discard();FruitClaims.releaseOnDeath(p);Lightning.clear();
    }

    private void checkStaticField(ServerLevel level) {
        Player caster = player(level);
        double floorY = y + 31;
        caster.snapTo(-12.5, floorY, 8.5);
        for (int x = -17; x <= -8; x++) {
            for (int z = 4; z <= 13; z++) {
                level.setBlockAndUpdate(new BlockPos(x, (int)floorY - 1, z), Blocks.STONE.defaultBlockState());
            }
        }
        check(Lightning.consume(caster, Relics.lightningFruit()), "Static Field fixture can claim Lightning");

        Lightning.press(caster, 2);
        Lightning.release(caster, 2);
        check(!Lightning.storm(caster), "Tapping C places a field without starting Storm Form");
        check(Lightning.cast(caster, 2, 0).contains("recovering"), "Static Field uses its own cooldown");
        long start = level.getGameTime();

        Player victim = player(level);
        victim.snapTo(-12.5, floorY, 13.5);
        check(level.addFreshEntity(victim), "Static Field PvP fixture joins entity queries");
        Zombie mob = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.EVENT);
        mob.setNoAi(true);
        mob.snapTo(-12.5, floorY, 9.5);
        check(level.addFreshEntity(mob), "Static Field mob fixture joins entity queries");

        caster.snapTo(-12.5, floorY, 3.5);
        Lightning.tickPlayer(caster);
        check(mob.getHealth() < 20 && mob.hasEffect(MobEffects.SLOWNESS),
            "The planted field damages and slows a mob after its caster moves away");
        check(victim.getHealth() == 20 && !victim.hasEffect(MobEffects.SLOWNESS),
            "Players outside the ring are unaffected");
        victim.snapTo(-11.5, floorY, 10.5);
        clock(level, start + 4);
        Lightning.tickPlayer(caster);
        check(victim.getHealth() == 17 && victim.hasEffect(MobEffects.SLOWNESS),
            "A player entering the field takes Lightning damage and Slowness");
        victim.damageCooldownTime = 0;
        clock(level, start + 8);
        Lightning.tickPlayer(caster);
        check(victim.getHealth() == 17, "The field respects each target's pulse cooldown");
        clock(level, start + 24);
        Lightning.tickPlayer(caster);
        check(victim.getHealth() == 14, "The field pulses again after one second");

        Lightning.grant(caster, 3);
        Lightning.press(caster, 2);
        clock(level, start + 31);
        Lightning.release(caster, 2);
        check(Lightning.storm(caster), "Holding C and releasing toggles Storm during Static Field recovery");
        Lightning.press(caster, 2);
        clock(level, start + 38);
        Lightning.release(caster, 2);
        check(!Lightning.storm(caster), "Holding C again ends Storm Form");

        victim.damageCooldownTime = 0;
        clock(level, start + 120);
        Lightning.tickPlayer(caster);
        check(victim.getHealth() == 14, "The field stops damaging targets after six seconds");
        victim.discard();
        mob.discard();
        FruitClaims.releaseOnDeath(caster);
        Lightning.clear();
    }

    private void checkRubberLightningCounter(ServerLevel level){
        Player caster=player(level),rubber=player(level);
        check(Rubber.consume(rubber,Relics.fruit()),"Rubber owner available for Lightning counter test");
        for(float amount:new float[]{8,4,24,14,40,50}){
            rubber.setHealth(20);rubber.damageCooldownTime=0;
            check(Lightning.hit(caster,rubber,amount)&&Math.abs(rubber.getHealth()-(20-amount*.2f))<.001,
                "Rubber resists eighty percent of bolt, chain, Judgment and Storm damage");
        }
        caster.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,new ItemStack(Items.DIAMOND_SWORD));
        rubber.setHealth(20);rubber.damageCooldownTime=0;Lightning.hit(caster,rubber,8);
        check(Math.abs(rubber.getHealth()-18.4)<.001,"Holding a sword does not turn an electric attack into Rubber's sharp-weapon weakness");
        check(Math.abs(Rubber.damage(rubber,caster.damageSources().playerAttack(caster),8)-12)<.001,
            "Electrical context is cleared and ordinary sharp-weapon weakness remains");
        Rubber.grant(rubber,3);rubber.getFoodData().setFoodLevel(20);Rubber.press(rubber,2,0);
        clock(level,level.getGameTime()+7);Rubber.heartbeat(rubber);Rubber.tickPlayer(rubber);
        rubber.setHealth(20);rubber.damageCooldownTime=0;Lightning.hit(caster,rubber,8);
        check(Math.abs(rubber.getHealth()-19.68)<.001,"Bounce Guard stacks with Rubber's electric resistance");
        Rubber.cancelInput(rubber);
        check(Rubber.cast(rubber,2,0).contains("Gear 5")&&Rubber.gear(rubber),"Gear 5 is active for Lightning immunity test");
        rubber.setHealth(20);rubber.damageCooldownTime=0;rubber.hurtTime=0;
        check(!Lightning.hit(caster,rubber,50)&&rubber.getHealth()==20&&rubber.hurtTime==0,"Gear 5 blocks Lightning completely without hurt feedback");
        for(Element element:Element.values())Mastery.grant(caster,element,3);
        check(!Lightning.hit(caster,rubber,50)&&rubber.getHealth()==20,"All-four mastery does not remove Rubber's Lightning counter");
        FruitClaims.releaseOnDeath(rubber);Rubber.clear();
    }

    private void checkDarkMoves(ServerLevel level){
        Dark.clear();Player p=player(level);p.snapTo(-12.5,y+30,8.5);p.setYRot(0);p.setXRot(0);
        check(Dark.consume(p,Relics.darkFruit())&&Dark.tier(p)==1&&CombatNetwork.selection(p)==8,"Dark fruit unlocks with authoritative control selection");
        Player blinded=player(level);Dark.blind(p,blinded);
        check(blinded.hasEffect(MobEffects.DARKNESS)&&blinded.getEffect(MobEffects.DARKNESS).getDuration()==60,"Dark pull applies three-second Darkness to an enemy player");
        Dark.blind(p,p);check(!p.hasEffect(MobEffects.DARKNESS),"Caster is not blinded by own pull");
        check(!Dark.consume(player(level),Relics.darkFruit()),"Dark enforces its unique owner limit");
        check(Dark.cast(p,1,0).contains("locked")&&Dark.cast(p,2,0).contains("locked"),"X and C are gated at tiers two and three");
        Zombie target=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);target.snapTo(-12.5,y+30,16.5);target.setNoAi(true);
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);target.setHealth(100);level.addFreshEntity(target);
        check(Dark.cast(p,0,0).equals("Black Vortex!")&&target.getHealth()<100&&target.getDeltaMovement().z<0,"Black Vortex damages and reels target toward caster");
        check(Dark.cast(p,0,0).contains("recovering"),"Dark Vortex cooldown enforced");
        target.snapTo(-12.5,y+30,12.5);target.damageCooldownTime=0;
        check(Dark.cast(p,0,7).equals("Nullifying Grasp!")&&Dark.rooted(target)&&Shackles.rooted(target),"Grasp roots a nearby aimed target using native movement guard");
        check(Dark.graspTicks(p)==60,"Ordinary Grasp lasts three seconds");
        check(Dark.voidRadius(p)==6&&Dark.voidSize(p)==2.5f,"Base Void has six-block radius and enlarged orb");
        clock(level,level.getGameTime()+61);check(!Dark.rooted(target),"Grasp root expires");
        for(Element element:Element.values())Mastery.grant(p,element,3);
        check(Dark.graspTicks(p)==100,"All-four mastery extends Grasp to five seconds");
        check(Dark.voidRadius(p)==9&&Dark.voidSize(p)==4,"All-four mastery expands Void pull radius and visible orb");
        Dark.suppress(p,20,false);check(Dark.cast(p,0,0).contains("suppressed"),"Fruit suppression blocks Dark casts");
        Progress.select(p,Element.EARTH);
        check(!CombatNetwork.press(p,0).contains("suppressed"),"Element controls remain usable while fruit suppressed");
        clock(level,level.getGameTime()+21);Dark.choose(p,"dark");Dark.grant(p,2);p.getFoodData().setFoodLevel(20);
        check(Dark.cast(p,1,0).equals("Dark Mantle!")&&Dark.mantle(p),"Tier-two Mantle activates shadow form");
        Player attacker=player(level);var arrow=EntityTypes.ARROW.create(level,EntitySpawnReason.EVENT);arrow.setOwner(attacker);
        p.setHealth(20);p.damageCooldownTime=0;p.hurtServer(level,p.damageSources().arrow(arrow,attacker),4);
        check(Math.abs(p.getHealth()-19)<.001&&Dark.energy(p)==1,"Mantle reduces projectile damage by seventy-five percent and stores a charge");
        p.setHealth(20);p.damageCooldownTime=0;p.hurtServer(level,p.damageSources().playerAttack(attacker),4);
        check(Math.abs(p.getHealth()-18)<.001,"Mantle halves incoming melee damage");
        check(Dark.damage(p,p.damageSources().generic(),4)==4,"Mantle does not reduce environmental generic damage");
        for(int i=0;i<8;i++)Dark.damage(p,p.damageSources().arrow(arrow,attacker),4);
        check(Dark.energy(p)==6,"Mantle energy caps at six");
        target.setHealth(100);target.damageCooldownTime=0;
        check(Dark.cast(p,1,7).equals("Liberation!")&&Dark.energy(p)==0&&target.getHealth()<100,"Liberation spends energy on damaging outward shockwave");
        Dark.endMantle(p);Dark.grant(p,3);
        check(Dark.cast(p,2,59).contains("cancelled"),"Void Collapse requires a full three-second charge");
        check(Dark.cast(p,2,0).equals("Shadow Surge!"),"Tap C starts grounded Surge");
        Dark.tickPlayer(p);check(p.getDeltaMovement().z>0,"Shadow Surge drives forward motion");
        Dark.endMantle(p);p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        target.snapTo(-12.5,y+30,13.5);target.setHealth(100);target.damageCooldownTime=0;
        level.setBlockAndUpdate(new BlockPos(-13,(int)y+29,11),Blocks.STONE.defaultBlockState());
        check(Math.abs(Dark.voidCenter(p).z-p.getZ()-3)<.001&&Math.abs(Dark.voidCenter(p).x-p.getX())<.001,"Void centers three blocks in front of caster");
        check(Dark.cast(p,2,60).equals("Void Collapse!"),"Hold C places a Void");
        var spheres=level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class,p.getBoundingBox().inflate(40)).stream()
            .filter(d->d.getCustomName()!=null&&d.getCustomName().getString().equals("cb_dark_void")).toList();
        check(spheres.size()==1&&!spheres.getFirst().shouldBeSaved(),"Void sphere is an original temporary display excluded from saves");
        var ground=level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class,p.getBoundingBox().inflate(40)).stream()
            .filter(d->d.getCustomName()!=null&&d.getCustomName().getString().startsWith("cb_dark_ground|")).toList();
        check(ground.size()==1&&!ground.getFirst().shouldBeSaved()&&ground.getFirst().getCustomName().getString().contains(","),
            "Void ground shadow samples block tops into a temporary mesh");

        for(int i=0;i<81;i++){clock(level,level.getGameTime()+1);Dark.tickEffects();}
        check(spheres.getFirst().isRemoved()&&target.getHealth()<100,"Void pulses damage and its sphere cleans up at collapse");
        check(ground.getFirst().isRemoved()&&level.getBlockState(new BlockPos(-13,(int)y+29,11)).is(Blocks.STONE),"Ground shadow cleans up without changing terrain");
        FruitClaims.releaseOnDeath(p);target.discard();Dark.clear();Creeperborn.ABILITIES.clear();
    }
    private ItemStack capturedItem(Player p,String token){
        for(int i=0;i<p.getInventory().getContainerSize();i++){ItemStack item=p.getInventory().getItem(i);if(Relics.captureToken(item).equals(token))return item;}
        return ItemStack.EMPTY;
    }
    private void checkDarkCaptures(ServerLevel level){
        Dark.clear();Player dark=player(level);dark.snapTo(-12.5,y+30,8.5);
        check(Dark.consume(dark,Relics.darkFruit()),"Dark available for capture tests");Dark.grant(dark,3);
        Player phoenix=player(level);check(Phoenix.consume(phoenix,Relics.phoenixFruit()),"Phoenix victim obtains fruit");Phoenix.grant(phoenix,3);
        Phoenix.cast(phoenix,1,8);
        check(Phoenix.form(phoenix)&&phoenix.getAbilities().mayfly,"Victim enters full Phoenix before Grasp test");
        Dark.suppress(phoenix,100,true);
        check(!Phoenix.form(phoenix)&&!phoenix.getAbilities().mayfly&&Dark.suppressed(phoenix),"Strong nullification ends transformation and restores original flight");
        clock(level,level.getGameTime()+701);phoenix.getFoodData().setFoodLevel(20);Phoenix.cast(phoenix,1,8);
        check(Phoenix.form(phoenix),"Phoenix can transform after suppression and recovery expire");
        phoenix.setHealth(20);phoenix.damageCooldownTime=0;Dark.voidDamage(dark,phoenix,100);
        check(phoenix.isAlive()&&Phoenix.spent(phoenix)&&Dark.captures(dark).isEmpty(),"Phoenix Rebirth is not captured as a death");
        clock(level,level.getGameTime()+61);phoenix.damageCooldownTime=0;Dark.voidDamage(dark,phoenix,100);
        check(!phoenix.isAlive()&&Dark.captures(dark).size()==1,"Actual Void-attributed player death offers a capture");
        var first=Dark.captures(dark).getFirst();
        check(first.fruit().equals("phoenix")&&first.tier()==2&&first.token().equals(FruitClaims.owner("phoenix")),"Capture caps tier at two and reserves unique ownership");
        check(!Phoenix.consume(player(level),Relics.phoenixFruit()),"Pending capture prevents another player claiming a duplicate power");
        check(Dark.decide(dark,first.token().toString(),true).contains("eaten")&&Phoenix.unlocked(dark)&&Phoenix.tier(dark)==2,"Eat grants the captured fruit at its retained tier cap");
        check(Phoenix.selected(dark)&&!Dark.selected(dark)&&CombatNetwork.selection(dark)==6,"Captured power has independent authoritative selection");
        Dark.cycle(dark);check(Dark.selected(dark)&&!Phoenix.selected(dark),"G cycle selects only Dark");
        Dark.cycle(dark);Phoenix.grant(dark,3);Phoenix.cast(dark,1,8);
        check(Phoenix.form(dark),"Captured Phoenix can progress to full form");
        Dark.cycle(dark);check(Dark.selected(dark)&&Phoenix.form(dark)&&dark.getAbilities().mayfly,"G selects Dark attacks while preserving the Phoenix transformation");FormCarry.cancel(dark);check(!Phoenix.form(dark)&&!dark.getAbilities().mayfly&&Dark.selected(dark),"Explicit cancellation ends carried Phoenix without a flight leak");
        FruitClaims.load(server);FruitClaims.reconcile(dark);
        check(Dark.unlocked(dark)&&Phoenix.unlocked(dark),"Dark plus captured ownership survives world reload and reconciliation");
        Player rubber=player(level);check(Rubber.consume(rubber,Relics.fruit()),"Second victim obtains Rubber");Rubber.grant(rubber,2);
        Dark.voidDamage(dark,rubber,100);var second=Dark.captures(dark).getFirst();
        check(Dark.decide(dark,second.token().toString(),true).contains("two powers")&&Dark.captures(dark).size()==1,"A full Dark owner cannot eat a third power");
        check(Dark.decide(dark,second.token().toString(),false).contains("materialized"),"Full owner can Materialize instead");
        ItemStack materialized=capturedItem(dark,second.token().toString()),duplicate=materialized.copy();
        check(!materialized.isEmpty()&&Relics.captureTier(materialized)==2,"Materialized item retains captured tier");
        Player friend=player(level);check(Rubber.consume(friend,materialized)&&Rubber.tier(friend)==2,"Friend can eat a materialized captured fruit");
        check(!Rubber.consume(player(level),duplicate),"Copied token cannot create duplicate fruit owners");
        Player lightning=player(level);check(Lightning.consume(lightning,Relics.lightningFruit()),"Third victim obtains Lightning");Dark.voidDamage(dark,lightning,100);
        var third=Dark.captures(dark).getFirst();check(third.tier()==1,"Tier-one captures stay tier one");
        for(int i=0;i<dark.getInventory().getContainerSize();i++)dark.getInventory().setItem(i,new ItemStack(Items.STONE,64));
        check(Dark.decide(dark,third.token().toString(),false).contains("Inventory full")&&Dark.captures(dark).size()==1,"Full inventory keeps pending capture rather than losing it");
        Dark.forget(dark);FruitClaims.load(server);FruitClaims.reconcile(dark);
        check(Dark.captures(dark).size()==1&&third.token().equals(FruitClaims.owner("lightning")),"Pending choice and reservation survive logout/reload");
        dark.getInventory().setItem(0,ItemStack.EMPTY);Dark.decide(dark,third.token().toString(),false);
        ItemStack dropped=capturedItem(dark,third.token().toString()).copy();
        for(int i=0;i<dark.getInventory().getContainerSize();i++)dark.getInventory().setItem(i,ItemStack.EMPTY);
        ItemEntity item=new ItemEntity(level,dark.getX(),dark.getY(),dark.getZ(),dropped);level.addFreshEntity(item);item.discard();
        check(FruitClaims.lightningAvailable(),"Destroying a dropped captured fruit releases its reservation");
        Player door=player(level);check(DoorFruit.consume(door,Relics.doorFruit()),"Fourth victim obtains Door");Dark.voidDamage(dark,door,100);
        var fourth=Dark.captures(dark).getFirst();
        dark.damageCooldownTime=0;dark.hurtServer(level,dark.damageSources().genericKill(),1000);
        check(!dark.isAlive()&&FruitClaims.darkAvailable()&&FruitClaims.phoenixAvailable(),"Actual Dark death releases both equipped powers");
        var drops=level.getEntitiesOfClass(ItemEntity.class,dark.getBoundingBox().inflate(3)).stream().filter(v->Relics.captureToken(v.getItem()).equals(fourth.token().toString())).toList();
        check(drops.size()==1&&Dark.captures(dark).isEmpty(),"Unresolved capture drops as a fruit on owner death");
        ItemStack doorItem=drops.getFirst().getItem().copy();drops.getFirst().setItem(ItemStack.EMPTY);drops.getFirst().discard();
        check(fourth.token().equals(FruitClaims.owner("door")),"Pickup removal preserves the captured fruit reservation");
        Player doorFriend=player(level);check(DoorFruit.consume(doorFriend,doorItem)&&DoorFruit.tier(doorFriend)==1,"Dropped pending capture remains consumable at retained tier");
        FruitClaims.releaseOnDeath(friend);FruitClaims.releaseOnDeath(doorFriend);Dark.clear();Phoenix.clear();Lightning.clear();
    }

    private boolean consumeFound(Player p,String fruit,ItemStack item){
        return switch(fruit){case "rubber"->Rubber.consume(p,item);case "door"->DoorFruit.consume(p,item);case "phoenix"->Phoenix.consume(p,item);case "lightning"->Lightning.consume(p,item);case "dark"->Dark.consume(p,item);default->false;};
    }
    private void checkFoundSecondFruit(ServerLevel level){
        for(String fruit:java.util.List.of("rubber","door","phoenix","lightning")){
            Player p=player(level);check(Dark.consume(p,Relics.darkFruit()),"Dark owner created for found-item test");
            Dark.grant(p,2);p.getFoodData().setFoodLevel(20);Dark.cast(p,1,0);check(Dark.mantle(p),"Mantle active before consuming second fruit");
            ItemStack found=Relics.fruit(fruit);
            check(consumeFound(p,fruit,found)&&found.isEmpty()&&fruit.equals(Dark.extra(p)),"Dark consumes an ordinary found fruit into its empty second slot");
            check(Dark.fruitTier(p,fruit)==1&&!Dark.mantle(p),"Found fruit starts at tier one and ends prior Dark form");
            check(Dark.choice(p).equals(fruit)&&!Dark.selected(p),"Found fruit becomes selected");
            String third=fruit.equals("rubber")?"door":"rubber";ItemStack rejected=Relics.fruit(third);
            check(!consumeFound(p,third,rejected)&&rejected.getCount()==1,"Dark cannot eat a third power and rejection preserves item");
            Dark.cycle(p);check(Dark.selected(p),"G cycles from found second fruit to Dark");
            Dark.cycle(p);check(Dark.choice(p).equals(fruit),"G cycles back to found second fruit");
            FruitClaims.load(server);FruitClaims.reconcile(p);check(Dark.unlocked(p)&&fruit.equals(Dark.extra(p)),"Found two-power pair survives claim reload");
            FruitClaims.releaseOnDeath(p);
        }
        Player ordinary=player(level);check(Rubber.consume(ordinary,Relics.fruit()),"Ordinary player obtains first fruit");
        check(!DoorFruit.consume(ordinary,Relics.doorFruit()),"Ordinary player still cannot eat two non-Dark fruits");
        Rubber.grant(ordinary,3);ordinary.getFoodData().setFoodLevel(20);Rubber.cast(ordinary,2,0);
        check(Rubber.gear(ordinary)&&ordinary.getAbilities().mayfly,"Existing power active before finding Dark");
        check(Dark.consume(ordinary,Relics.darkFruit())&&Dark.unlocked(ordinary)&&Rubber.unlocked(ordinary),"Finding Dark after one ordinary fruit establishes a two-power pair");
        check(!Rubber.gear(ordinary)&&!ordinary.getAbilities().mayfly&&Rubber.tier(ordinary)==3,"Adding Dark restores flight and preserves previously earned mastery");
        check(!Phoenix.consume(ordinary,Relics.phoenixFruit()),"Reverse acquisition order still rejects third power");
        FruitClaims.releaseOnDeath(ordinary);Dark.clear();Rubber.clear();
    }


    private void checkOp(ServerLevel level){
        Op.clear();var p=player(level);p.snapTo(-8,y+15,8);p.setYRot(0);p.setXRot(0);
        check(Op.consume(p,Relics.opFruit())&&Op.tier(p)==1&&CombatNetwork.selection(p)==9,"Op fruit selects authoritative Z/X/C controls");
        check(WaterRules.vulnerable(p)&&!Op.consume(player(level),Relics.opFruit()),"Op water curse and unique owner");
        check(Op.diameter(p)==30&&Op.duration(p)==600,"Base ROOM is 30 diameter and 30 seconds");
        check(Op.splitDuration(3, false) == 120 && Op.splitDuration(3, true) == 80
                && Op.splitDuration(3, false) > Op.splitDuration(2, false), "Tier three extends the Gamma Knife split");
        check(Op.cast(p,1,0).contains("locked")&&Op.cast(p,2,0).contains("locked"),"X tier two and C tier three");
        Zombie contact=tremorTarget(level,-8,y+15,10.5),distant=tremorTarget(level,-8,y+15,25);float farHealth=distant.getHealth();
        check(Op.cast(p,0,0).equals("Gamma Knife!")&&contact.getHealth()==190&&Op.coated(p)&&!Op.room(p)&&((RoomSplitData)contact).creeperborn$cut()<0,"Unarmed Gamma Knife deals damage inside a hand-sized ROOM without opening the large ROOM");
        check(Op.cast(p,0,0).contains("recovering"),"Coated Gamma Knife preserves its cooldown");clock(level,level.getGameTime()+21);Op.tickPlayer(p);check(!Op.coated(p),"Small coating cleans itself up");
        BlockPos coatWall=new BlockPos(-8,(int)y+16,9);level.setBlockAndUpdate(coatWall,Blocks.STONE.defaultBlockState());float contactHealth=contact.getHealth();check(Op.cast(p,0,0).contains("nearby")&&contact.getHealth()==contactHealth,"Local ROOM coating cannot attack through solid walls");level.setBlockAndUpdate(coatWall,Blocks.AIR.defaultBlockState());
        Op.grant(p,2);var sword=new ItemStack(Items.NETHERITE_SWORD);p.setItemInHand(InteractionHand.MAIN_HAND,sword);contact.damageCooldownTime=0;check(Op.cast(p,1,0).equals("Counter Shock!")&&contact.getHealth()<contactHealth&&Op.rooted(contact)&&p.getMainHandItem()==sword,"Weapon-coated Shock damages and stuns without replacing the weapon");check(distant.getHealth()==farHealth&&!Op.rooted(distant),"Local coating cannot shock distant enemies");
        Op.grant(p,3);check(Op.cast(p,2,0).contains("ROOM")&&Op.cast(p,1,60).contains("ROOM"),"Shambles and Heart Extraction still need the large ROOM");p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);Op.grant(p,1);clock(level,level.getGameTime()+121);p.getFoodData().setFoodLevel(20);Op.tickPlayer(p);contact.discard();distant.discard();
        Op.press(p,0);clock(level,level.getGameTime()+7);Op.heartbeat(p);Op.tickPlayer(p);Op.release(p,0);
        check(Op.room(p),"Tier one held Z opens ROOM through actual press/heartbeat/release route");
        Zombie target=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);
        target.snapTo(-8,y+15,12);target.setNoAi(true);target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);target.setHealth(100);level.addFreshEntity(target);
        check(Op.inside(p,target),"Enemy inside spherical ROOM");
        check(Op.cast(p,0,0).equals("Gamma Knife!")&&target.getHealth()<100,"Tier one tap Z damages target with Gamma Knife");
        RoomSplitData split = (RoomSplitData)target;
        float highCut = split.creeperborn$cut();
        check(highCut > .6f && Op.rooted(target), "A high ROOM hit cuts above the target's midpoint and briefly interrupts movement");
        clock(level, level.getGameTime() + 20);
        target.damageCooldownTime = 0;
        p.setXRot(15);
        check(Op.cast(p,0,0).equals("Gamma Knife!") && split.creeperborn$cut() < highCut - .25f,
            "A lower Gamma Knife impact cuts the same target lower down");
        p.setXRot(0);
        target.snapTo(-8,y+15,25);check(!Op.inside(p,target),"Targets outside ROOM excluded");
        Op.tickPlayer(p);
        check(split.creeperborn$cut() < 0, "Leaving ROOM rejoins the target");
        Op.grant(p,2);check(Op.diameter(p)==70&&Op.duration(p)==1200,"Tier two ROOM intermediate size and time");
        target.snapTo(-8,y+15,12);target.damageCooldownTime=0;
        check(Op.cast(p,1,0).equals("Counter Shock!")&&Op.rooted(target),"Tier two tap X shocks and stuns");
        clock(level,level.getGameTime()+21);check(!Op.rooted(target),"Shock stun expires");
        Op.grant(p,3);check(Op.diameter(p)==120&&Op.duration(p)==1800&&Op.charges(p)==5,"Mastery ROOM 120 diameter 90 seconds and five Shambles");
        p.snapTo(-8,y+15,-15);target.snapTo(-8,y+15,40);
        BlockPos roomWall=new BlockPos(-8,(int)y+16,0);level.setBlockAndUpdate(roomWall,Blocks.STONE.defaultBlockState());
        target.damageCooldownTime=0;
        check(Op.cast(p,0,0).equals("Gamma Knife!"),"Gamma Knife reaches across ROOM through terrain beyond old range");
        check(Op.cast(p,0,0).contains("recovering"),"Gamma cooldown still prevents immediate spam");
        clock(level,level.getGameTime()+20);target.damageCooldownTime=0;
        check(Op.cast(p,0,0).equals("Gamma Knife!"),"Gamma Knife recovers after one second");
        clock(level,level.getGameTime()+120);target.damageCooldownTime=0;
        check(Op.cast(p,1,0).equals("Counter Shock!")&&Op.rooted(target),"Counter Shock reaches far target anywhere inside ROOM");
        level.setBlockAndUpdate(roomWall,Blocks.AIR.defaultBlockState());
        var mount=EntityTypes.PIG.create(level,EntitySpawnReason.EVENT);mount.snapTo(target.getX(),target.getY(),target.getZ());mount.setNoAi(true);level.addFreshEntity(mount);
        check(target.startRiding(mount),"Enemy can start mounted for Shambles regression");
        check(Op.cast(p,0,0).equals("Gamma Knife!") && split.creeperborn$cut() > 0,
            "Gamma Knife can split the mounted enemy before the swap");
        float cutBeforeSwap = split.creeperborn$cut();
        var formerCasterPosition = p.position();
        check(Op.swap(p,target).startsWith("Shambles!") && !target.isPassenger()
                && target.position().distanceToSqr(formerCasterPosition) < .001 && split.creeperborn$cut() == cutBeforeSwap,
            "Shambles moves and dismounts the split enemy while preserving the cut");
        mount.discard();clock(level,level.getGameTime()+100);p.getFoodData().setFoodLevel(20);
        for(int i=0;i<5;i++)check(Op.swap(p,target).startsWith("Shambles!"),"Five consecutive Shambles at mastery");
        check(Op.swap(p,target).contains("recharging"),"Sixth swap blocked until recharge");
        clock(level,level.getGameTime()+100);check(Op.remaining(p)==5,"Swap charges fully refill after five seconds");
        p.getFoodData().setFoodLevel(20);
        p.snapTo(-8,y+15,8);p.setYRot(0);target.snapTo(-8,y+15,30);p.getFoodData().setFoodLevel(20);
        Op.press(p,1);clock(level,level.getGameTime()+7);Op.heartbeat(p);Op.tickPlayer(p);
        for(int channel=1;channel<=60;channel++){
            clock(level,level.getGameTime()+1);p.snapTo(-8+channel*.08,y+15,8);target.snapTo(-8,y+15,30+channel*.02);
            p.setYRot(90);if(channel==15){p.setHealth(18);p.hurtTime=5;}
            Op.heartbeat(p);Op.tickPlayer(p);
        }
        check(Hearts.count(p)==1,"Held extraction completes while caster moves, looks away and takes damage, and victim moves within ROOM");
        ItemStack channelCube=ItemStack.EMPTY;
        for(int i=0;i<p.getInventory().getContainerSize();i++)if(!Hearts.token(p.getInventory().getItem(i)).isEmpty()){channelCube=p.getInventory().getItem(i);break;}
        check(Hearts.giveBack(p,target,channelCube),"Channel-created heart can be returned");
        p.snapTo(-8,y+15,8);p.setYRot(0);p.hurtTime=0;target.snapTo(-8,y+15,12);
        check(Hearts.extract(p,target),"Heart extraction reserves live target");
        ItemStack cube=ItemStack.EMPTY;
        for(int i=0;i<p.getInventory().getContainerSize();i++)if(!Hearts.token(p.getInventory().getItem(i)).isEmpty()){cube=p.getInventory().getItem(i);break;}
        check(!cube.isEmpty()&&cube.getHoverName().getString().contains("Zombie")&&cube.getHoverName().getString().contains("BenderTest"),"Heart name identifies victim and extractor");
        float health=target.getHealth();check(Hearts.squeeze(p,cube).contains("one heart")&&target.getHealth()==health-2,"Squeeze deals exactly one heart");
        check(Hearts.squeeze(p,cube).contains("Wait"),"Squeeze cooldown");
        clock(level,level.getGameTime()+20);Hearts.squeeze(p,cube);check(target.getHealth()==health-4,"Repeated squeeze damages same linked victim");
        ItemStack duplicate=cube.copy();
        check(Hearts.giveBack(p,target,cube)&&!Hearts.squeeze(p,duplicate).contains("one heart"),"Returning heart invalidates copied token");
        java.util.List<Zombie> victims=new java.util.ArrayList<>();
        for(int i=0;i<6;i++){
            Zombie z=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);z.snapTo(-7+i,y+15,11);z.setCustomName(Component.literal("HeartTarget"+i));z.setNoAi(true);level.addFreshEntity(z);victims.add(z);
            check(Hearts.extract(p,z),"Collection allows six distinct named hearts without a cap");
        }
        check(Hearts.count(p)==6,"Heart collection has no five-heart cap");
        ItemStack deadHeart=ItemStack.EMPTY,liveHeart=ItemStack.EMPTY;
        for(int i=0;i<p.getInventory().getContainerSize();i++){
            ItemStack item=p.getInventory().getItem(i);
            if(item.getHoverName().getString().contains("Heart of HeartTarget5"))deadHeart=item.copy();
            if(item.getHoverName().getString().contains("Heart of HeartTarget4"))liveHeart=item.copy();
        }
        check(!deadHeart.isEmpty()&&!liveHeart.isEmpty(),"Death cleanup selects two distinct named hearts");
        Player holder=player(level),offlineHolder=player(level);
        holder.addItem(deadHeart.copy());holder.addItem(liveHeart.copy());holder.addItem(new ItemStack(Items.GLASS,3));
        holder.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,deadHeart.copy());holder.containerMenu.setCarried(deadHeart.copy());
        offlineHolder.addItem(deadHeart.copy());
        check(Hearts.cleanup(holder)==0,"Living targets' hearts are retained in inventory, offhand and cursor");
        Zombie doomed=victims.get(5);doomed.damageCooldownTime=0;
        check(doomed.hurtServer(level,doomed.damageSources().genericKill(),Float.MAX_VALUE)&&!doomed.isAlive(),"Unrelated external damage kills extracted target");
        check(Hearts.cleanup(holder)==3&&holder.getOffhandItem().isEmpty()&&holder.containerMenu.getCarried().isEmpty(),"Enemy death removes matching heart from inventory, offhand and cursor");
        check(count(holder,"op:heart")==1,"Another living enemy's heart is preserved");
        int plainGlass=0;for(int i=0;i<holder.getInventory().getContainerSize();i++){ItemStack item=holder.getInventory().getItem(i);if(item.is(Items.GLASS)&&Relics.kind(item).isEmpty())plainGlass+=item.getCount();}
        check(plainGlass==3,"Ordinary glass is preserved");
        Hearts.load(server);Hearts.join(offlineHolder);
        check(count(offlineHolder,"op:heart")==0,"Offline holder's dead heart disappears on join after save reload");
        ItemEntity staleDrop=new ItemEntity(level,p.getX(),p.getY(),p.getZ(),deadHeart.copy());level.addFreshEntity(staleDrop);
        check(Hearts.groundTick(staleDrop)&&staleDrop.isRemoved(),"Dead target's dropped heart disappears instead of leaving plain glass");
        Hearts.cleanup(p);
        var z=victims.getFirst();ItemStack killCube=ItemStack.EMPTY;
        for(int i=0;i<p.getInventory().getContainerSize();i++){var candidate=p.getInventory().getItem(i);if(!Hearts.token(candidate).isEmpty()){killCube=candidate.copy();candidate.shrink(1);break;}}
        ItemEntity dropped=new ItemEntity(level,p.getX(),p.getY(),p.getZ(),killCube);level.addFreshEntity(dropped);
        check(!Hearts.groundTick(dropped),"Heart starts ground return timer");
        clock(level,level.getGameTime()+5999);check(!Hearts.groundTick(dropped),"No premature five-minute return");
        clock(level,level.getGameTime()+1);check(Hearts.groundTick(dropped)&&z.isAlive(),"Five-minute return removes cube without killing victim");
        Hearts.load(server);Hearts.join(p);
        ItemStack returned=ItemStack.EMPTY;for(int i=0;i<p.getInventory().getContainerSize();i++)if(!Hearts.token(p.getInventory().getItem(i)).isEmpty()&&p.getInventory().getItem(i).getHoverName().getString().equals(killCube.getHoverName().getString())){returned=p.getInventory().getItem(i);break;}
        check(!returned.isEmpty(),"Pending return survives registry reload and delivers to owner");
        ItemEntity burn=new ItemEntity(level,p.getX(),p.getY(),p.getZ(),returned.copy());returned.shrink(1);level.addFreshEntity(burn);
        burn.remove(net.minecraft.world.entity.Entity.RemovalReason.KILLED);
        check(!z.isAlive(),"Physical heart destruction kills linked target");
        Hearts.died(p);for(var v:victims)if(v.isAlive())v.discard();target.discard();
        Op.endRoom(p);
        clock(level, level.getGameTime() + 100);
        p.getFoodData().setFoodLevel(20);
        for (int tier = 1; tier <= 3; tier++) {
            Op.grant(p, tier);
            check(Op.toggle(p).startsWith("ROOM!") && Op.room(p), "Can open ROOM at tier " + tier);
            int cooldown = tier == 3 ? 30 : (6 - tier) * 20;
            if (tier == 3) {
                clock(level, level.getGameTime() + Op.duration(p));
                Op.tickPlayer(p);
            } else {
                check(Op.toggle(p).contains("dismissed"), "Can dismiss ROOM at tier " + tier);
            }
            clock(level, level.getGameTime() + cooldown - 1);
            check(Op.toggle(p).contains("recovering"), "ROOM cannot reopen one tick before its tier cooldown");
            clock(level, level.getGameTime() + 1);
            check(Op.toggle(p).startsWith("ROOM!"), "ROOM reopens after " + cooldown / 20.0 + " seconds");
            Op.endRoom(p);
            clock(level, level.getGameTime() + cooldown);
        }
        FruitClaims.load(server);check(Op.unlocked(p),"Op ownership survives save reload");
        check(Dark.consume(p,Relics.darkFruit()),"Op can be Dark second fruit");
        Dark.choose(p,"op");check(CombatNetwork.selection(p)==9,"G can select stored Op power");
        Dark.grantFruit(p,"op",2);check(Op.tier(p)==2,"Captured Op mastery dispatch");
        FruitClaims.releaseOnDeath(p);check(!Op.unlocked(p)&&FruitClaims.owner("op")==null&&!Op.room(p),"Actual death clears Op claim and ROOM");
        Op.clear();
    }


    private void checkGravity(ServerLevel level){
        Gravity.clear();Player p=player(level);p.snapTo(-8,y+18,8);p.setYRot(0);p.setXRot(0);
        check(Gravity.consume(p,Relics.gravityFruit())&&Gravity.tier(p)==1&&CombatNetwork.selection(p)==10,"Gravity unlocks with authoritative fruit controls");
        check(WaterRules.vulnerable(p)&&!Gravity.consume(player(level),Relics.gravityFruit())&&!Op.consume(p,Relics.opFruit()),"Gravity inherits water curse and unique/personal ownership limits");
        check(Gravity.cast(p,1,0).contains("locked")&&Gravity.cast(p,2,0).contains("locked"),"Gravity X/C require tiers two and three");
        Zombie t=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);t.snapTo(-8,y+18,14);t.setNoAi(true);
        t.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);t.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);t.setHealth(100);level.addFreshEntity(t);
        Zombie group=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);group.snapTo(-5,y+18,18);group.setNoAi(true);group.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);level.addFreshEntity(group);
        Zombie outside=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);outside.snapTo(-8,y+18,41);outside.setNoAi(true);level.addFreshEntity(outside);
        Zombie hidden=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);hidden.snapTo(-12,y+18,8);hidden.setNoAi(true);level.addFreshEntity(hidden);
        BlockPos wall=new BlockPos(-10,(int)y+19,8);level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
        check(Gravity.range(p)==32&&Gravity.pinTicks(p)==60&&Gravity.waveRange(p)==12&&Gravity.waveDamage(p)==8,"Tier-one Gravity scaling");
        check(Gravity.cast(p,0,0).equals("Gravity Press!")&&t.getHealth()==94&&t.getDeltaMovement().y<0&&t.hasEffect(MobEffects.SLOWNESS),"Gravity Press damages, weighs down and slows targets");
        check(Gravity.rooted(t)&&Gravity.rooted(group)&&Shackles.rooted(group)&&group.getHealth()==14,"Press pins multiple visible enemies within range: root="+Gravity.rooted(t)+"/"+Gravity.rooted(group)+" native="+Shackles.rooted(group)+" health="+group.getHealth());
        check(!Gravity.rooted(outside)&&outside.getHealth()==20&&!Gravity.rooted(hidden)&&hidden.getHealth()==20,"Press excludes out-of-range and terrain-shielded enemies");
        var pinnedPosition=group.position();group.move(net.minecraft.world.entity.MoverType.SELF,new net.minecraft.world.phys.Vec3(1,0,0));
        check(group.position().equals(pinnedPosition),"Gravity pin uses native movement guard");
        level.setBlockAndUpdate(wall,Blocks.AIR.defaultBlockState());
        check(Gravity.cast(p,0,0).contains("recovering"),"Gravity Press cooldown enforced");
        t.damageCooldownTime=0;
        check(Gravity.cast(p,0,7).equals("Repulsion Wave!")&&t.getDeltaMovement().z>0,"Held Z repels enemies in front");
        Gravity.grant(p,2);p.getFoodData().setFoodLevel(20);t.damageCooldownTime=0;
        check(Gravity.range(p)==48&&Gravity.pinTicks(p)==100&&Gravity.waveRange(p)==18&&Gravity.waveDamage(p)==10,"Tier-two Press and Wave grow");
        check(Gravity.liftHeight(p)==16&&Gravity.liftTicks(p)==80&&Gravity.rideTicks(p)==600,"Tier-two levitation and thirty-second ride");
        check(Gravity.cast(p,1,0).equals("Levitate!"),"Tap X starts targeted levitation");
        Gravity.tickEffects();check(t.getDeltaMovement().y>0,"Levitation repeatedly lifts target");
        clock(level,level.getGameTime()+Gravity.liftTicks(p));t.setDeltaMovement(0,0,0);Gravity.tickEffects();
        check(t.getDeltaMovement().lengthSqr()==0,"Levitation stops applying force at its tier duration");
        boolean couldFly=p.getAbilities().mayfly;
        Gravity.press(p,1);clock(level,level.getGameTime()+7);Gravity.heartbeat(p);Gravity.tickPlayer(p);
        check(Gravity.riding(p)&&p.getDeltaMovement().z>0&&p.getAbilities().mayfly==couldFly,"Held X steers a temporary rock without granting vanilla flight");
        check(Gravity.immune(p,p.damageSources().fall()),"Rock ride protects its caster from fall damage");
        Gravity.release(p,1);check(!Gravity.riding(p)&&p.getAbilities().mayfly==couldFly,"Releasing X ends ride and preserves flight permissions");
        Gravity.grant(p,3);p.getFoodData().setFoodLevel(20);
        check(Gravity.range(p)==64&&Gravity.pinTicks(p)==160&&Gravity.waveRange(p)==24&&Gravity.waveDamage(p)==12,"Final-tier Press and Wave scaling");
        check(Gravity.liftHeight(p)==24&&Gravity.liftTicks(p)==120&&Gravity.rideTicks(p)==2400,"Final-tier levitation reaches 24 blocks for six seconds, rock ride lasts two minutes");
        check(Gravity.cast(p,2,0).equals("Orbit Guard!")&&Gravity.guarding(p),"Tier-three tap C starts orbiting defense");
        Player attacker=player(level);var arrow=EntityTypes.ARROW.create(level,EntitySpawnReason.EVENT);arrow.setOwner(attacker);arrow.snapTo(p.getX()+1,p.getY()+1,p.getZ());level.addFreshEntity(arrow);
        p.setHealth(20);p.damageCooldownTime=0;p.hurtServer(level,p.damageSources().arrow(arrow,attacker),4);
        check(Math.abs(p.getHealth()-19.6)<.001,"Final-tier Orbit Guard reduces projectile damage by ninety percent");
        check(Math.abs(Gravity.damage(p,p.damageSources().playerAttack(attacker),4)-1.2)<.001&&Gravity.damage(p,p.damageSources().generic(),4)==4,"Final-tier guard reduces melee by seventy percent while environmental damage remains normal");
        check(Gravity.guardTicks(p)==320&&Gravity.guardRocks(p)==8,"Final-tier guard has eight rocks for sixteen seconds");
        Gravity.tickPlayer(p);check(arrow.isRemoved(),"Orbiting rocks intercept nearby hostile projectiles");
        Dark.suppress(p,20,false);Gravity.tickPlayer(p);
        check(!Gravity.guarding(p)&&Gravity.cast(p,0,0).contains("darkness"),"Darkness suppression ends guard and blocks gravity input");
        clock(level,level.getGameTime()+21);p.getFoodData().setFoodLevel(20);
        check(Gravity.cast(p,2,59).contains("cancelled")&&Gravity.meteorCount()==0,"Meteor requires full three-second charge");
        t.setHealth(100);t.damageCooldownTime=0;t.snapTo(-8,y+18,14);
        BlockPos floor=new BlockPos(-8,(int)y+17,14);level.setBlockAndUpdate(floor,Blocks.STONE.defaultBlockState());
        Zombie blastEdge=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);blastEdge.snapTo(1,y+18,14);blastEdge.setNoAi(true);blastEdge.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);blastEdge.setHealth(100);level.addFreshEntity(blastEdge);
        Zombie blastOutside=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);blastOutside.snapTo(3,y+18,14);blastOutside.setNoAi(true);level.addFreshEntity(blastOutside);
        Gravity.press(p,2);clock(level,level.getGameTime()+60);Gravity.heartbeat(p);Gravity.tickPlayer(p);Gravity.release(p,2);
        check(Gravity.meteorCount()==1,"Held C release launches a charged meteor");
        var meteor=level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class,p.getBoundingBox().inflate(40)).stream()
            .filter(d->d.getCustomName()!=null&&d.getCustomName().getString().equals("cb_gravity_meteor")).toList();
        check(meteor.size()==1&&!meteor.getFirst().shouldBeSaved(),"Meteor uses a temporary original visual excluded from saves");
        clock(level,level.getGameTime()+30);Gravity.tickEffects();
        check(Gravity.meteorCount()==0&&meteor.getFirst().isRemoved()&&t.getHealth()<100,"Meteor impacts, damages and removes its visual");
        check(level.getBlockState(floor).is(Blocks.STONE),"Meteor leaves terrain intact");
        check(blastEdge.getHealth()<100&&blastOutside.getHealth()==20,"Expanded meteor blast hits nine blocks out and excludes eleven blocks");
        check(Gravity.range(p)==64&&Gravity.meteorRadius(p)==10,"Final-tier Gravity targeting and expanded blast radius");
        clock(level,level.getGameTime()+121);p.getFoodData().setFoodLevel(20);
        Gravity.press(p,1);clock(level,level.getGameTime()+7);Gravity.heartbeat(p);Gravity.tickPlayer(p);
        check(Gravity.riding(p),"Final-tier long ride starts");
        clock(level,level.getGameTime()+2399);Gravity.heartbeat(p);Gravity.tickPlayer(p);check(Gravity.riding(p),"Rock ride remains active just before two-minute limit");
        clock(level,level.getGameTime()+1);Gravity.heartbeat(p);Gravity.tickPlayer(p);check(!Gravity.riding(p),"Rock ride ends at two-minute limit");
        for(Element element:Element.values())Mastery.grant(p,element,3);
        check(Gravity.range(p)==80&&Gravity.meteorRadius(p)==14&&Gravity.rideTicks(p)==3600&&Gravity.guardTicks(p)==400&&Gravity.guardRocks(p)==10,"All-four mastery expands reach, meteor, ride and guard");
        check(Math.abs(Gravity.meleeProtection(p)-.8)<.001&&Math.abs(Gravity.projectileProtection(p)-.95)<.001,"All-four mastery strengthens Orbit Guard defense");
        FruitClaims.load(server);check(Gravity.unlocked(p),"Gravity claim survives ownership reload");
        check(Dark.consume(p,Relics.darkFruit()),"Dark can become Gravity owner's second fruit");
        Dark.choose(p,"gravity");Dark.grantFruit(p,"gravity",2);check(Gravity.selected(p)&&Gravity.tier(p)==2&&CombatNetwork.selection(p)==10,"Dark selection and mastery dispatch support captured Gravity");
        FruitClaims.releaseOnDeath(p);check(FruitClaims.owner("gravity")==null&&!Gravity.unlocked(p)&&!Gravity.riding(p)&&!Gravity.guarding(p),"Death releases Gravity and clears temporary forms");
        var fruitCreeper=EntityTypes.CREEPER.create(level,EntitySpawnReason.EVENT);fruitCreeper.snapTo(-8,y+18,20);FruitCreepers.assignGravity(fruitCreeper);level.addFreshEntity(fruitCreeper);
        fruitCreeper.hurtServer(level,p.damageSources().playerAttack(p),100);
        check(level.getEntitiesOfClass(ItemEntity.class,fruitCreeper.getBoundingBox().inflate(3)).stream().anyMatch(item->Relics.kind(item.getItem()).equals("fruit:gravity")),"Gravity Fruitborn creeper drops its correctly marked fruit");
        t.discard();group.discard();outside.discard();hidden.discard();blastEdge.discard();blastOutside.discard();Gravity.clear();FruitCreepers.clear();
    }


    private void checkFruitArtwork(ServerLevel level){
        for(String type:Dark.FRUITS){
            ItemStack fruit=Relics.fruit(type);
            var expected=net.minecraft.resources.Identifier.fromNamespaceAndPath("creeperborn","fruit_"+type);
            check(expected.equals(fruit.get(DataComponents.ITEM_MODEL)),"New "+type+" fruit has its own item appearance");
            check(!Relics.updateFruitModel(fruit),"Appearance refresh is idempotent");
            String token=UUID.randomUUID().toString();ItemStack captured=Relics.captured(type,token,2);
            captured.remove(DataComponents.ITEM_MODEL);
            check(Relics.updateFruitModel(captured)&&expected.equals(captured.get(DataComponents.ITEM_MODEL)),"Old captured "+type+" fruit appearance migrates");
            check(Relics.captureToken(captured).equals(token)&&Relics.captureTier(captured)==2&&Relics.kind(captured).equals("fruit:"+type),"Artwork migration preserves capture and mastery metadata");
        }
        ItemStack plain=new ItemStack(Items.CHORUS_FRUIT);var vanilla=plain.get(DataComponents.ITEM_MODEL);
        check(!Relics.updateFruitModel(plain)&&java.util.Objects.equals(vanilla,plain.get(DataComponents.ITEM_MODEL)),"Ordinary chorus fruit keeps vanilla appearance");
        Player p=player(level);ItemStack old=Relics.gravityFruit();old.remove(DataComponents.ITEM_MODEL);p.addItem(old);
        ItemStack held=Relics.opFruit();held.remove(DataComponents.ITEM_MODEL);p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,held);
        ItemStack cursor=Relics.darkFruit();cursor.remove(DataComponents.ITEM_MODEL);p.containerMenu.setCarried(cursor);
        Relics.refreshFruitModels(p);
        check(held.get(DataComponents.ITEM_MODEL).toString().equals("creeperborn:fruit_op")&&cursor.get(DataComponents.ITEM_MODEL).toString().equals("creeperborn:fruit_dark"),"Offhand and cursor fruit appearances refresh");
        boolean migrated=false;for(int i=0;i<p.getInventory().getContainerSize();i++){ItemStack item=p.getInventory().getItem(i);if(Relics.kind(item).equals("fruit:gravity"))migrated=net.minecraft.resources.Identifier.fromNamespaceAndPath("creeperborn","fruit_gravity").equals(item.get(DataComponents.ITEM_MODEL));}
        check(migrated,"Existing inventory fruit appearances refresh");
    }


    private void checkStringFruit(ServerLevel level){
        StringFruit.clear();Player p=player(level);p.snapTo(-8,y+18,8);p.setYRot(0);p.setXRot(0);
        check(StringFruit.consume(p,Relics.stringFruit())&&StringFruit.tier(p)==1&&CombatNetwork.selection(p)==11,"String fruit has unique authoritative controls");
        check(WaterRules.vulnerable(p)&&!StringFruit.consume(player(level),Relics.stringFruit()),"String has water curse and unique ownership");
        FruitClaims.load(server);check(StringFruit.unlocked(p),"String claim survives world reload");
        check(StringFruit.cast(p,1,0).contains("tier")&&StringFruit.cast(p,2,0).contains("tier"),"String X/C progression gating");
        Zombie t=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);t.snapTo(-8,y+18,14);t.setNoAi(false);
        t.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);t.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);t.setHealth(100);level.addFreshEntity(t);
        check(StringFruit.cast(p,0,0).equals("Five-Color Slash!")&&t.getHealth()==94,"String slash hits aimed enemy");
        check(StringFruit.cast(p,0,0).contains("recovering"),"String slash cooldown");
        StringFruit.grant(p,2);check(StringFruit.parasiteTicks(p)==100,"Tier two Parasite lasts five seconds");
        check(StringFruit.cast(p,1,19).contains("one second")&&!StringFruit.controlled(t),"Parasite requires one-second attachment");
        check(StringFruit.cast(p,1,20).contains("attached")&&StringFruit.controlling(p)&&StringFruit.controlled(t)&&t.isNoAi(),"Parasite controls hostile mob and stops vanilla AI");
        var before=t.position();t.move(net.minecraft.world.entity.MoverType.SELF,new net.minecraft.world.phys.Vec3(2,0,0));check(t.position().equals(before),"Puppet cannot move itself outside the control driver");
        var body=p.position();p.setPos(p.getX()+2,p.getY(),p.getZ());check(p.position().equals(body),"Possession leaves caster body fixed");
        clock(level,level.getGameTime()+101);StringFruit.tickPlayer(p);check(!StringFruit.controlling(p)&&!StringFruit.controlled(t)&&!t.isNoAi(),"Parasite timeout releases mob and restores AI");
        StringFruit.grant(p,3);check(StringFruit.parasiteTicks(p)==400&&StringFruit.knightTicks(p)==1200,"Mastery grants twenty-second Parasite and one-minute Knight");
        check(StringFruit.controlDirection(0,0,1).x<-.99&&StringFruit.controlDirection(90,0,1).z<-.99,"Puppet right strafe follows Minecraft camera axes");
        check(StringFruit.controlDirection(0,1,0).z>.99&&StringFruit.controlDirection(90,1,0).x<-.99,"Puppet forward follows camera yaw");
        p.getFoodData().setFoodLevel(20);check(StringFruit.cast(p,0,40).equals("Overheat!"),"Mastered held Z remains Overheat without own Birdcage");
        clock(level,level.getGameTime()+200);StringFruit.tickEffects();p.getFoodData().setFoodLevel(20);
        check(StringFruit.cast(p,1,0).contains("Glide"),"String Glide starts at rest");
        var anchor=p.position().add(0,0,8);
        check(StringFruit.glideVelocity(p,anchor,0,true).lengthSqr()==0,"Glide neutral input hovers");
        check(StringFruit.glideVelocity(p,anchor,1,true).z>.6&&StringFruit.glideVelocity(p,anchor,1,false).lengthSqr()==0,"Glide W moves and stale input stops");
        Mastery.grant(p,Element.FIRE,3);Progress.select(p,Element.FIRE);
        StringFruit.tickPlayer(p);check(StringFruit.gliding(p),"Mastered String Glide persists when selecting elements");
        Creeperborn.ABILITIES.clear();Creeperborn.ABILITIES.move(p,1);Creeperborn.ABILITIES.cast(p);StringFruit.tickPlayer(p);
        check(StringFruit.gliding(p),"Casting Flame Ring preserves mastered String Glide");Creeperborn.ABILITIES.clear();
        p.addTag("cb_mode_fruit");StringFruit.cast(p,1,0);check(!StringFruit.gliding(p),"Returning to String and tapping X still ends glide");
        for(int x=-24;x<=8;x++)for(int z=0;z<=30;z++)level.setBlockAndUpdate(BlockPos.containing(x,y+17,z),Blocks.STONE.defaultBlockState());
        check(StringFruit.cast(p,2,7).startsWith("Birdcage!")&&StringFruit.awakened(p),"Own Birdcage enables awakened attacks");
        check(StringFruit.cast(p,0,0).equals("Five-Color Slash!"),"Awakened Five-Color Claw casts inside Birdcage");
        for(int color=3;color<=7;color++){String name="cb_string_beam_"+color;check(level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class,p.getBoundingBox().inflate(50)).stream().anyMatch(d->d.getCustomName()!=null&&d.getCustomName().getString().equals(name)),"Awakened claw retains colored strand "+color);}
        var surface=StringFruit.terrainOrigin(p,t.getEyePosition(),0,6);
        check(surface!=null&&surface.y<t.getEyeY(),"Awakened attack anchors to real ground");
        check(StringFruit.cast(p,0,39).contains("2-second"),"God Thread requires full charge in Birdcage");
        clock(level,level.getGameTime()+200);t.setHealth(100);t.damageCooldownTime=0;
        StringFruit.press(p,0);
        for(int i=0;i<20;i++){clock(level,level.getGameTime()+1);StringFruit.heartbeat(p);StringFruit.tickPlayer(p);}
        check(StringFruit.chargeThreadCount(p)>=18&&t.getHealth()==100,"God Thread builds many real surface bundles without pre-release damage");
        int charging=StringFruit.chargeThreadCount(p);
        for(int i=0;i<20;i++){clock(level,level.getGameTime()+1);StringFruit.heartbeat(p);StringFruit.tickPlayer(p);}
        check(StringFruit.chargeThreadCount(p)==charging&&charging<=24,"Holding charge reuses a bounded field of threads");
        StringFruit.release(p,0);
        check(StringFruit.activeGodSpears(p)==charging&&StringFruit.chargeThreadCount(p)==0,"God Thread launches the gathered environment bundles and clears charge displays");
        for(int i=0;i<26;i++){clock(level,level.getGameTime()+1);StringFruit.tickEffects();}
        check(t.getHealth()<100&&t.getHealth()>=76,"God Thread is a real bounded damaging spear barrage");
        StringFruit.cast(p,2,7);clock(level,level.getGameTime()+260);StringFruit.tickEffects();
        check(!StringFruit.awakened(p),"Closing cage returns Z to normal attacks");
        Zombie parasiteVictim=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);parasiteVictim.snapTo(t.getX(),t.getY(),t.getZ()+2);parasiteVictim.setNoAi(true);parasiteVictim.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);level.addFreshEntity(parasiteVictim);
        t.setYHeadRot(180);check(StringFruit.possess(p,t,100),"Parasite attack test takes control");
        StringFruit.input(p,new StringControlPayload(t.getId(),0,0,0));StringFruit.input(p,new StringControlPayload(t.getId(),32,0,0));float hp=parasiteVictim.getHealth();StringFruit.tickPlayer(p);
        check(t.getLookAngle().z>.99&&t.getYHeadRot()==0,"Puppet head, camera and attack aim follow input yaw");check(parasiteVictim.getHealth()<hp,"Parasite attack input damages aimed enemy");StringFruit.cancelInput(p);parasiteVictim.discard();
        p.getFoodData().setFoodLevel(20);check(StringFruit.cast(p,2,0).contains("summoned"),"Black Knight and Spider Web summon together");
        check(StringFruit.damage(p,p.damageSources().playerAttack(player(level)),8)==2,"Spider Web reduces incoming entity damage by seventy-five percent");
        check(StringFruit.cast(p,2,0).contains("control")&&StringFruit.controlling(p),"C pilots the existing Knight");
        Zombie knight=level.getEntitiesOfClass(Zombie.class,p.getBoundingBox().inflate(10)).stream().filter(StringFruit::isKnight).findFirst().orElseThrow();
        Zombie knightVictim=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);knightVictim.snapTo(knight.getX(),knight.getY(),knight.getZ()+3);knightVictim.setNoAi(true);knightVictim.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);level.addFreshEntity(knightVictim);
        clock(level,level.getGameTime()+20);float knightHp=knightVictim.getHealth();StringFruit.input(p,new StringControlPayload(knight.getId(),32,0,0));StringFruit.tickPlayer(p);
        check(knightVictim.getHealth()<knightHp,"Piloted Black Knight attack damages aimed enemy");knightVictim.discard();
        StringFruit.cancelInput(p);check(!StringFruit.controlling(p),"Cancel restores camera control state");
        clock(level,level.getGameTime()+700);p.getFoodData().setFoodLevel(20);
        check(StringFruit.cast(p,2,7).startsWith("Birdcage!")&&StringFruit.cageCount()==1,"Birdcage creates persistent arena");
        StringFruit.press(p,0);for(int i=0;i<12;i++){clock(level,level.getGameTime()+1);StringFruit.heartbeat(p);StringFruit.tickPlayer(p);}
        check(StringFruit.chargeThreadCount(p)>0,"A later God Thread charge creates fresh environmental threads");
        StringFruit.cancelInput(p);check(StringFruit.chargeThreadCount(p)==0,"Cancel removes all gathered threads");
        var origin=p.position();p.setPos(origin.x+110,origin.y,origin.z);check(p.position().equals(origin),"Caster cannot escape own cage via absolute position");
        Player enemy=player(level);enemy.snapTo(origin.x+5,origin.y,origin.z);var trapped=enemy.position();enemy.setPos(origin.x+110,origin.y,origin.z);check(enemy.position().equals(trapped),"Enemy cannot teleport across cage");
        Player outsider=player(level);outsider.snapTo(origin.x+110,origin.y,origin.z); // initial location may be inside; gate must prevent crossing as well.
        check(StringFruit.crosses(origin.add(-110,0,0),origin.add(110,0,0),origin,100),"Teleport across entire cage cannot bypass boundary");
        check(!StringFruit.canTeleport(enemy,server.getLevel(net.minecraft.world.level.Level.NETHER),enemy.position()),"Cage blocks dimension escape");
        Zombie roofVictim=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);
        for(int x=-2;x<=2;x++)for(int z=33;z<=37;z++)level.setBlockAndUpdate(BlockPos.containing(origin.x+x,origin.y+7,origin.z+z),Blocks.STONE.defaultBlockState());
        roofVictim.snapTo(origin.x,origin.y+8,origin.z+35);roofVictim.setNoAi(true);level.addFreshEntity(roofVictim);
        var rooftop=roofVictim.position();float roofHealth=roofVictim.getHealth();
        check(StringFruit.cast(p,2,7).contains("closing"),"Hold C starts physical cage closing");
        for(int i=0;i<199;i++){clock(level,level.getGameTime()+1);StringFruit.tickEffects();}
        check(StringFruit.cageCount()==1&&StringFruit.activeCageRadius(p)>25&&StringFruit.activeCageRadius(p)<26,"Cage contracts to about fifty blocks across");
        clock(level,level.getGameTime()+1);StringFruit.tickEffects();
        check(StringFruit.activeCageRadius(p)==0,"Cage releases its barrier before the merging strings can squish occupants");
        check(roofVictim.position().distanceTo(origin)<25.5&&roofVictim.position().distanceTo(rooftop)>8,"Closing cage drags rooftop mob inward using actual movement; position="+roofVictim.position()+" distance="+roofVictim.position().distanceTo(origin));
        check(roofVictim.getHealth()==roofHealth&&level.getBlockState(BlockPos.containing(origin.x,origin.y+7,origin.z+35)).is(Blocks.STONE),"Cage pull preserves buildings and does not crush targets");
        clock(level,level.getGameTime()+19);StringFruit.tickEffects();check(StringFruit.activeCageRadius(p)==0&&!StringFruit.blocked(roofVictim,origin.add(110,0,0)),"Occupants can escape while cage strings merge");
        clock(level,level.getGameTime()+1);StringFruit.tickEffects();check(StringFruit.cageCount()==1&&StringFruit.activeCageRadius(p)==0,"Merged thread releases occupants and rises");
        clock(level,level.getGameTime()+39);StringFruit.tickEffects();check(StringFruit.cageCount()==1,"Single rising thread has its own exit animation");
        clock(level,level.getGameTime()+1);StringFruit.tickEffects();check(StringFruit.cageCount()==0,"Rising thread cleans up after thirteen seconds total");roofVictim.discard();
        clock(level,level.getGameTime()+700);p.getFoodData().setFoodLevel(20);StringFruit.cast(p,2,7);Dark.suppress(p,60,true);check(StringFruit.cageCount()==0&&!StringFruit.controlling(p),"Nullifying Grasp immediately collapses cage and possession");
        clock(level,level.getGameTime()+61);for(Element e:Element.values())Mastery.grant(p,e,3);
        check(StringFruit.parasiteTicks(p)==460&&StringFruit.knightTicks(p)==1380&&Math.abs(StringFruit.range(p)-46)<.001,"All-four mastery boosts String duration and range fifteen percent");
        Player victim=player(level);victim.snapTo(-8,y+18,13);check(StringFruit.possess(p,victim,20)&&StringFruit.controlled(victim),"Player targets use the same possession state");StringFruit.forget(victim);check(!StringFruit.controlling(p),"Victim disconnect releases controller");
        var claim=FruitClaims.owner("string");FruitClaims.setOwner("gravity",null);check(claim.equals(FruitClaims.owner("string")),"Legacy fruit saves preserve String owner");
        StringFruit.forget(p);check(StringFruit.unlocked(p),"Disconnect cleanup keeps fruit ownership");FruitClaims.releaseOnDeath(p);check(FruitClaims.owner("string")==null&&Mastery.harmony(p),"Death releases String while preserving elemental mastery");
        t.discard();StringFruit.clear();System.out.println("CREEPERBORN_STRING_REGRESSION_PASSED");
    }


    private void checkPaw(ServerLevel level){
        Paw.clear();
        // Earlier Door tests leave a raised floor at eye height; give Paw a clear-sky fixture.
        for(int x=-12;x<=-4;x++)for(int z=4;z<=28;z++)for(int dy=18;dy<=38;dy++)level.setBlockAndUpdate(new BlockPos(x,(int)y+dy,z),Blocks.AIR.defaultBlockState());
        Player p=player(level);p.snapTo(-8,y+18,8);p.setYRot(0);p.setXRot(0);
        check(Paw.consume(p,Relics.pawFruit())&&Paw.tier(p)==1&&CombatNetwork.selection(p)==12,"Paw fruit claims unique server-authoritative controls");
        check(WaterRules.vulnerable(p)&&!Paw.consume(player(level),Relics.pawFruit()),"Paw water curse and unique ownership");
        FruitClaims.load(server);check(Paw.unlocked(p),"Paw ownership persists in legacy-compatible world save");
        for(int i=0;i<2100;i++)check(Paw.launchDistance(p,i)>=20&&Paw.launchDistance(p,i)<=30,"Tier one Paw launch distance");
        Paw.grant(p,2);for(int i=0;i<2100;i++)check(Paw.launchDistance(p,i)>=60&&Paw.launchDistance(p,i)<=80,"Tier two Paw launch distance");
        Paw.grant(p,3);for(int i=0;i<2100;i++){int n=Paw.launchDistance(p,i);check(n>=200&&n<=220||n==300,"Mastered Paw launch range includes rare three hundred");}
        check(Paw.launchDistance(p,0)==300,"Rare mastered launch reaches three hundred");Paw.grant(p,1);
        Zombie t=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);t.snapTo(-8,y+18,14);t.setNoAi(true);t.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);t.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);t.setHealth(100);level.addFreshEntity(t);
        check(Paw.cast(p,0,0).equals("Paw Cannon!"),"Paw Cannon fires");for(int i=0;i<6;i++){clock(level,level.getGameTime()+1);Paw.tickEffects();}
        check(t.getHealth()==96&&Paw.cast(p,0,0).contains("recovering"),"Cannon actually damages aimed target and respects cooldown");
        t.discard();check(Paw.cast(p,0,39).contains("two-second"),"Ursus Shock needs full compression");
        java.util.List<Zombie> shockTargets=new java.util.ArrayList<>();
        for(int[] offset:new int[][]{{0,3},{0,-3},{3,0},{-3,0},{0,6}}){Zombie mob=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);mob.snapTo(-8+offset[0],y+18,8+offset[1]);mob.setNoAi(true);mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);level.addFreshEntity(mob);shockTargets.add(mob);}
        check(Paw.cast(p,0,40).equals("Ursus Shock!"),"Shock releases around caster");
        for(int i=0;i<shockTargets.size();i++){check(shockTargets.get(i).getHealth()==(i<4?12:20),"Shock hits front/back/both sides and respects radius: "+i);shockTargets.get(i).discard();}
        for(int rank:new int[]{2,3}){
            clock(level,level.getGameTime()+220);Paw.grant(p,rank);p.getFoodData().setFoodLevel(20);p.snapTo(-8,y+32,8);int radius=rank==2?10:20;
            java.util.List<Zombie> targets=new java.util.ArrayList<>();
            for(double offset:new double[]{radius-.5,radius+.5}){var mob=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);mob.snapTo(-8,y+32,8+offset);mob.setNoAi(true);mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);mob.setHealth(100);level.addFreshEntity(mob);targets.add(mob);}
            check(Paw.cast(p,0,40).equals("Ursus Shock!")&&targets.get(0).getHealth()<100&&targets.get(1).getHealth()==100,"Shock tier "+rank+" actual damage boundary has radius "+radius);
            for(var mob:targets)mob.discard();
        }
        Paw.grant(p,1);p.snapTo(-8,y+18,8);p.getFoodData().setFoodLevel(20);
        var orphan=EntityTypes.BLOCK_DISPLAY.create(level,EntitySpawnReason.EVENT);orphan.setCustomName(net.minecraft.network.chat.Component.literal("cb_paw_1"));orphan.snapTo(-8,y+18,12);level.addFreshEntity(orphan);orphan.tickCount=3;orphan.baseTick();check(orphan.isRemoved(),"Native display tick cleans legacy untracked paws without the new tag");
        var ordinary=EntityTypes.BLOCK_DISPLAY.create(level,EntitySpawnReason.EVENT);ordinary.setCustomName(net.minecraft.network.chat.Component.literal("player artwork"));ordinary.tickCount=3;ordinary.baseTick();check(!ordinary.isRemoved(),"Paw watchdog preserves unrelated displays");ordinary.discard();

        Player attacker=player(level);attacker.snapTo(-8,y+18,10);check(Paw.cast(p,2,0).contains("Guard"),"Paw guard opens timed window");
        var arrow=EntityTypes.ARROW.create(level,EntitySpawnReason.EVENT);arrow.snapTo(-8,y+19,10);arrow.setOwner(attacker);arrow.setDeltaMovement(0,0,-1);level.addFreshEntity(arrow);
        check(Paw.reflect(p,arrow)&&arrow.getOwner()==p&&arrow.getDeltaMovement().z>1,"Repel Guard reverses incoming projectile and assigns attacker ownership");
        check(!Paw.reflect(p,arrow),"Guard cannot reflect its own returned projectile");float hp=p.getHealth();p.hurtServer(level,p.damageSources().playerAttack(attacker),5);check(p.getHealth()==hp,"Repel Guard blocks actual nearby melee damage");arrow.discard();
        clock(level,level.getGameTime()+50);Paw.grant(p,3);p.setHealth(7);p.getFoodData().setFoodLevel(2);
        p.setYRot(180);p.setYHeadRot(180);Paw.press(p,2);for(int i=0;i<20;i++){clock(level,level.getGameTime()+1);Paw.heartbeat(p);Paw.tickPlayer(p);}
        check(p.getHealth()==p.getMaxHealth()&&p.getFoodData().getFoodLevel()==20&&p.getAbsorptionAmount()==6,"Pain extraction fills health and hunger and grants three temporary hearts at mastery");
        check(p.hasEffect(MobEffects.ABSORPTION)&&Math.abs(Paw.bubbleDamage(p)-15.6)<.01,"Pain damage derives only from actual health restored");
        var bubble=Paw.bubblePosition(p);check(bubble!=null,"Holding C creates a real pain bubble");p.setYRot(90);p.setYHeadRot(90);
        for(int i=0;i<5;i++){clock(level,level.getGameTime()+1);Paw.heartbeat(p);Paw.tickPlayer(p);}
        check(Paw.bubblePosition(p)!=null&&Paw.bubblePosition(p).x<bubble.x-1,"Holding C steers bubble using player aim while body stays free");
        Zombie painTarget=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);var at=p.position().add(p.getLookAngle().scale(14));painTarget.snapTo(at.x,at.y,at.z);painTarget.setNoAi(true);painTarget.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);painTarget.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);painTarget.setHealth(100);level.addFreshEntity(painTarget);
        painTarget.hurtServer(level,p.damageSources().playerAttack(p),25);check(painTarget.getHealth()==75,"Pain fixture enters vanilla damage immunity");
        Paw.release(p,2);check(Paw.bubblePosition(p)==null&&Paw.extract(p).contains("recovering"),"Release fires bubble and saved heal cooldown prevents immediate refill");
        for(int i=0;i<20;i++){clock(level,level.getGameTime()+1);Paw.tickEffects();}
        check(painTarget.getHealth()==75,"Pain bubble waits through vanilla immunity instead of losing stored damage");painTarget.damageCooldownTime=0;
        for(int i=0;i<3;i++){clock(level,level.getGameTime()+1);Paw.tickEffects();}
        check(Math.abs(painTarget.getHealth()-59.4)<.01,"Off-axis bubble converges on crosshair and retries contact from inside hitbox");painTarget.discard();
        check(Paw.stepCapacity(p)==5&&Paw.stepDistance(p)==50&&Paw.stepCharges(p)==5,"Master has five fifty-block steps");
        var before=p.position();check(Paw.cast(p,1,0).startsWith("Paw Step!"),"Paw Step starts self repulsion");for(int i=0;i<40;i++){clock(level,level.getGameTime()+1);Paw.tickEffects();}
        check(Math.abs(p.position().distanceTo(before)-50)<.1&&!Paw.airborne(p),"Mastered Paw Step moves the real player and ends cleanly");
        p.getFoodData().setFoodLevel(20);
        for(int i=0;i<4;i++)check(Paw.cast(p,1,0).startsWith("Paw Step!"),"Stored steps chain in midair");
        check(Paw.stepCharges(p)==0&&Paw.cast(p,1,0).contains("recovering"),"Five steps exhaust the stored charges");
        Paw.forget(p);check(Paw.stepCharges(p)==0,"Logout cannot refill Paw Step charges");
        clock(level,level.getGameTime()+20);check(Paw.stepCharges(p)==1,"One step recharges after three seconds from first spend");
        clock(level,level.getGameTime()+240);check(Paw.stepCharges(p)==5,"Stored step charges refill to capacity");
        for(Vec3 direction:new Vec3[]{new Vec3(1,.5,1),new Vec3(-1,.7,-1),new Vec3(0,1,0)}){
            var q=Paw.orientation(direction);var right=q.transform(new org.joml.Vector3f(1,0,0));var forward=q.transform(new org.joml.Vector3f(0,0,1));
            check(Math.abs(right.y)<.0001&&forward.distance(new org.joml.Vector3f((float)direction.normalize().x,(float)direction.normalize().y,(float)direction.normalize().z))<.0001,"Paw stays upright and follows aim without roll");
        }
        check(Paw.guardTicks(p)==100,"Mastered Repel Guard lasts five seconds");
        clock(level,level.getGameTime()+200);Paw.tickEffects();check(Paw.visualCount()==0,"All abandoned charge, cannon and impact visuals expire");
        Zombie launched=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);launched.snapTo(-8,y+18,18);launched.setNoAi(true);level.addFreshEntity(launched);p.setYRot(0);p.setYHeadRot(0);var origin=launched.position();
        check(Paw.startFlight(p,launched,20,false)&&Paw.locked(launched),"Paw Launch takes bounded flight authority without changing no-gravity state");
        float launchHealth=launched.getHealth();launched.hurtServer(level,p.damageSources().fall(),50);check(launched.getHealth()==launchHealth,"Launched mobs have actual fall damage immunity");double maxY=origin.y;
        for(int i=0;i<160&&Paw.airborne(launched);i++){clock(level,level.getGameTime()+1);Paw.tickEffects();maxY=Math.max(maxY,launched.getY());}
        check(maxY>origin.y+8&&launched.getZ()>origin.z+19&&!Paw.airborne(launched)&&!launched.isNoGravity(),"Real launch ascends, travels in facing direction, descends and restores native motion");launched.discard();
        for(int distance:new int[]{200,300}){
            Zombie far=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);far.snapTo(-8,y+18,18);far.setNoAi(true);level.addFreshEntity(far);var start=far.position();
            check(Paw.startFlight(p,far,distance,false),"Mastered long flight begins");
            for(int i=0;i<500&&Paw.airborne(far);i++){clock(level,level.getGameTime()+1);Paw.tickEffects();}
            check(!Paw.airborne(far)&&Math.abs(far.getZ()-start.z-distance)<.1&&far.isAlive(),"Paw carries real mob "+distance+" blocks across chunk boundaries and lands safely; z="+far.getZ()+" flying="+Paw.airborne(far));far.discard();
        }
        clock(level,level.getGameTime()+1300);Paw.extract(p);check(Paw.bubbleDamage(p)==0,"Full-health extraction cannot create free damaging pain");Paw.forget(p);check(Paw.unlocked(p)&&Paw.bubblePosition(p)==null,"Logout cleans temporary Paw effects while retaining fruit claim");
        check(Paw.extract(p).contains("recovering"),"Pain healing cooldown survives logout state cleanup");FruitClaims.releaseOnDeath(p);check(FruitClaims.owner("paw")==null&&!Paw.unlocked(p),"Death releases Paw for natural spawning");
        t.discard();Paw.clear();System.out.println("CREEPERBORN_PAW_REGRESSION_PASSED");
    }

    private Zombie tremorTarget(ServerLevel level,double x,double yy,double z){var e=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);e.snapTo(x,yy,z);e.setNoAi(true);e.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);e.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);e.setHealth(200);level.addFreshEntity(e);return e;}
    private void tremorTicks(ServerLevel level,int ticks){for(int i=0;i<ticks;i++){clock(level,level.getGameTime()+1);Tremor.tickEffects();}}
    private void checkTremor(ServerLevel level){
        Tremor.clear();Player p=player(level);p.snapTo(40,y+12,40);p.setYRot(0);p.setXRot(0);p.setYHeadRot(0);
        for(int x=14;x<=66;x++)for(int z=14;z<=80;z++)for(int dy=11;dy<=30;dy++)level.setBlockAndUpdate(new BlockPos(x,(int)y+dy,z),dy==11?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState());
        check(Tremor.consume(p,Relics.tremorFruit())&&Tremor.tier(p)==1&&CombatNetwork.selection(p)==13,"Tremor unique consumption and server controls");
        check(!Tremor.consume(player(level),Relics.tremorFruit())&&WaterRules.vulnerable(p),"Tremor ownership and water rules");FruitClaims.load(server);check(Tremor.unlocked(p),"Tremor claim survives world reload");
        Zombie clickTarget = tremorTarget(level, 40, y+12, 43);
        check(Tremor.clickPunch(p) && clickTarget.getHealth() == 195, "Tremor click punch hits a real target");
        check(!Tremor.clickPunch(p), "Tremor click spam respects punch spacing");
        clickTarget.discard();
        for (int i = 1; i < 9; i++) {
            clock(level, level.getGameTime() + 6);
            check(Tremor.clickPunch(p), "Tremor combo permits punch " + (i + 1));
        }
        clock(level, level.getGameTime() + 29);
        check(!Tremor.clickPunch(p), "Ninth punch starts a 30-tick rest");
        clock(level, level.getGameTime() + 1);
        check(Tremor.clickPunch(p), "Tremor chain restarts after 30 ticks");
        Zombie punch=tremorTarget(level,40,y+12,44);check(Tremor.cast(p,0,0).contains("Quake Punch")&&punch.getHealth()==193,"Quake punch damages real aimed target");check(Tremor.cast(p,0,0).contains("recovering"),"Punch cooldown enforced");punch.discard();
        clock(level,level.getGameTime()+25);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.TRIDENT));Zombie weapon=tremorTarget(level,40,y+12,44);check(Tremor.cast(p,0,0).contains("Kabutowari")&&weapon.getHealth()==193,"Weapon-coated quake strike hits");weapon.discard();p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        check(Tremor.cast(p,0,19).contains("one second"),"Gekishin requires compression");Zombie close=tremorTarget(level,42,y+12,42);check(Tremor.cast(p,0,20).equals("Gekishin!")&&close.getHealth()==188,"Gekishin damages immediate area");check(Tremor.radialCount()==1,"Gekishin schedules outward vibration ripples centered on caster");close.discard();
        Zombie ball=tremorTarget(level,40,y+12,52);check(Tremor.cast(p,1,0).equals("Shock Ball!"),"Shock Ball cast");tremorTicks(level,15);check(ball.getHealth()==193,"Traveling vibration sphere actually hits");ball.discard();
        p.getFoodData().setFoodLevel(20);Zombie sea=tremorTarget(level,40,y+12,46);check(Tremor.cast(p,1,20).contains("ground tremors"),"Tier one Seaquake");tremorTicks(level,45);check(sea.getHealth()<200&&Tremor.pulseCount()==0,"Forward Seaquake hits and ends");sea.discard();
        clock(level,level.getGameTime()+600);Tremor.grant(p,3);p.getFoodData().setFoodLevel(20);Zombie left=tremorTarget(level,30,y+19,52),right=tremorTarget(level,50,y+5,52);
        level.setBlockAndUpdate(new BlockPos(30,(int)y+18,52),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(50,(int)y+4,52),Blocks.STONE.defaultBlockState());BlockPos build=new BlockPos(40,(int)y+12,64),water=new BlockPos(41,(int)y+12,64);level.setBlockAndUpdate(build,Blocks.GOLD_BLOCK.defaultBlockState());level.setBlockAndUpdate(water,Blocks.WATER.defaultBlockState());
        check(Tremor.cast(p,1,20).contains("ground tremors")&&Tremor.pulseCount()==2,"Mastered Seaquake creates exactly two opposing ground fronts");
        tremorTicks(level,20);
        var waveLayers=level.getEntitiesOfClass(Display.BlockDisplay.class,
            new net.minecraft.world.phys.AABB(49,y+3,51,51,y+14,53),
            d -> d.getCustomName()!=null && d.getCustomName().getString().equals("cb_tremor_3"));
        check(waveLayers.stream().anyMatch(d -> Math.abs(d.getY() - (y+12)) < .1)
                && waveLayers.stream().anyMatch(d -> Math.abs(d.getY() - (y+5)) < .1),
            "Seaquake displays both the ledge and its lower floor in the same column");
        tremorTicks(level,25);check(left.getHealth()<200&&right.getHealth()<200&&left.getX()>38&&right.getX()<42&&Tremor.pulseCount()==0,"Opposing waves reach both an upper and a lower terrace");check(level.getBlockState(build).is(Blocks.GOLD_BLOCK)&&level.getBlockState(water).is(Blocks.WATER),"Tsunamis leave builds and real fluids unchanged");left.discard();right.discard();
        p.getFoodData().setFoodLevel(20);for(int i=0;i<8;i++){double a=i*Math.PI/4;int xx=(int)Math.floor(40+Math.cos(a)*11),zz=(int)Math.floor(40+Math.sin(a)*11);level.setBlockAndUpdate(new BlockPos(xx,(int)y+11,zz),(i%2==0?Blocks.GRASS_BLOCK:Blocks.SAND).defaultBlockState());}
        Zombie island=tremorTarget(level,48,y+12,40);
        Zombie upperQuake = tremorTarget(level, 51, y + 22, 40);
        Zombie lowerQuake = tremorTarget(level, 29, y + 4, 40);
        level.setBlockAndUpdate(new BlockPos(51,(int)y+21,40),Blocks.GOLD_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(51,(int)y+5,40),Blocks.LAPIS_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(29,(int)y+3,40),Blocks.STONE.defaultBlockState());check(Tremor.cast(p,2,39).contains("two seconds"),"Island grab needs full charge");check(Tremor.cast(p,2,40).contains("Island Shaking")&&island.getHealth()==176,"Island Shaking applies real radial quake damage");
        check(upperQuake.getHealth()==176 && lowerQuake.getHealth()==176,
            "Island Shaking hits grounded hostiles eleven blocks above and eight below the caster");
        island.discard();upperQuake.discard();lowerQuake.discard();
        check(Tremor.radialCount()==1,"Island burst schedules expanding circular terrain rings");tremorTicks(level,7);
        check(Tremor.groundStates().stream().anyMatch(b->b.is(Blocks.GRASS_BLOCK))&&Tremor.groundStates().stream().anyMatch(b->b.is(Blocks.SAND)),"Island Shaking copies actual grass and sand block states into native display pieces");
        check(Tremor.groundStates().stream().anyMatch(b -> b.is(Blocks.GOLD_BLOCK))
                && Tremor.groundStates().stream().anyMatch(b -> b.is(Blocks.LAPIS_BLOCK)),
            "Island Shaking lifts the real material on both exposed floors of a stacked column");
        Zombie slam=tremorTarget(level,42,y+12,40);var origin=p.position();check(Tremor.cast(p,2,0).contains("Gurash")&&Tremor.airborne(p),"Gurash takes bounded server flight authority");p.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(4,0,0));check(p.position().equals(origin),"Native movement cannot interrupt quake launch");check(Tremor.immune(p,p.damageSources().fall()),"Gurash grants temporary fall immunity");tremorTicks(level,30);check(!Tremor.airborne(p)&&slam.getHealth()==182&&p.position().distanceTo(origin)<1.2,"Gurash rises and strikes real ground without breaking floor");slam.discard();
        p.getFoodData().setFoodLevel(20);Tremor.press(p,0);for(int i=0;i<10;i++){clock(level,level.getGameTime()+1);Tremor.heartbeat(p);Tremor.tickPlayer(p);}check(Tremor.chargeCount(p)==2&&Tremor.chargePositions(p).get(0).distanceTo(Tremor.chargePositions(p).get(1))>1,"Gekishin creates two separated hand-centered vibration spheres");check(Tremor.chargeCirclePosition(p)!=null&&Tremor.chargeCirclePosition(p).subtract(p.position()).multiply(1,0,1).lengthSqr()<.0001,"Gekishin also charges a full circle around caster");Tremor.cancelInput(p);check(Tremor.chargeCount(p)==0&&Tremor.chargeCirclePosition(p)==null,"Cancel clears hands and surrounding charge circle");
        Tremor.press(p,1);for(int i=0;i<10;i++){clock(level,level.getGameTime()+1);Tremor.heartbeat(p);Tremor.tickPlayer(p);}check(Tremor.chargeCount(p)==2,"Seaquake also charges around both hands");Tremor.cancelInput(p);
        Tremor.press(p,2);for(int i=0;i<40;i++){clock(level,level.getGameTime()+1);Tremor.heartbeat(p);Tremor.tickPlayer(p);}check(Tremor.chargeCount(p)==1&&Tremor.chargePositions(p).get(0).subtract(p.position()).multiply(1,0,1).lengthSqr()<.0001,"Island Shaking charges a circle centered around the player");Tremor.cancelInput(p);
        tremorTicks(level,50);check(Tremor.radialCount()==0&&Tremor.visualCount()==0,"Quake, wave and canceled-charge geometry fully expires");
        Tremor.forget(p);check(Tremor.cast(p,1,20).contains("recovering"),"Logout cannot reset powerful quake cooldowns");
        p.addTag("cb_fruit_suppressed_"+(level.getGameTime()+100));check(Tremor.cast(p,0,0).contains("unavailable"),"Dark nullification disables Tremor");for(String tag:java.util.Set.copyOf(p.entityTags()))if(tag.startsWith("cb_fruit_suppressed_"))p.removeTag(tag);
        check(Dark.fruitTier(p,"tremor")==3&&Relics.kind(Relics.captured("tremor",java.util.UUID.randomUUID().toString(),2)).equals("fruit:tremor"),"Dark capture recognizes Tremor mastery and artwork");
        FruitClaims.releaseOnDeath(p);check(FruitClaims.owner("tremor")==null&&!Tremor.unlocked(p),"Death releases Tremor for natural spawning");
        var creeper=EntityTypes.CREEPER.create(level,EntitySpawnReason.EVENT);creeper.snapTo(40,y+12,45);FruitCreepers.assignTremor(creeper);level.addFreshEntity(creeper);check(FruitCreepers.fruit(creeper)&&FruitCreepers.tremor(creeper),"Tremor Fruitborn variant tracks correctly");FruitCreepers.died(creeper,p.damageSources().playerAttack(p));check(creeper.entityTags().contains("cb_fruit_dropped"),"Unclaimed Tremor Fruitborn drops fruit once");creeper.discard();
        Tremor.clear();System.out.println("CREEPERBORN_TREMOR_REGRESSION_PASSED");
    }

    private void pairTicks(ServerLevel level,int ticks,LivingEntity... targets){for(int i=0;i<ticks;i++){clock(level,level.getGameTime()+1);for(var e:targets)if(e.damageCooldownTime>0)e.damageCooldownTime--;PairPowers.tickEffects();}}
    private void checkLoveSand(ServerLevel level){
        PairPowers.clear();for(int x=80;x<=120;x++)for(int z=80;z<=132;z++)for(int dy=11;dy<=18;dy++)level.setBlockAndUpdate(new BlockPos(x,(int)y+dy,z),dy==11?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState());
        Player love=player(level),sand=player(level);love.snapTo(100,y+12,100);sand.snapTo(110,y+12,100);love.setYRot(0);love.setXRot(0);sand.setYRot(0);sand.setXRot(0);
        check(PairPowers.consume(love,Relics.loveFruit(),"love")&&PairPowers.consume(sand,Relics.sandFruit(),"sand"),"Both new fruits claim independent owners");check(!PairPowers.consume(love,Relics.sandFruit(),"sand")&&!PairPowers.consume(player(level),Relics.loveFruit(),"love"),"Unique ownership and fruit-slot limits apply to both");
        FruitClaims.load(server);check(PairPowers.unlocked(love,"love")&&PairPowers.unlocked(sand,"sand")&&CombatNetwork.selection(love)==14&&CombatNetwork.selection(sand)==15,"Both claims survive reload and route separate controls");check(WaterRules.vulnerable(love)&&WaterRules.vulnerable(sand)&&PairPowers.sandCapacity(sand)==3,"Both inherit water curse and Sand starts with three drifts");
        Zombie target=tremorTarget(level,100,y+12,104);target.setNoAi(false);check(PairPowers.cast(love,"love",0,0).contains("Pistol Kiss"),"Pistol Kiss fires");pairTicks(level,6,target);check(target.getHealth()==196&&PairPowers.buildup(target)==40,"Heart projectile deals real damage and adds stone buildup");check(PairPowers.cast(love,"love",0,0).contains("recovering"),"Love tap cooldown enforced");
        PairPowers.grant(love,"love",3);clock(level,level.getGameTime()+30);target.damageCooldownTime=0;love.getFoodData().setFoodLevel(20);check(PairPowers.cast(love,"love",0,19).contains("one second"),"Love held move needs charge");check(PairPowers.cast(love,"love",0,20).contains("Beam")&&PairPowers.buildup(target)==100&&PairPowers.frozen(target),"Mastered Love beam fully petrifies its live target");target.damageCooldownTime=0;check(PairPowers.cast(love,"love",1,0).contains("Perfume")&&PairPowers.frozen(target)&&target.isNoAi(),"Perfume kick damages a statue while native mob AI remains suspended");var pos=target.position();target.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(3,0,0));check(target.position().equals(pos),"Petrification blocks actual movement");target.damageCooldownTime=0;check(PairPowers.cast(love,"love",2,20).contains("1 shattered")&&!PairPowers.frozen(target)&&!target.isNoAi(),"Stone Breaker damages and releases statue while restoring AI");
        target.damageCooldownTime=0;check(PairPowers.cast(love,"love",0,0).contains("Kiss"),"Kiss can hit released target");pairTicks(level,6,target);check(PairPowers.buildup(target)==0&&!PairPowers.frozen(target),"Recovery window prevents immediate petrification chaining");target.discard();
        for(int rank=1;rank<=3;rank++){
            clock(level,level.getGameTime()+300);PairPowers.grant(love,"love",rank);love.getFoodData().setFoodLevel(20);Zombie ordinary=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);ordinary.snapTo(100,y+12,104);ordinary.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);level.addFreshEntity(ordinary);
            for(int hit=0;hit<(rank==3?2:3);hit++){clock(level,level.getGameTime()+20);ordinary.damageCooldownTime=0;check(PairPowers.cast(love,"love",0,0).contains("Kiss"),"Normal zombie petrification fixture casts kiss");pairTicks(level,6,ordinary);}
            check(ordinary.isAlive()&&PairPowers.frozen(ordinary),"Tier "+rank+" petrifies an ordinary 20-health zombie before killing it: hp="+ordinary.getHealth()+" buildup="+PairPowers.buildup(ordinary));
            pairTicks(level,rank==3?105:25,ordinary);check(PairPowers.frozen(ordinary),"Mob statue survives human reaction and one-second finisher charge");ordinary.damageCooldownTime=0;PairPowers.press(love,2);for(int tick=0;tick<20;tick++){pairTicks(level,1,ordinary);PairPowers.heartbeat(love);PairPowers.tickPlayer(love);}PairPowers.release(love,2);check(!PairPowers.frozen(ordinary)&&!ordinary.isAlive(),"Actual charged Stone Breaker finishes ordinary zombie statue at tier "+rank);ordinary.discard();
        }
        PairPowers.grant(love,"love",3);clock(level,level.getGameTime()+300);
        love.getFoodData().setFoodLevel(20);var origin=love.position();check(PairPowers.cast(love,"love",2,0).contains("Heart Step")&&Math.abs(love.position().distanceTo(origin)-8)<.01,"Mastered Heart Step actually dodges eight blocks");level.setBlockAndUpdate(new BlockPos(100,(int)y+12,110),Blocks.STONE.defaultBlockState());level.setBlockAndUpdate(new BlockPos(100,(int)y+13,110),Blocks.STONE.defaultBlockState());clock(level,level.getGameTime()+50);check(PairPowers.cast(love,"love",2,0).contains("Heart Step")&&love.getZ()<110,"Heart Step respects whole-body wall collision");level.setBlockAndUpdate(new BlockPos(100,(int)y+12,110),Blocks.AIR.defaultBlockState());level.setBlockAndUpdate(new BlockPos(100,(int)y+13,110),Blocks.AIR.defaultBlockState());love.snapTo(100,y+12,100);
        Zombie arrows=tremorTarget(level,100,y+12,112);check(PairPowers.cast(love,"love",1,20).contains("Slave Arrow"),"Heart arrow fan releases");pairTicks(level,14,arrows);check(arrows.getHealth()<200&&PairPowers.buildup(arrows)>0,"Arrow fan actually hits and builds petrification");arrows.discard();
        clock(level,level.getGameTime()+200);love.getFoodData().setFoodLevel(20);Zombie blocked=tremorTarget(level,100,y+12,112);for(int dy=12;dy<=14;dy++)level.setBlockAndUpdate(new BlockPos(100,(int)y+dy,106),Blocks.STONE.defaultBlockState());PairPowers.cast(love,"love",0,20);check(blocked.getHealth()==200,"Love beam cannot damage through solid wall");for(int dy=12;dy<=14;dy++)level.setBlockAndUpdate(new BlockPos(100,(int)y+dy,106),Blocks.AIR.defaultBlockState());blocked.discard();
        Player victim=player(level);victim.snapTo(100,y+12,104);victim.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);victim.setHealth(200);check(level.addFreshEntity(victim),"PvP petrification fixture joins entity queries");for(int i=0;i<2;i++){clock(level,level.getGameTime()+20);victim.damageCooldownTime=0;love.getFoodData().setFoodLevel(20);PairPowers.cast(love,"love",0,0);pairTicks(level,6,victim);}check(PairPowers.frozen(victim),"Player reaches full petrification through actual heart hits: health="+victim.getHealth()+" buildup="+PairPowers.buildup(victim));pairTicks(level,41,victim);check(PairPowers.frozen(victim),"Mastered player petrification lasts beyond two seconds");pairTicks(level,20,victim);check(!PairPowers.frozen(victim),"Mastered player petrification ends within three seconds");clock(level,level.getGameTime()+20);victim.damageCooldownTime=0;love.getFoodData().setFoodLevel(20);PairPowers.cast(love,"love",0,0);pairTicks(level,6,victim);check(PairPowers.buildup(victim)==0,"Player recovery window rejects new stone buildup");victim.discard();
        clock(level,level.getGameTime()+200);check(level.addFreshEntity(sand),"Sand owner joins PvP query fixture");sand.snapTo(100,y+12,104);sand.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);sand.setHealth(200);PairPowers.tickPlayer(sand);love.getFoodData().setFoodLevel(20);sand.damageCooldownTime=0;PairPowers.cast(love,"love",0,20);clock(level,level.getGameTime()+20);sand.damageCooldownTime=0;PairPowers.cast(love,"love",0,0);pairTicks(level,6,sand);sand.damageCooldownTime=0;PairPowers.cast(love,"love",1,0);check(PairPowers.frozen(sand),"Love can petrify an active Sand fruit owner");PairPowers.tickPlayer(sand);check(PairPowers.frozen(sand),"Sand's automatic interruption cleanup cannot erase incoming petrification");pairTicks(level,61,sand);check(!PairPowers.frozen(sand),"Incoming petrification still expires at its real time limit");sand.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(20);sand.setHealth(20);
        PairPowers.grant(sand,"sand",3);sand.snapTo(100,y+12,100);sand.getFoodData().setFoodLevel(20);Zombie blade=tremorTarget(level,100,y+12,106);check(PairPowers.cast(sand,"sand",0,0).contains("Spada"),"Desert Spada casts");sand.removeTag("cb_mode_fruit");PairPowers.tickPlayer(sand);pairTicks(level,8,blade);check(blade.getHealth()==193,"Cast Sand blade finishes and damages after switching to elements");sand.addTag("cb_mode_fruit");blade.discard();
        clock(level,level.getGameTime()+30);sand.getFoodData().setFoodLevel(20);java.util.List<Zombie> line=new java.util.ArrayList<>();for(int z:new int[]{106,111,116})line.add(tremorTarget(level,100,y+12,z));PairPowers.cast(sand,"sand",0,0);pairTicks(level,20,line.toArray(LivingEntity[]::new));for(var mob:line){check(mob.getHealth()==193,"One Desert Spada pierces each enemy exactly once");mob.discard();}
        Zombie trap=tremorTarget(level,100,y+12,106);sand.setXRot(20);check(PairPowers.cast(sand,"sand",0,20).contains("Girasole"),"Aimed quicksand casts on native ground");sand.setXRot(0);double trapZ=trap.getZ();pairTicks(level,12,trap);check(trap.getZ()<trapZ-.3&&trap.hasEffect(MobEffects.SLOWNESS),"Quicksand actually pulls and slows enemy above unchanged ground");trap.discard();PairPowers.forget(sand);
        Zombie carried=tremorTarget(level,100,y+12,106);double carriedZ=carried.getZ();check(PairPowers.cast(sand,"sand",1,0).equals("Sables!"),"Sables casts");sand.removeTag("cb_mode_fruit");PairPowers.tickPlayer(sand);pairTicks(level,30,carried);sand.addTag("cb_mode_fruit");check(carried.getZ()>carriedZ+12&&carried.getY()>y+12,"Traveling sand tornado carries an actual enemy a short distance");carried.discard();PairPowers.forget(sand);
        sand.getFoodData().setFoodLevel(20);Zombie storm=tremorTarget(level,102,y+12,100);check(PairPowers.cast(sand,"sand",1,39).contains("two seconds"),"Desert Storm requires full two-second charge");check(PairPowers.cast(sand,"sand",1,40).contains("Storm"),"Desert Storm casts");pairTicks(level,25,storm);check(storm.getHealth()<200&&storm.hasEffect(MobEffects.BLINDNESS),"Storm chips health and reduces enemy visibility");storm.discard();PairPowers.forget(sand);check(PairPowers.cast(sand,"sand",1,40).contains("recovering"),"Logout cannot reset Sand Storm cooldown");
        BlockPos build=new BlockPos(105,(int)y+11,106),water=new BlockPos(108,(int)y+12,106);level.setBlockAndUpdate(build,Blocks.OAK_PLANKS.defaultBlockState());level.setBlockAndUpdate(water,Blocks.WATER.defaultBlockState());sand.getFoodData().setFoodLevel(20);sand.setHealth(7);Zombie burial=tremorTarget(level,100,y+12,105);burial.setNoAi(false);check(PairPowers.cast(sand,"sand",2,20).contains("Coffin")&&PairPowers.rooted(burial)&&burial.isNoAi(),"Desert Drain assembles a sand coffin and pauses target AI");var buried=burial.position();burial.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(2,0,0));check(burial.position().equals(buried),"Coffin blocks actual movement");check(!StringFruit.possess(love,burial,100),"Parasite cannot replace a coffin restraint and corrupt original AI state");love.getFoodData().setFoodLevel(20);PairPowers.cast(love,"love",0,20);check(PairPowers.buildup(burial)==0&&PairPowers.coffinCount()==1,"Love buildup cannot stack a second AI restraint over Sand Coffin");sand.removeTag("cb_mode_fruit");PairPowers.tickPlayer(sand);check(PairPowers.rooted(burial)&&PairPowers.coffinCount()==1,"Switching to elements preserves cast Sand Coffin");Shackles.bind(sand,burial,40);check(Shackles.rooted(burial)&&PairPowers.rooted(burial),"Earth shackles combo with an already running Sand burial");pairTicks(level,90,burial);sand.addTag("cb_mode_fruit");Shackles.tick();check(!PairPowers.rooted(burial)&&!burial.isNoAi()&&burial.getHealth()<190&&sand.getHealth()>7&&sand.getHealth()<=13,"Burial drains, heals within cap, finishes and restores original mob AI");burial.discard();check(level.getBlockState(build).is(Blocks.OAK_PLANKS)&&level.getBlockState(water).is(Blocks.WATER),"Sand effects preserve builds and actual fluids");
        clock(level,level.getGameTime()+300);sand.getFoodData().setFoodLevel(20);Zombie distant=tremorTarget(level,100,y+12,107.5);check(PairPowers.cast(sand,"sand",2,20).contains("Coffin")&&PairPowers.rooted(distant),"Mastered Sand Coffin reaches a real enemy seven and a half blocks away");PairPowers.forget(sand);distant.discard();
        clock(level,level.getGameTime()+300);sand.getFoodData().setFoodLevel(20);sand.setHealth(7);Zombie immune=tremorTarget(level,100,y+12,105);immune.hurtServer(level,sand.damageSources().playerAttack(sand),100);immune.damageCooldownTime=1000;PairPowers.cast(sand,"sand",2,20);pairTicks(level,90,immune);check(sand.getHealth()==7&&immune.getHealth()==100,"Rejected drain damage cannot create free healing");immune.discard();
        clock(level,level.getGameTime()+300);sand.getFoodData().setFoodLevel(20);Player coffinPlayer=player(level);coffinPlayer.snapTo(100,y+12,104);coffinPlayer.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);coffinPlayer.setHealth(200);check(level.addFreshEntity(coffinPlayer),"PvP coffin fixture joins entity queries");PairPowers.cast(sand,"sand",2,20);check(PairPowers.rooted(coffinPlayer),"Player enters short sand coffin");pairTicks(level,41,coffinPlayer);check(!PairPowers.rooted(coffinPlayer),"Player coffin always releases within two seconds");coffinPlayer.discard();
        clock(level,level.getGameTime()+300);sand.getFoodData().setFoodLevel(20);check(level.addFreshEntity(love),"Love owner joins PvP coffin fixture");love.snapTo(100,y+12,104);love.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);love.setHealth(200);PairPowers.tickPlayer(love);PairPowers.cast(sand,"sand",2,20);check(PairPowers.rooted(love),"Sand can coffin an active Love fruit owner");PairPowers.tickPlayer(love);check(PairPowers.rooted(love),"Love's automatic interruption cleanup cannot erase an incoming coffin");pairTicks(level,41,love);check(!PairPowers.rooted(love),"Coffin releases the Love owner at its real time limit");love.snapTo(110,y+12,100);love.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(20);love.setHealth(20);
        sand.getFoodData().setFoodLevel(20);check(PairPowers.sandCapacity(sand)==5&&PairPowers.sandCharges(sand)==5,"Mastery grants five Sand Drift charges");for(int i=0;i<5;i++){sand.snapTo(100,y+12,100);check(PairPowers.cast(sand,"sand",2,0).contains("Sand Drift")&&Math.abs(sand.getZ()-116)<.01,"Each Sand Drift actually travels sixteen clear blocks");}check(PairPowers.sandCharges(sand)==0&&PairPowers.cast(sand,"sand",2,0).contains("recovering"),"Exhausted drift charges block movement");PairPowers.forget(sand);check(PairPowers.sandCharges(sand)==0,"Logout preserves spent drift charges");clock(level,level.getGameTime()+60);check(PairPowers.sandCharges(sand)==1,"One drift charge returns after three seconds");sand.snapTo(100,y+12,100);
        clock(level,level.getGameTime()+300);sand.getFoodData().setFoodLevel(20);Zombie interrupted=tremorTarget(level,100,y+12,105);interrupted.setNoAi(false);PairPowers.cast(sand,"sand",2,20);PairPowers.forget(sand);check(!PairPowers.rooted(interrupted)&&!interrupted.isNoAi(),"Interruption releases coffin and restores native AI immediately");interrupted.discard();
        love.getFoodData().setFoodLevel(20);PairPowers.press(love,0);for(int i=0;i<10;i++){clock(level,level.getGameTime()+1);PairPowers.heartbeat(love);PairPowers.tickPlayer(love);}check(PairPowers.visualCount()>0,"Love held input creates real charging heart");PairPowers.cancelInput(love);pairTicks(level,70);PairPowers.forget(love);PairPowers.forget(sand);check(PairPowers.visualCount()==0&&PairPowers.fieldCount()==0&&PairPowers.coffinCount()==0,"Both fruits fully clean up effects and control state");
        for(int keys:new int[]{1,2,4,8,9,5}){Vec3 v=PairPowers.dodgeDirection(0,keys);check(Math.abs(v.length()-1)<.0001,"Diagonal dodge direction is normalized");}
        check(PairPowers.dodgeDirection(0,8).x<-.99&&PairPowers.dodgeDirection(90,8).z<-.99&&PairPowers.dodgeDirection(0,2).z<-.99,"Dodges follow Minecraft right/back axes at different camera yaw");
        clock(level,level.getGameTime()+200);love.snapTo(100,y+12,100);love.setYRot(0);love.getFoodData().setFoodLevel(20);PairPowers.press(love,2,8);PairPowers.release(love,2);check(love.getX()<92.1&&Math.abs(love.getZ()-100)<.01,"Real Heart Step input moves right instead of toward look direction");
        clock(level,level.getGameTime()+200);sand.snapTo(100,y+12,100);sand.setYRot(0);sand.getFoodData().setFoodLevel(20);PairPowers.press(sand,2,2);PairPowers.release(sand,2);check(sand.getZ()<84.1&&Math.abs(sand.getX()-100)<.01,"Real Sand Drift input moves backward");
        PairPowers.forget(love);PairPowers.forget(sand);
        sand.addTag("cb_fruit_suppressed_"+(level.getGameTime()+100));check(PairPowers.cast(sand,"sand",0,0).contains("unavailable"),"Dark suppression disables new powers");for(String t:java.util.Set.copyOf(sand.entityTags()))if(t.startsWith("cb_fruit_suppressed_"))sand.removeTag(t);
        FruitClaims.releaseOnDeath(love);java.util.UUID token=java.util.UUID.randomUUID();FruitClaims.setOwner("love",token);Player captured=player(level);check(PairPowers.consume(captured,Relics.captured("love",token.toString(),2),"love")&&PairPowers.tier(captured,"love")==2,"Captured Love transfers reserved claim and retained tier");FruitClaims.load(server);check(PairPowers.unlocked(sand,"sand")&&PairPowers.unlocked(captured,"love"),"Capturing Love preserves independent Sand owner in world save");FruitClaims.releaseOnDeath(captured);FruitClaims.releaseOnDeath(sand);love.discard();sand.discard();
        for(String f:java.util.List.of("love","sand")){var c=EntityTypes.CREEPER.create(level,EntitySpawnReason.EVENT);c.snapTo(100,y+12,110);if(f.equals("love"))FruitCreepers.assignLove(c);else FruitCreepers.assignSand(c);level.addFreshEntity(c);FruitCreepers.died(c,love.damageSources().playerAttack(love));check(c.entityTags().contains("cb_fruit_dropped"),"New Fruitborn drops unclaimed "+f+" fruit");c.discard();}
        PairPowers.clear();System.out.println("CREEPERBORN_LOVE_SAND_REGRESSION_PASSED");
    }

    private void azureTicks(ServerLevel level,Player owner,int ticks,LivingEntity... targets){for(int i=0;i<ticks;i++){clock(level,level.getGameTime()+1);for(var e:targets)if(e.damageCooldownTime>0)e.damageCooldownTime--;Azure.tickPlayer(owner);Azure.tickEffects();}}
    private void checkAzure(ServerLevel level){
        Player p=player(level);p.snapTo(200,y+12,200);p.setYRot(0);p.setXRot(0);p.getFoodData().setFoodLevel(20);
        for(int x=185;x<=215;x++)for(int z=170;z<=275;z++){level.setBlock(new BlockPos(x,(int)y+11,z),Blocks.STONE.defaultBlockState(),3);for(int dy=12;dy<18;dy++)level.setBlock(new BlockPos(x,(int)y+dy,z),Blocks.AIR.defaultBlockState(),3);}
        var weapon=new ItemStack(Items.DIAMOND_SWORD);p.setItemInHand(InteractionHand.MAIN_HAND,weapon);check(Azure.consume(p,Relics.azureFruit()),"Azure fruit consumes and claims ownership");check(!Azure.consume(player(level),Relics.azureFruit()),"Only one living Azure owner per world");FruitClaims.load(server);check(Azure.unlocked(p)&&CombatNetwork.selection(p)==18&&WaterRules.vulnerable(p),"Azure claim survives reload, controls route and water curse applies");
        check(Azure.form(p)==1,"Eating Azure starts default emerging Hybrid without a transformation key");check(Azure.cast(p,2,20).contains("mastery"),"Full dragon requires mastery");Zombie clap=tremorTarget(level,203,y+12,200);check(Azure.cast(p,2,0).contains("Thunderclap")&&clap.getHealth()==194,"Tier-one C tap is a damaging radial Thunderclap, not a human toggle");clap.discard();check(((Azure.flags(p)>>2)&3)==1,"Emerging model flags carry tier one");azureTicks(level,p,21);int kanabos=0;for(int slot=0;slot<p.getInventory().getContainerSize();slot++){ItemStack item=p.getInventory().getItem(slot);if(net.minecraft.resources.Identifier.fromNamespaceAndPath("creeperborn","azure_kanabo").equals(item.get(net.minecraft.core.component.DataComponents.ITEM_MODEL))){kanabos++;check(item.is(Items.NETHERITE_SWORD)&&net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(p.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS),item)==9,"Kanabo is a real enchanted netherite sword");}}check(kanabos==1,"Azure grants one usable kanabo without replacing held sword");
        ItemStack club=ItemStack.EMPTY;for(int slot=0;slot<p.getInventory().getContainerSize();slot++)if(Azure.kanabo(p.getInventory().getItem(slot)))club=p.getInventory().getItem(slot);
        p.setItemInHand(InteractionHand.MAIN_HAND,club);Zombie plated=tremorTarget(level,200,y+12,202),plain=tremorTarget(level,202,y+12,202);
        for(Zombie target:new Zombie[]{plated,plain})target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(20);
        check(Azure.kanaboArmor(p.damageSources().playerAttack(p),10,4)>4,"Kanabo held-item piercing calculation: "+Azure.kanabo(p.getMainHandItem()));plated.hurtServer(level,p.damageSources().playerAttack(p),10);p.setItemInHand(InteractionHand.MAIN_HAND,weapon);plain.hurtServer(level,p.damageSources().playerAttack(p),10);
        check(plated.getHealth()<plain.getHealth(),"Kanabo Piercing VI increases actual damage through armor: "+plated.getHealth()+" vs "+plain.getHealth());
        p.setItemInHand(InteractionHand.MAIN_HAND,club);p.setHealth(20);p.damageCooldownTime=0;float thornsBefore=plain.getHealth();plain.damageCooldownTime=0;p.hurtServer(level,plain.damageSources().mobAttack(plain),4);check(plain.getHealth()<thornsBefore,"Held kanabo Thorns III retaliates against an actual melee attacker");
        p.setItemInHand(InteractionHand.MAIN_HAND,weapon);p.setHealth(20);plated.discard();plain.discard();
p.setItemInHand(InteractionHand.MAIN_HAND,club);Zombie slashA=tremorTarget(level,200,y+12,220),slashB=tremorTarget(level,200,y+12,227);check(Azure.kanaboSlashRange(p)==32&&Azure.kanaboSlash(p).contains("Lightning Slash"),"Kanabo right click launches long-range lightning slash");check(Azure.kanaboSlash(p).contains("recovering"),"Slash has independent bounded cooldown");azureTicks(level,p,16,slashA,slashB);check(slashA.getHealth()<200&&slashB.getHealth()<200,"Lightning slash damages multiple enemies far beyond melee reach");slashA.discard();slashB.discard();azureTicks(level,p,30);p.setItemInHand(InteractionHand.MAIN_HAND,weapon);
Azure.grant(p,2);check(Azure.kanaboSlashRange(p)==48,"Tier two increases lightning slash range");check(((Azure.flags(p)>>2)&3)==2,"Tier two evolves existing Hybrid appearance");Azure.grant(p,3);check(((Azure.flags(p)>>2)&3)==3,"Mastery evolves existing Hybrid appearance");
        int foodBefore=p.getFoodData().getFoodLevel();clock(level,level.getGameTime()+5000);Azure.tickPlayer(p);check(Azure.form(p)==1&&p.getFoodData().getFoodLevel()==foodBefore,"Default Hybrid has no timer or idle hunger drain");Progress.consume(p,Relics.heart(Element.AIR));Progress.select(p,Element.AIR);Azure.tickPlayer(p);check(Azure.form(p)==1&&CombatNetwork.selection(p)==Element.AIR.ordinal()&&(Azure.flags(p)&128)==0,"Hybrid appearance persists while R routes attacks to elements");check(Azure.cast(p,0,0).contains("unavailable"),"Element selection cannot trigger Azure moves");p.addTag("cb_mode_fruit");
        Player attacker=player(level);p.setHealth(20);p.damageCooldownTime=0;p.hurtServer(level,p.damageSources().playerAttack(attacker),10);check(Math.abs(p.getHealth()-16.5)<.01,"Mastered Hybrid scales reduce ordinary real damage by sixty-five percent");
        for(Element element:Element.values())Mastery.grant(attacker,element,3);p.damageCooldownTime=0;p.setHealth(20);Abilities.strike(level,attacker,p,Element.EARTH,10,0);check(Math.abs(p.getHealth()-8.5)<.01,"Actual Harmony elemental attack bypasses Azure scales");p.setHealth(20);
        clock(level,level.getGameTime()+50);p.getFoodData().setFoodLevel(20);Zombie bagua=tremorTarget(level,200,y+12,206);check(Azure.cast(p,0,0).contains("Thunder Bagua"),"Hybrid Bagua casts");check(bagua.getHealth()==172&&p.getZ()>200,"Bagua rush moves and damages real target");check(Azure.cast(p,0,0).contains("recovering"),"Bagua server cooldown enforced");bagua.discard();p.snapTo(200,y+12,200);
        clock(level,level.getGameTime()+110);p.getFoodData().setFoodLevel(20);Zombie charged=tremorTarget(level,200,y+12,204),farCharged=tremorTarget(level,200,y+12,212);check(Azure.cast(p,0,20).contains("Destroyer"),"Hybrid charged Bagua selected");azureTicks(level,p,7,charged,farCharged);check(farCharged.getHealth()==156,"Destroyer Bagua reaches an enemy twelve blocks ahead");farCharged.discard();check(charged.getHealth()==156,"Heavy overhead smash applies real forty-four damage");charged.discard();
        clock(level,level.getGameTime()+110);p.getFoodData().setFoodLevel(20);Zombie gust=tremorTarget(level,200,y+12,225);check(Azure.cast(p,1,0).contains("Demolition Gust")&&Azure.shotCount()==5,"Hybrid fans five intertwined lightning blades");azureTicks(level,p,18,gust);check(gust.getHealth()<200,"Lightning blades hit distant enemy");gust.discard();Azure.stopOwned(p);check(p.getMainHandItem()==weapon&&p.getMainHandItem().is(Items.DIAMOND_SWORD),"Transforming and attacking preserves actual held weapon");
        clock(level,level.getGameTime()+200);p.getFoodData().setFoodLevel(20);check(Azure.cast(p,2,20).contains("5:00")&&Azure.form(p)==2&&Azure.remaining(p)==6000,"Mastered Full Dragon lasts exactly five minutes");check(Azure.proxyCount()==12,"Long dragon has bounded hittable body segments");check(p.getY()>=y+15,"Dragon transformation takes off clear of the floor");check(!new AzureFlightPayload(128,0,0).valid()&&!new AzureFlightPayload(0,Float.NaN,0).valid()&&new AzureFlightPayload(17,90,-20).valid(),"Per-tick flight validates controls and finite aim");check(Azure.flightMotion(0,0,3).lengthSqr()==0&&Azure.flightMotion(0,0,0).lengthSqr()==0,"Opposing flight keys and no keys hover instead of drifting");azureTicks(level,p,31);Vec3 hover=p.position();azureTicks(level,p,15);check(p.position().distanceTo(hover)<.01,"Dragon hovers with no movement input");for(int i=0;i<8;i++){Azure.input(p,17);azureTicks(level,p,1);}check(p.getZ()>hover.z+4&&p.getY()>hover.y+3,"W and Jump move dragon forward and up");Azure.input(p,0);hover=p.position();azureTicks(level,p,12);check(p.position().distanceTo(hover)<.01,"Releasing flight controls returns to stationary hover");check(Azure.maxBodyGap(p)<=1.051,"Articulated dragon sections remain overlapped with no body gaps");long dragonBefore=Azure.remaining(p);Progress.select(p,Element.AIR);azureTicks(level,p,25);check(Azure.form(p)==2&&Azure.remaining(p)==dragonBefore-25&&CombatNetwork.selection(p)==Element.AIR.ordinal(),"Dragon and its running timer persist while using elements");Azure.flightInput(p,new AzureFlightPayload(17,0,0));Vec3 elementFlight=p.position();azureTicks(level,p,1);check(p.getZ()>elementFlight.z&&p.getY()>elementFlight.y,"Per-tick dragon flight works while elements are selected");Azure.input(p,0);Zombie elementTarget=tremorTarget(level,p.getX(),p.getY(),p.getZ()+10);Creeperborn.ABILITIES.move(p,0);Creeperborn.ABILITIES.cast(p);check(elementTarget.getHealth()<200,"Actual element bolt reaches enemy instead of targeting the dragon owner's hidden hitbox");elementTarget.discard();p.addTag("cb_mode_fruit");check(Azure.remaining(p)<dragonBefore,"Returning to fruit controls does not refresh the dragon timer");
        LivingEntity proxy=level.getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(40)).stream().filter(Azure::proxy).findFirst().orElseThrow();for(int i=0;i<8;i++)proxy.tick();check(proxy.isInvisible()&&proxy.hasEffect(MobEffects.INVISIBILITY)&&proxy.getCustomName().getString().startsWith("cb_azure_hitbox:"),"Hitbox stays invisible through real native living-entity ticks and carries synced render safeguard");p.setHealth(20);p.damageCooldownTime=0;proxy.hurtServer(level,attacker.damageSources().playerAttack(attacker),10);check(Math.abs(p.getHealth()-17)<.01,"Striking a dragon body proxy damages owner through seventy percent scales");p.setHealth(20);
        p.getFoodData().setFoodLevel(20);clock(level,level.getGameTime()+100);p.setYRot(0);p.setXRot(0);azureTicks(level,p,25);Zombie breath=tremorTarget(level,p.getX(),p.getY(),p.getZ()+35);check(Azure.cast(p,0,0).contains("Bolo Breath"),"Dragon replaces Bagua with Bolo Breath");azureTicks(level,p,22,breath);check(breath.getHealth()==166&&breath.isOnFire(),"Dragon breath hits and burns distant enemy");breath.discard();clock(level,level.getGameTime()+200);p.getFoodData().setFoodLevel(20);Zombie storm=tremorTarget(level,p.getX(),p.getY(),p.getZ()+45);check(Azure.cast(p,1,20).contains("storm projectile"),"Dragon twister launches instead of trapping storm at caster");azureTicks(level,p,30,storm);check(storm.getHealth()<200,"Travelling dragon twister reaches a distant enemy");storm.discard();
        clock(level,level.getGameTime()+200);p.getFoodData().setFoodLevel(20);check(Azure.cast(p,2,0).contains("Torch"),"Dragon C tap activates Flame Dragon Torch");Azure.input(p,64);Azure.input(p,0);check(Azure.cast(p,0,0).contains("Bolo Breath"),"Torch leaves Z assigned to Bolo Breath");Zombie finisher=tremorTarget(level,p.getX(),p.getY(),p.getZ()+5);check(Azure.cast(p,2,0).contains("Flame Bagua"),"Second C tap launches the rising dragon finisher");azureTicks(level,p,14,finisher);check(finisher.getHealth()<200&&Azure.form(p)==2&&Azure.proxyCount()==12,"Ultimate damages enemy and retains dragon body until its normal limit");finisher.discard();
        clock(level,level.getGameTime()+100);p.getFoodData().setFoodLevel(20);Azure.cast(p,2,20);clock(level,level.getGameTime()+50);Azure.cast(p,2,20);azureTicks(level,p,31);check(Azure.cast(p,2,0).contains("recovering"),"Ultimate cooldown persists across form switches");long expiry=level.getGameTime()+Azure.remaining(p);clock(level,expiry);Azure.tickPlayer(p);check(Azure.form(p)==1&&Azure.proxyCount()==0,"Dragon expires and removes hittable proxies at timer boundary");
        clock(level,level.getGameTime()+100);p.getFoodData().setFoodLevel(20);Azure.cast(p,2,20);p.removeTag("cb_mode_fruit");Azure.tickPlayer(p);check(Azure.form(p)==2&&Azure.proxyCount()==12&&Azure.locked(p),"Switching to elements keeps dragon body and flight active");Dark.suppress(p,20,true);Azure.tickPlayer(p);check(Azure.form(p)==0&&Azure.proxyCount()==0&&!Azure.locked(p),"Dark suppression fully removes active dragon helpers");clock(level,level.getGameTime()+21);p.addTag("cb_mode_fruit");Azure.stopOwned(p);Azure.tickEffects();check(Azure.visualCount()==0&&Azure.shotCount()==0,"Azure leaves no orphan body or attack visuals");
        FruitClaims.releaseOnDeath(p);check(FruitClaims.owner("azure")==null&&!Azure.unlocked(p),"Death releases Azure ownership and progression");UUID token=UUID.randomUUID();FruitClaims.setOwner("azure",token);Player captured=player(level);check(Azure.consume(captured,Relics.captured("azure",token.toString(),2))&&Azure.tier(captured)==2,"Dark capture transfers Azure ownership with retained tier");FruitClaims.load(server);check(Azure.unlocked(captured),"Captured Azure claim survives reload");FruitClaims.releaseOnDeath(captured);
        var creeper=EntityTypes.CREEPER.create(level,EntitySpawnReason.EVENT);creeper.snapTo(210,y+12,200);FruitCreepers.assignAzure(creeper);level.addFreshEntity(creeper);FruitCreepers.died(creeper,attacker.damageSources().playerAttack(attacker));check(creeper.entityTags().contains("cb_fruit_dropped"),"Unclaimed Azure creeper drops fruit");creeper.discard();
    }
    private void climateTicks(ServerLevel level,int ticks,Player[] owners,LivingEntity... targets){for(int i=0;i<ticks;i++){clock(level,level.getGameTime()+1);for(var e:targets)if(e.damageCooldownTime>0)e.damageCooldownTime--;for(var owner:owners)ClimatePowers.tickPlayer(owner);ClimatePowers.tickEffects();}}
    private static List<Display.BlockDisplay> climateVisuals() {
        try {
            var visuals = ClimatePowers.class.getDeclaredField("visuals");
            visuals.setAccessible(true);
            var result = new ArrayList<Display.BlockDisplay>();
            for (var entry : ((java.util.Map<?,?>)visuals.get(null)).values()) {
                var display = entry.getClass().getDeclaredMethod("display");
                display.setAccessible(true);
                result.add((Display.BlockDisplay)display.invoke(entry));
            }
            return result;
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private void checkIceMagma(ServerLevel level){
        ClimatePowers.clear();for(int x=190;x<=292;x++)for(int z=194;z<=218;z++)for(int dy=11;dy<=17;dy++)level.setBlockAndUpdate(new BlockPos(x,(int)y+dy,z),dy==11?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState());
        Player ice=player(level),magma=player(level);ice.snapTo(200,y+12,200);magma.snapTo(220,y+12,200);ice.setYRot(0);ice.setXRot(0);magma.setYRot(0);magma.setXRot(0);Player[] both={ice,magma};
        check(ClimatePowers.consume(ice,Relics.iceFruit(),"ice")&&ClimatePowers.consume(magma,Relics.magmaFruit(),"magma"),"Ice and Magma claim independent persistent owners");check(!ClimatePowers.consume(ice,Relics.magmaFruit(),"magma")&&!ClimatePowers.consume(player(level),Relics.iceFruit(),"ice"),"New fruits preserve personal and world ownership limits");FruitClaims.load(server);check(ClimatePowers.unlocked(ice,"ice")&&ClimatePowers.unlocked(magma,"magma")&&CombatNetwork.selection(ice)==16&&CombatNetwork.selection(magma)==17,"Both new claims survive reload and route correct controls");check(WaterRules.vulnerable(ice)&&WaterRules.vulnerable(magma),"Ice/Magma inherit the fruit water curse");
        check(new ControlPayload(10,127).validRequest()&&!new ControlPayload(10,128).validRequest()&&!new ControlPayload(11,0).validRequest(),"Continuous steering and struggle packet bounds are validated");
        Zombie spear=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);spear.snapTo(200,y+12,211);spear.setNoAi(true);spear.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);level.addFreshEntity(spear);check(ClimatePowers.cast(ice,"ice",0,0).contains("Ice Spear"),"Ice Spear casts");climateTicks(level,12,both,spear);check(spear.getHealth()==16&&ClimatePowers.buildup(spear)==50,"Spear deals real damage and frost buildup");check(ClimatePowers.cast(ice,"ice",0,0).contains("recovering"),"Spear cooldown enforced");clock(level,level.getGameTime()+8);spear.damageCooldownTime=0;ice.getFoodData().setFoodLevel(20);ClimatePowers.cast(ice,"ice",0,0);climateTicks(level,12,both,spear);check(ClimatePowers.rooted(spear)&&spear.isAlive(),"Repeated spears freeze an ordinary zombie before damage becomes lethal: health="+spear.getHealth()+" frost="+ClimatePowers.buildup(spear));spear.discard();ClimatePowers.stopOwned(ice);
        ClimatePowers.grant(ice,"ice",3);clock(level,level.getGameTime()+200);ice.getFoodData().setFoodLevel(20);Zombie partizan=tremorTarget(level,200,y+12,224);check(ClimatePowers.cast(ice,"ice",0,19).contains("one second"),"Partizan charge gate");check(ClimatePowers.cast(ice,"ice",0,20).contains("Partizan")&&ClimatePowers.shotCount()==7,"Mastered Partizan creates seven converging spears");climateTicks(level,24,both,partizan);check(partizan.getHealth()<200&&ClimatePowers.rooted(partizan),"Mastered spears hit and instantly complete frost: hp="+partizan.getHealth()+" frost="+ClimatePowers.buildup(partizan)+" shots="+ClimatePowers.shotCount());partizan.discard();ClimatePowers.stopOwned(ice);
        ice.getFoodData().setFoodLevel(20);Zombie bird=tremorTarget(level,200,y+12,260);check(ClimatePowers.cast(ice,"ice",1,0).contains("Hawk"),"Ice Hawk casts");climateTicks(level,55,both,bird);check(bird.getHealth()==191&&ClimatePowers.rooted(bird),"Mastered Ice Hawk reaches a real enemy sixty blocks away");bird.discard();ClimatePowers.stopOwned(ice);
        BlockPos build=new BlockPos(230,(int)y+11,202),water=new BlockPos(231,(int)y+11,202);level.setBlockAndUpdate(build,Blocks.GOLD_BLOCK.defaultBlockState());level.setBlockAndUpdate(water,Blocks.WATER.defaultBlockState());
        ice.getFoodData().setFoodLevel(20);Zombie farIce=tremorTarget(level,288,y+12,200);
        Zombie iceUpper = tremorTarget(level, 201.5, y + 20, 202.5);
        Zombie iceLower = tremorTarget(level, 198.5, y + 4, 202.5);
        Zombie airGap = tremorTarget(level, 199.5, y + 24, 202.5);
        level.setBlockAndUpdate(new BlockPos(201,(int)y+19,202),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(198,(int)y+3,202),Blocks.STONE.defaultBlockState());
        check(ClimatePowers.cast(ice,"ice",1,20).contains("Ice Age")&&ClimatePowers.fieldRadius(ice,"ice")==90&&ClimatePowers.fieldRemaining(ice,"ice")==1200,"Mastered Ice Age has ninety-block radius and sixty-second lifetime");climateTicks(level,65,both,farIce);check(farIce.getHealth()==196&&ClimatePowers.rooted(farIce),"Expanding glacier reaches and freezes an actual enemy eighty-eight blocks away");
        check(ClimatePowers.rooted(iceUpper) && ClimatePowers.rooted(iceLower) && airGap.getHealth()==200,
            "Ice Age follows both upper and lower floors and leaves a target suspended above the ground untouched");
        iceUpper.discard();iceLower.discard();airGap.discard();Player attacker=player(level);ice.setHealth(20);ice.damageCooldownTime=0;ice.hurtServer(level,ice.damageSources().playerAttack(attacker),10);check(ClimatePowers.armored(ice)&&Math.abs(ice.getHealth()-16)<.01,"Ice Age armor reduces actual incoming damage by sixty percent");check(ice.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).getValue()>=.29,"Ice Age triples owner movement speed");ice.snapTo(291,y+12,200);climateTicks(level,1,both);check(!ClimatePowers.inIceAge(ice)&&ice.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).getValue()<.11,"Leaving Ice Age removes its speed boost immediately");ice.snapTo(200,y+12,200);climateTicks(level,1,both);check(ClimatePowers.inIceAge(ice)&&ice.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).getValue()>=.29,"Reentering Ice Age restores its speed boost");Progress.consume(ice,Relics.heart(Element.AIR));Progress.select(ice,Element.AIR);long ageRemaining=ClimatePowers.fieldRemaining(ice,"ice");climateTicks(level,10,both,farIce);check(ClimatePowers.armored(ice)&&ClimatePowers.fieldRemaining(ice,"ice")==ageRemaining-10,"Switching to elements preserves Ice Age armor, speed and timer");ice.addTag("cb_mode_fruit");climateTicks(level,1126,both,farIce);check(!ClimatePowers.armored(ice)&&ClimatePowers.fieldRemaining(ice,"ice")==0,"Ice Age and its armor end together at sixty seconds");farIce.discard();check(ice.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).getValue()<.11,"Ice Age speed modifier clears with the field");ice.setHealth(20);
        for(int x=203;x<=209;x++)for(int z=203;z<=209;z++){level.setBlockAndUpdate(new BlockPos(x,(int)y+9,z),Blocks.STONE.defaultBlockState());for(int dy=10;dy<=11;dy++)level.setBlockAndUpdate(new BlockPos(x,(int)y+dy,z),Blocks.WATER.defaultBlockState());}
        clock(level,level.getGameTime()+30);ice.snapTo(201.5,y+14.4,205.5);ice.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(4,-4,0));check(ClimatePowers.sliding(ice)&&!WaterRules.submerged(ice),"Fast diagonal jump catches water surface along its full path: pos="+ice.position()+" sliding="+ClimatePowers.sliding(ice)+" suppressed="+WaterRules.suppressed(ice));ClimatePowers.stopOwned(ice);clock(level,level.getGameTime()+21);ice.snapTo(205.5,y+12.4,205.5);double surface=y+11+level.getFluidState(new BlockPos(205,(int)y+11,205)).getHeight(level,new BlockPos(205,(int)y+11,205));ice.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(0,-.8,0));check(ClimatePowers.sliding(ice)&&ice.getY()>=surface&&!WaterRules.submerged(ice),"Native downward movement automatically catches Ice owner above actual fluid surface: sliding="+ClimatePowers.sliding(ice)+" y="+ice.getY()+" surface="+surface);var paused=ice.position();climateTicks(level,350,both);check(ClimatePowers.sliding(ice)&&ice.position().distanceTo(paused)<.01,"Mastered Slide stays active on a frozen platform while movement pauses");Progress.select(ice,Element.AIR);climateTicks(level,5,both);check(ClimatePowers.sliding(ice)&&CombatNetwork.selection(ice)==Element.AIR.ordinal(),"Ice Slide remains active while element controls are selected");for(int i=0;i<4;i++){ClimatePowers.input(ice,1);climateTicks(level,1,both);}check(ice.getZ()>paused.z+4.9&&!WaterRules.submerged(ice),"Slide resumes from movement input and crosses water without submerging");ice.addTag("cb_mode_fruit");ClimatePowers.input(ice,0);climateTicks(level,1300,both);check(ClimatePowers.sliding(ice),"Mastered slide has no duration limit");ClimatePowers.input(ice,32);check(!ClimatePowers.sliding(ice),"Shift intentionally releases the automatic water platform");ice.snapTo(205.5,y+10.1,205.5);check(WaterRules.suppressed(ice),"Actually submerged Ice owner still has normal fruit suppression");WaterRules.apply(ice);ice.damageCooldownTime=0;ice.setHealth(20);ice.hurtServer(level,ice.damageSources().drown(),4);check(ice.getHealth()==16&&!ClimatePowers.sliding(ice),"Drowning damage remains real after entering water");ice.snapTo(200,y+12,200);ice.setHealth(20);ice.getFoodData().setFoodLevel(20);
        clock(level,level.getGameTime()+24);
        ice.snapTo(197.5,y+21,200.95);
        ice.setYRot(0);
        for (int z=200; z<=202; z++) level.setBlockAndUpdate(new BlockPos(197,(int)y+20,z),Blocks.ICE.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(197,(int)y+19,203),Blocks.STONE.defaultBlockState());
        check(ClimatePowers.cast(ice,"ice",2,0).contains("Ice Slide!"),"Ice Slide starts on a supported high ledge");
        ClimatePowers.input(ice,1);
        climateTicks(level,2,both);
        check(ClimatePowers.sliding(ice) && ice.getY()<y+20.1,"Ice Slide follows a one-block drop: "+ice.position());
        ClimatePowers.input(ice,1);
        climateTicks(level,4,both);
        check(!ClimatePowers.sliding(ice) && ice.getZ()>204,"Ice Slide ends after running off a sharp ledge");
        double edgeY=ice.getY();
        ice.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(0,-.5,0));
        check(ice.getY()<edgeY-.4,"Native vertical movement resumes after leaving the ledge");
        clock(level,level.getGameTime()+24);
        check(ClimatePowers.cast(ice,"ice",2,0).contains("needs ground"),"Ice Slide cannot create a platform in midair");
        for (int z=200; z<=203; z++) {
            level.setBlockAndUpdate(new BlockPos(197,(int)y+20,z),Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(197,(int)y+19,z),Blocks.AIR.defaultBlockState());
        }

        ice.snapTo(200,y+12,200);

        Player prisoner=player(level);prisoner.snapTo(200,y+12,207);prisoner.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);prisoner.setHealth(200);check(level.addFreshEntity(prisoner),"Ice prison PvP fixture joins entity queries");check(ClimatePowers.cast(ice,"ice",2,20).contains("Coffin")&&ClimatePowers.rooted(prisoner)&&ClimatePowers.coffinIntegrity(prisoner)==200,"Ice Coffin freezes instantly with a real breakable shell");var before=prisoner.position();prisoner.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(2,0,0));check(prisoner.position().equals(before),"Coffin blocks native victim movement");for(int i=0;i<18&&ClimatePowers.rooted(prisoner);i++){climateTicks(level,4,both,prisoner);ClimatePowers.input(prisoner,64);}check(!ClimatePowers.rooted(prisoner)&&prisoner.isAlive(),"Continuous attack input lets a player fight out before the ten-second limit");prisoner.discard();
        clock(level,level.getGameTime()+400);ice.getFoodData().setFoodLevel(20);Zombie fullCoffin=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.EVENT);fullCoffin.snapTo(200,y+12,207);fullCoffin.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);level.addFreshEntity(fullCoffin);ClimatePowers.cast(ice,"ice",2,20);climateTicks(level,190,both,fullCoffin);check(ClimatePowers.rooted(fullCoffin),"Ordinary mob can remain inside Ice Coffin for the full ten-second encounter");climateTicks(level,11,both,fullCoffin);check(!ClimatePowers.rooted(fullCoffin)&&!fullCoffin.isAlive(),"Coffin ends with a finishing shatter and releases native state");fullCoffin.discard();
        clock(level,level.getGameTime()+400);ice.getFoodData().setFoodLevel(20);Player rescue=player(level);rescue.snapTo(200,y+12,207);rescue.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);rescue.setHealth(200);level.addFreshEntity(rescue);ClimatePowers.cast(ice,"ice",2,20);for(int i=0;i<3;i++)rescue.hurtServer(level,rescue.damageSources().playerAttack(attacker),10);check(!ClimatePowers.rooted(rescue)&&rescue.getHealth()==200,"An ally can break the ice shell without harming the prisoner");rescue.discard();ClimatePowers.stopOwned(ice);
        ClimatePowers.grant(magma,"magma",3);magma.getFoodData().setFoodLevel(20);Zombie fist=tremorTarget(level,220,y+12,212),splash=tremorTarget(level,222,y+12,212);check(ClimatePowers.cast(magma,"magma",0,0).contains("Magma Fist"),"Large Magma Fist casts");climateTicks(level,14,both,fist,splash);check(fist.getHealth()==179&&splash.getHealth()==179&&fist.isOnFire(),"Large fist hits, splashes nearby enemy and leaves real burning effect");fist.discard();splash.discard();ClimatePowers.stopOwned(magma);
        magma.getFoodData().setFoodLevel(20);Zombie eruption=tremorTarget(level,220,y+12,218);check(ClimatePowers.cast(magma,"magma",0,20).contains("Great Eruption"),"Great Eruption casts");climateTicks(level,20,both,eruption);check(eruption.getHealth()==164,"Charged molten fist deals heavy real damage");eruption.discard();ClimatePowers.stopOwned(magma);
        clock(level,level.getGameTime()+160);
        magma.getFoodData().setFoodLevel(20);
        BlockPos closeWall = new BlockPos(220,(int)y+13,201);
        level.setBlockAndUpdate(closeWall, Blocks.STONE.defaultBlockState());
        Zombie wallSplash = tremorTarget(level,223,y+12,200);
        check(ClimatePowers.cast(magma,"magma",0,20).contains("Great Eruption"),"Great Eruption casts against a wall inside the old spawn offset");
        climateTicks(level,2,both,wallSplash);
        check(ClimatePowers.shotCount()==0 && wallSplash.getHealth()<200,"Eruption strikes nearby terrain and bursts in front of it");
        level.setBlockAndUpdate(closeWall, Blocks.AIR.defaultBlockState());
        wallSplash.discard();
        ClimatePowers.stopOwned(magma);

        clock(level,level.getGameTime()+160);
        magma.getFoodData().setFoodLevel(20);
        magma.snapTo(243.5,y+12,220.5);
        magma.setYRot(0);
        magma.setXRot(0);
        for (int z=220; z<=252; z++) {
            level.setChunkForced(243 >> 4, z >> 4, true);
            level.getChunk(243 >> 4, z >> 4);
            for (int dy=11; dy<=16; dy++) level.setBlockAndUpdate(new BlockPos(243,(int)y+dy,z),Blocks.AIR.defaultBlockState());
        }
        check(ClimatePowers.cast(magma,"magma",0,20).contains("Great Eruption"),"Great Eruption casts with no target in the lane");
        climateTicks(level,24,both);
        var bursts = climateVisuals().stream().filter(display -> !display.isRemoved()
            && display.getCustomName()!=null && display.getCustomName().getString().equals("cb_climate_18")).toList();
        check(ClimatePowers.shotCount()==0 && bursts.size()==1 && Math.abs(bursts.getFirst().getZ()-250.5)<.1,
            "Eruption detonates once at the end of its open-air range");
        ClimatePowers.stopOwned(magma);
        magma.snapTo(220,y+12,200);

        for (int chunk = 200 >> 4; chunk <= 249 >> 4; chunk++) {
            level.setChunkForced(220 >> 4, chunk, true);
            level.getChunk(220 >> 4, chunk);
        }
        for (int z=200; z<=249; z++) {
            level.setBlockAndUpdate(new BlockPos(220,(int)y+11,z),Blocks.STONE.defaultBlockState());
            for (int dy=12; dy<=16; dy++) level.setBlockAndUpdate(new BlockPos(220,(int)y+dy,z),Blocks.AIR.defaultBlockState());
            if (z>=208 && z<=212) level.setBlockAndUpdate(new BlockPos(220,(int)y+12,z),Blocks.STONE.defaultBlockState());
            if (z>=209 && z<=211) level.setBlockAndUpdate(new BlockPos(220,(int)y+13,z),Blocks.STONE.defaultBlockState());
        }
        Zombie houndUpper=tremorTarget(level,220.3,y+14,210.5);
        magma.snapTo(220.3,y+12,200);
        magma.getFoodData().setFoodLevel(20);
        check(ClimatePowers.cast(magma,"magma",1,0).contains("Hound"),"Magma Hound starts along the stepped lane");
        Vec3 lastHound = magma.position();
        for (int tick=0; tick<40; tick++) {
            climateTicks(level,1,both,houndUpper);
            for (var visual : climateVisuals()) if (!visual.isRemoved() && visual.getCustomName()!=null
                    && visual.getCustomName().getString().equals("cb_climate_8")) lastHound = visual.position();
        }
        check(houndUpper.getHealth()==184 && lastHound.z>=247.9,
            "Hound hits the terrace target and travels its full 48 horizontal blocks: "+houndUpper.getHealth()+", last="+lastHound);
        for (int z=208; z<=212; z++) {
            level.setBlockAndUpdate(new BlockPos(220,(int)y+12,z),Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(220,(int)y+13,z),Blocks.AIR.defaultBlockState());
        }
        houndUpper.discard();
        magma.snapTo(220,y+12,200);
        ClimatePowers.stopOwned(magma);
        magma.getFoodData().setFoodLevel(20);Zombie rain=tremorTarget(level,232.1,y+12,200);check(ClimatePowers.cast(magma,"magma",1,39).contains("two seconds"),"Meteor Volcano charge gate");check(ClimatePowers.cast(magma,"magma",1,40).contains("Meteor"),"Meteor Volcano launches around player");climateTicks(level,70,both,rain);check(rain.getHealth()<200&&rain.isOnFire(),"Ascending then descending magma rain damages an enemy around the caster");rain.discard();ClimatePowers.stopOwned(magma);
        magma.getFoodData().setFoodLevel(20);Zombie farMagma=tremorTarget(level,264,y+12,200);
        Zombie magmaUpper = tremorTarget(level, 222.5, y + 20, 202.5);
        Zombie magmaLower = tremorTarget(level, 218.5, y + 4, 202.5);
        level.setBlockAndUpdate(new BlockPos(222,(int)y+19,202),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(218,(int)y+3,202),Blocks.STONE.defaultBlockState());
        check(ClimatePowers.cast(magma,"magma",2,0).contains("Field")&&ClimatePowers.fieldRadius(magma,"magma")==45&&ClimatePowers.fieldRemaining(magma,"magma")==900,"Mastered Magma Field has forty-five-block radius and forty-five-second lifetime");climateTicks(level,45,both,farMagma);check(farMagma.getHealth()<200&&farMagma.isOnFire(),"Expanding magma field actually burns enemy forty-four blocks away");
        check(magmaUpper.getHealth()<200 && magmaLower.getHealth()<200 && magmaUpper.isOnFire() && magmaLower.isOnFire(),
            "Magma Field burns enemies on both levels of the terrain: " + magmaUpper.getHealth() + ", " + magmaLower.getHealth());
        magmaUpper.discard();magmaLower.discard();
        Progress.consume(magma,Relics.heart(Element.FIRE));Progress.select(magma,Element.FIRE);long magmaRemaining=ClimatePowers.fieldRemaining(magma,"magma");climateTicks(level,10,both,farMagma);check(ClimatePowers.fieldRemaining(magma,"magma")==magmaRemaining-10,"Magma Field persists while using elements");magma.addTag("cb_mode_fruit");climateTicks(level,846,both,farMagma);check(ClimatePowers.fieldRemaining(magma,"magma")==0,"Magma Field expires after forty-five seconds");farMagma.discard();check(level.getBlockState(build).is(Blocks.GOLD_BLOCK)&&level.getBlockState(water).is(Blocks.WATER),"Long glacier and magma fields preserve real builds and fluids");
        magma.getFoodData().setFoodLevel(20);magma.setHealth(20);check(ClimatePowers.cast(magma,"magma",2,20).contains("Cloak")&&ClimatePowers.cloaked(magma),"Magma Cloak activates");magma.damageCooldownTime=0;magma.hurtServer(level,magma.damageSources().playerAttack(attacker),10);check(magma.getHealth()==20,"Cloak absorbs ordinary melee without damage");Mastery.grant(attacker,Element.EARTH,3);magma.damageCooldownTime=0;magma.hurtServer(level,magma.damageSources().playerAttack(attacker),10);check(magma.getHealth()==20,"Owning elemental mastery alone does not turn melee into a cloak counter");Abilities.strike(level,attacker,magma,Element.EARTH,10,0);check(Math.abs(magma.getHealth()-15)<.01,"An actual mastered elemental attack pierces cloak at fifty percent damage");
        for(Element e:Element.values())Mastery.grant(attacker,e,3);magma.setHealth(20);magma.damageCooldownTime=0;Abilities.strike(level,attacker,magma,Element.EARTH,10,0);check(Math.abs(magma.getHealth()-8.5)<.01,"Harmony elemental attack pierces cloak at full normal Harmony damage");
        magma.setHealth(20);Progress.select(magma,Element.FIRE);climateTicks(level,5,both);check(ClimatePowers.cloaked(magma),"Magma cloak persists while using elements");for(int i=0;i<110;i++){ClimatePowers.input(magma,16);climateTicks(level,1,both);}check(magma.getY()<=y+32.01&&magma.getY()>=y+31.5,"Ground-fed cloak flight reaches but cannot exceed twenty blocks above launch surface");magma.addTag("cb_mode_fruit");clock(level,level.getGameTime()+250);magma.getFoodData().setFoodLevel(20);Zombie underFlight=tremorTarget(level,220,y+12,205);check(ClimatePowers.cast(magma,"magma",2,0).contains("Field"),"Magma Field can cast from cloak flight");climateTicks(level,25,both,underFlight);check(underFlight.getHealth()<200,"Airborne field projects down onto actual ground instead of floating overhead");underFlight.discard();ClimatePowers.stopOwned(magma);check(!ClimatePowers.locked(magma)&&!ClimatePowers.cloaked(magma),"Ending cloak restores movement and removes immunity");magma.snapTo(220,y+12,200);
        ice.getFoodData().setFoodLevel(20);ClimatePowers.press(ice,0);for(int i=0;i<10;i++){ClimatePowers.heartbeat(ice);climateTicks(level,1,both);}check(ClimatePowers.visualCount()>0,"Held ice input creates charge effect");ClimatePowers.cancelInput(ice);ClimatePowers.stopOwned(ice);ClimatePowers.stopOwned(magma);climateTicks(level,120,both);check(ClimatePowers.visualCount()==0&&ClimatePowers.fieldCount()==0&&ClimatePowers.shotCount()==0,"All new charge, field, projectile, slide and cloak visuals fully clean up");
        check(ClimatePowers.cast(magma,"magma",2,20).contains("recovering"),"Cloak cooldown survives cleanup and reconnect-style state loss");
        FruitClaims.releaseOnDeath(ice);java.util.UUID token=java.util.UUID.randomUUID();FruitClaims.setOwner("ice",token);Player captured=player(level);check(ClimatePowers.consume(captured,Relics.captured("ice",token.toString(),2),"ice")&&ClimatePowers.tier(captured,"ice")==2,"Captured Ice transfers reserved claim and retained mastery");FruitClaims.load(server);check(ClimatePowers.unlocked(captured,"ice")&&ClimatePowers.unlocked(magma,"magma"),"Capture/save preserves both new owners and extended legacy data");FruitClaims.releaseOnDeath(captured);FruitClaims.releaseOnDeath(magma);
        for(String f:java.util.List.of("ice","magma")){var c=EntityTypes.CREEPER.create(level,EntitySpawnReason.EVENT);c.snapTo(220,y+12,210);if(f.equals("ice"))FruitCreepers.assignIce(c);else FruitCreepers.assignMagma(c);level.addFreshEntity(c);FruitCreepers.died(c,attacker.damageSources().playerAttack(attacker));check(c.entityTags().contains("cb_fruit_dropped"),"Unclaimed new Fruitborn drops "+f+" fruit");c.discard();}
        ClimatePowers.clear();System.out.println("CREEPERBORN_ICE_MAGMA_REGRESSION_PASSED");
    }

    private void natureTicks(ServerLevel level,int ticks,Player... owners){for(int i=0;i<ticks;i++){clock(level,level.getGameTime()+1);for(var p:owners)NaturePowers.tickPlayer(p);NaturePowers.tickEffects();}}
    private void checkNature(ServerLevel level){
        NaturePowers.clear();Player tree=player(level),petal=player(level);tree.snapTo(200,y+12,200);petal.snapTo(220,y+12,200);for(Player p:new Player[]{tree,petal}){p.setYRot(0);p.setXRot(0);p.getFoodData().setFoodLevel(20);}
        for(int x=190;x<=235;x++)for(int z=190;z<=235;z++)for(int dy=11;dy<19;dy++)level.setBlock(new BlockPos(x,(int)y+dy,z),dy==11?Blocks.GRASS_BLOCK.defaultBlockState():Blocks.AIR.defaultBlockState(),3);
        check(NaturePowers.consume(tree,Relics.natureFruit("tree"),"tree")&&NaturePowers.consume(petal,Relics.natureFruit("petal"),"petal"),"Both nature fruits consume and claim independently");
        check(!NaturePowers.consume(player(level),Relics.natureFruit("tree"),"tree")&&!NaturePowers.consume(tree,Relics.natureFruit("petal"),"petal"),"Nature fruits preserve world uniqueness and personal fruit slots");
        FruitClaims.load(server);check(NaturePowers.unlocked(tree,"tree")&&NaturePowers.unlocked(petal,"petal")&&CombatNetwork.selection(tree)==19&&CombatNetwork.selection(petal)==20,"Both new claims survive atomic reload and route to distinct controls");
        check(NaturePowers.palette("bamboo_jungle")==8&&NaturePowers.palette("pale_garden")==9&&NaturePowers.palette("cherry_grove")==7&&NaturePowers.palette("mangrove_swamp")==6,"New biome and bamboo wood themes resolve correctly");
        check(NaturePowers.rootedGround(tree)&&NaturePowers.treeScale(tree)==1.6f,"Natural ground enlarges tree form");for(int x=199;x<=201;x++)for(int z=199;z<=201;z++)level.setBlock(new BlockPos(x,(int)y+11,z),Blocks.OAK_PLANKS.defaultBlockState(),3);check(!NaturePowers.rootedGround(tree)&&NaturePowers.treeScale(tree)==1,"Constructed wooden floor cannot count as rooted natural ground");for(int x=199;x<=201;x++)for(int z=199;z<=201;z++)level.setBlock(new BlockPos(x,(int)y+11,z),Blocks.GRASS_BLOCK.defaultBlockState(),3);
        Zombie bolt=tremorTarget(level,200,y+12,210);check(NaturePowers.cast(tree,"tree",0,0).contains("Piercing Root"),"Tier-one root projectile casts");natureTicks(level,8,tree,petal);check(bolt.getHealth()<200,"Root projectile damages an actual enemy ten blocks away");bolt.discard();
        NaturePowers.grant(tree,"tree",3);check(NaturePowers.cast(tree,"tree",2,20).contains("Guardian")&&NaturePowers.giant(tree),"Mastered tree gains giant form");
        check(NaturePowers.formRemaining(tree)==3600&&Math.abs(tree.getEyePosition().y-tree.getY()-4.9)<.01,"Tree form lasts exactly three minutes and aims from its head");check(NaturePowers.damage(tree,tree.damageSources().generic(),10)==3,"Giant tree has strong physical protection");natureTicks(level,1,tree,petal);check(NaturePowers.bodyCount(tree)==3,"Giant tree has three bounded hittable body sections");LivingEntity body=level.getEntitiesOfClass(LivingEntity.class,tree.getBoundingBox().inflate(10)).stream().filter(e->e.getCustomName()!=null&&e.getCustomName().getString().equals("cb_nature_body:"+tree.getUUID())).findFirst().orElseThrow();tree.setHealth(20);tree.damageCooldownTime=0;body.hurtServer(level,tree.damageSources().generic(),10);check(Math.abs(tree.getHealth()-17)<.01,"Striking the visible giant body routes protected damage to its owner");NaturePowers.beginElement(tree,Element.FIRE);float fire=NaturePowers.damage(tree,tree.damageSources().generic(),10);NaturePowers.endElement();NaturePowers.beginDragonFire();float dragon=NaturePowers.damage(tree,tree.damageSources().generic(),10);NaturePowers.endElement();check(fire>3&&dragon>fire,"Elemental fire hurts wood and Dragon fire hurts more");
        Zombie around=tremorTarget(level,196,y+12,200);check(NaturePowers.cast(tree,"tree",1,0).contains("Sweep")&&around.getHealth()<200&&around.getDeltaMovement().x<0,"Giant sweep hits behind or beside owner and pushes outward");around.discard();
        tree.snapTo(202,y+12,201);natureTicks(level,1,tree);Display.BlockDisplay sweep=level.getEntitiesOfClass(Display.BlockDisplay.class,tree.getBoundingBox().inflate(30)).stream().filter(e->e.getCustomName()!=null&&e.getCustomName().getString().startsWith("cb_nature_3|")).findFirst().orElseThrow();check(sweep.position().distanceToSqr(tree.position())<.001,"Forest Sweep stays centered on moving giant owner");tree.snapTo(200,y+12,200);
        Zombie drained=tremorTarget(level,200,y+12,208);tree.setXRot((float)Math.toDegrees(Math.atan2(tree.getEyePosition().y-(y+13),8)));tree.setHealth(12);check(NaturePowers.cast(tree,"tree",0,20).contains("Draining")&&NaturePowers.rooted(drained),"Held tree roots bind real enemy");natureTicks(level,22,tree,petal);check(drained.getHealth()<200&&tree.getHealth()>12,"Draining roots pulse damage and heal owner");NaturePowers.forget(tree);check(!NaturePowers.rooted(drained)&&drained.isNoAi(),"Cleanup releases binds and restores previous AI");drained.discard();
        clock(level,level.getGameTime()+200);tree.getFoodData().setFoodLevel(20);check(NaturePowers.cast(tree,"tree",1,20).contains("Propeller")&&NaturePowers.flying(tree),"Tree flower flight starts");Mastery.grant(tree,Element.AIR,3);Progress.select(tree,Element.AIR);NaturePowers.input(tree,17);Vec3 before=tree.position();natureTicks(level,1,tree);check(NaturePowers.flying(tree)&&tree.getY()>before.y&&tree.getZ()>before.z,"Flower flight moves and persists while elements selected");NaturePowers.forget(tree);tree.addTag("cb_mode_fruit");tree.snapTo(200,y+12,200);
        check(NaturePowers.cast(tree,"tree",2,0).contains("Root Travel")&&NaturePowers.phased(tree),"Natural-ground root travel starts");check(NaturePowers.phaseRange(tree)==120,"Mastered root travel expands to 120 blocks");tree.snapTo(400,y+12,200);natureTicks(level,1,tree);check(tree.getX()<321,"Root travel enforces its range boundary");tree.snapTo(211,y+12,202);natureTicks(level,1,tree);check(NaturePowers.exitPhase(tree,false)&&!NaturePowers.phased(tree)&&!tree.isInvisible()&&Math.abs(tree.getX()-211)<1&&Math.abs(tree.getZ()-202)<1,"Root emergence uses new chosen location rather than entry point");
        clock(level,level.getGameTime()+700);tree.snapTo(200,y+12,200);tree.getFoodData().setFoodLevel(20);NaturePowers.input(tree,17);check(NaturePowers.cast(tree,"tree",2,20).contains("Guardian")&&!NaturePowers.flying(tree),"Tree giant ends old flight state and movement input");tree.setXRot(0);Zombie broadLeft=tremorTarget(level,198.5,tree.getEyePosition().y-.7,204),broadRight=tremorTarget(level,201.5,tree.getEyePosition().y-.7,204);NaturePowers.cast(tree,"tree",0,0);natureTicks(level,3,tree);check(broadLeft.getHealth()<150&&broadRight.getHealth()<150,"Colossal Branch hits multiple offset enemies across its enlarged fist and deals increased damage");broadLeft.discard();broadRight.discard();check(NaturePowers.bodyCount(tree)==3,"Tree giant creates body before form switch");check(NaturePowers.cast(tree,"tree",1,20).contains("Propeller")&&!NaturePowers.giant(tree)&&NaturePowers.flying(tree)&&NaturePowers.bodyCount(tree)==0,"Flower flight replaces giant tree and clears its body hitboxes");check(level.getEntitiesOfClass(Display.BlockDisplay.class,tree.getBoundingBox().inflate(80)).stream().noneMatch(e->e.getCustomName()!=null&&e.getCustomName().getString().startsWith("cb_nature_2|")),"Switching out of giant clears colossal branch projectiles");NaturePowers.forget(tree);
        for(int tier=1;tier<=3;tier++){NaturePowers.grant(petal,"petal",tier);check(NaturePowers.cloneCapacity(petal)==petal.getMaxHealth()*tier,"Clone health scales from original maximum through 1x/2x/3x mastery");petal.getFoodData().setFoodLevel(20);clock(level,level.getGameTime()+200);List<Zombie> targets=new ArrayList<>();for(int i=0;i<12;i++)targets.add(tremorTarget(level,220+(i%3-1)*.7,y+12,205+i/3*.6));check(NaturePowers.cast(petal,"petal",0,0).contains("Clutch"),"Clutch casts at every tier");check(NaturePowers.boundCount()==NaturePowers.clutchCapacity(tier),"Clutch binds 1/4/12 enemies according to mastery");natureTicks(level,21,petal);check(targets.stream().anyMatch(t->t.getHealth()<200),"Clutch damage lands after its arm-wrapping windup");NaturePowers.forget(petal);for(var t:targets)t.discard();}
        petal.getFoodData().setFoodLevel(20);clock(level,level.getGameTime()+500);check(NaturePowers.cast(petal,"petal",2,0).contains("Cuerpo")&&NaturePowers.cloneHealth(petal)==60,"Mastered controlled clone has its own health pool");float health=petal.getHealth();Player attacker=player(level);petal.hurtServer(level,attacker.damageSources().playerAttack(attacker),80);check(petal.getHealth()==health&&NaturePowers.phased(petal)&&NaturePowers.cloneHealth(petal)==0,"Destroyed clone protects actual health and enters petal travel");check(NaturePowers.phaseRange(petal)==48&&NaturePowers.phaseRemaining(petal)==120,"Mastered petal travel grants six seconds and forty-eight blocks");check(NaturePowers.exitPhase(petal,false),"Petal owner chooses an open place to reappear");for(Element e:Element.values())Mastery.grant(petal,e,3);check(NaturePowers.cloneCapacity(petal)==petal.getMaxHealth()*4,"Harmony grants four-times-health clone capacity");
        clock(level,level.getGameTime()+500);petal.getFoodData().setFoodLevel(20);check(NaturePowers.cast(petal,"petal",2,20).contains("Demonio")&&NaturePowers.giant(petal)&&NaturePowers.flying(petal),"Demonio grants giant form and winged flight");check(NaturePowers.formRemaining(petal)==3000&&Math.abs(petal.getEyePosition().y-petal.getY()-3.25)<.01,"Demonio lasts exactly two and a half minutes even in Harmony, with elevated head aiming");check(NaturePowers.cast(petal,"petal",1,20).contains("Spider Net")&&NaturePowers.flying(petal),"Held X in Demonio casts Spider Net without disabling flight");
        check(NaturePowers.cast(petal,"petal",2,8).contains("charging")&&NaturePowers.giant(petal),"Incomplete hold cannot toggle Demonio or dissolve clone");
        NaturePowers.input(petal,17);check(NaturePowers.cast(petal,"petal",2,0).contains("Cuerpo")&&NaturePowers.giant(petal)&&!NaturePowers.phased(petal),"Demonio can start a controlled clone without instantly relocating");
        natureTicks(level,1,petal);LivingEntity ownProxy=level.getEntitiesOfClass(LivingEntity.class,petal.getBoundingBox().inflate(10)).stream().filter(e->NaturePowers.ownedProxy(e,petal)).findFirst().orElseThrow();float cloneBefore=NaturePowers.cloneHealth(petal);petal.hurtServer(level,ownProxy.damageSources().mobAttack((net.minecraft.world.entity.Mob)ownProxy),20);check(NaturePowers.cloneHealth(petal)==cloneBefore,"Own giant hitbox cannot damage controlled clone");
        petal.setDeltaMovement(Vec3.ZERO);ownProxy.push(petal);check(petal.getDeltaMovement().lengthSqr()==0,"Giant hitbox cannot push owner into phantom movement");
        Vec3 stationary=petal.position();natureTicks(level,7,petal);check(petal.position().distanceToSqr(stationary)<.001,"Clone transition clears stale held flight direction");
        petal.hurtServer(level,attacker.damageSources().playerAttack(attacker),1000);check(NaturePowers.phased(petal)&&!NaturePowers.giant(petal)&&!NaturePowers.flying(petal),"Giant clone destruction cleanly leaves flight and giant modes");
        petal.snapTo(228,y+25,200);check(NaturePowers.exitPhase(petal,false)&&Math.abs(petal.getX()-228)<1&&Math.abs(petal.getY()-(y+12))<1,"Petal emergence lands beneath chosen new position even high above ground");
        clock(level,level.getGameTime()+700);petal.getFoodData().setFoodLevel(7);check(NaturePowers.cast(petal,"petal",2,0).contains("Eat")&&!NaturePowers.phased(petal),"Insufficient hunger cannot create a clone that immediately collapses");petal.getFoodData().setFoodLevel(20);NaturePowers.cast(petal,"petal",2,20);
        petal.setXRot(0);petal.setYRot(0);for(int dx=-1;dx<=1;dx++)for(int dy=12;dy<=20;dy++)level.setBlock(new BlockPos(228+dx,(int)y+dy,210),Blocks.STONE.defaultBlockState(),3);Vec3 grappleStart=petal.position();check(NaturePowers.cast(petal,"petal",1,0).contains("Grapple"),"Demonio casts linked-arm grapple toward a wall from head height");natureTicks(level,4,petal);check(petal.getZ()>grappleStart.z+3&&NaturePowers.giant(petal)&&NaturePowers.flying(petal),"Grapple actively pulls flying Demonio instead of being erased by hover");check(NaturePowers.grappleCapacity(1)==1&&NaturePowers.grappleCapacity(2)==3&&NaturePowers.grappleCapacity(3)==5,"Consecutive grapple uses increase to five with mastery");
        for(int chain=1;chain<5;chain++){float yaw=chain%2==0?0:10;petal.setYRot(yaw);String retarget=NaturePowers.cast(petal,"petal",1,0);check(retarget.contains("Grapple"),"Mastered grapple immediately retargets to next surface, use "+(chain+1));check(NaturePowers.grapplesRemaining(petal)==4-chain,"Every successful retarget consumes one stored grapple");check(level.getEntitiesOfClass(Display.BlockDisplay.class,petal.getBoundingBox().inflate(80)).stream().filter(e->e.getCustomName()!=null&&e.getCustomName().getString().startsWith("cb_nature_13|")).count()==1,"Retargeting replaces old arm rope instead of stacking ropes");}
        check(NaturePowers.cast(petal,"petal",1,0).contains("recovering"),"Sixth consecutive grapple waits for cooldown");NaturePowers.forget(petal);check(NaturePowers.grapplesRemaining(petal)==0&&NaturePowers.cast(petal,"petal",1,0).contains("recovering"),"Clearing a form cannot refill spent grapple uses");clock(level,level.getGameTime()+50);petal.setYRot(0);check(NaturePowers.grapplesRemaining(petal)==5&&NaturePowers.cast(petal,"petal",1,0).contains("Grapple"),"Two and a half second cooldown restores all five grapples");NaturePowers.forget(petal);petal.setYRot(180);check(NaturePowers.cast(petal,"petal",1,0).contains("solid surface")&&NaturePowers.grapplesRemaining(petal)==4,"Missed grapple does not spend another use");petal.setYRot(0);petal.getFoodData().setFoodLevel(20);clock(level,level.getGameTime()+700);NaturePowers.cast(petal,"petal",2,20);

        Mastery.grant(petal,Element.AIR,3);Progress.select(petal,Element.AIR);natureTicks(level,1,petal);check(NaturePowers.giant(petal)&&NaturePowers.flying(petal),"Demonio persists while selecting elements");NaturePowers.forget(petal);petal.addTag("cb_mode_fruit");clock(level,level.getGameTime()+700);petal.getFoodData().setFoodLevel(20);NaturePowers.cast(petal,"petal",2,20);clock(level,level.getGameTime()+3000);natureTicks(level,1,petal);check(!NaturePowers.giant(petal)&&!NaturePowers.flying(petal),"Demonio timer expires and ends flight");NaturePowers.forget(petal);
        var traveler=doorPlayer(level,"NatureTraveler");FruitClaims.releaseOnDeath(tree);check(NaturePowers.consume(traveler,Relics.natureFruit("tree"),"tree"),"Server traveler can claim released tree fruit");traveler.snapTo(200,y+12,200);check(NaturePowers.cast(traveler,"tree",2,0).contains("Root Travel")&&traveler.isSpectator(),"Root travel enters real spectator-backed realm");NaturePowers.recover(traveler);check(!traveler.isSpectator()&&!traveler.isInvisible(),"Persistent recovery snapshot restores survival and visibility after interruption");NaturePowers.forget(traveler);FruitClaims.releaseOnDeath(traveler);FruitClaims.releaseOnDeath(petal);check(FruitClaims.owner("tree")==null&&FruitClaims.owner("petal")==null,"Death releases both nature fruit claims");NaturePowers.clear();check(NaturePowers.boundCount()==0&&NaturePowers.visualCount()==0,"All nature constructs clean up");
        var natureBuffer=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),level.registryAccess());var naturePacket=new NatureVisualPayload(42,16384,new Vec3(12,80,-4));NatureVisualPayload.CODEC.encode(natureBuffer,naturePacket);check(NatureVisualPayload.CODEC.decode(natureBuffer).equals(naturePacket),"Grapple target and flags survive network encoding for client prediction");natureBuffer.release();
        System.out.println("CREEPERBORN_TREE_PETAL_REGRESSION_PASSED");
    }

    private void celestialTicks(ServerLevel level,int n,Player... owners){for(int i=0;i<n;i++){clock(level,level.getGameTime()+1);for(Player p:owners)CelestialPowers.tickPlayer(p);CelestialPowers.effects();}}
    private void checkCelestial(ServerLevel level){
        CelestialPowers.clear();Player light=player(level),straw=player(level),attacker=player(level);light.snapTo(300,y+12,300);straw.snapTo(320,y+12,300);attacker.snapTo(340,y+12,300);for(Player p:new Player[]{light,straw,attacker}){p.getFoodData().setFoodLevel(20);p.setYRot(0);p.setXRot(0);}
        for(int x=290;x<=345;x++)for(int z=290;z<=330;z++)for(int dy=11;dy<=20;dy++)level.setBlock(new BlockPos(x,(int)y+dy,z),dy==11?Blocks.GRASS_BLOCK.defaultBlockState():Blocks.AIR.defaultBlockState(),3);
        check(CelestialPowers.consume(light,Relics.celestialFruit("glint"),"glint")&&CelestialPowers.consume(straw,Relics.celestialFruit("straw"),"straw"),"Glint and Straw consume into independent unique fruit slots");FruitClaims.load(server);check(CelestialPowers.unlocked(light,"glint")&&CelestialPowers.unlocked(straw,"straw")&&CombatNetwork.selection(light)==21&&CombatNetwork.selection(straw)==22,"New claims persist and route to controls");check(!CelestialPowers.consume(player(level),Relics.celestialFruit("glint"),"glint"),"Glint remains world unique");
        Zombie sword=tremorTarget(level,300,y+12,304);check(CelestialPowers.cast(light,"glint",0,0).contains("Sword")&&sword.getHealth()<200,"Tier-one Light Sword hits actual enemy");check(CelestialPowers.lightSword(light.getMainHandItem()),"Light Sword remains equipped as a real melee weapon after tap");celestialTicks(level,30,light);check(CelestialPowers.lightSword(light.getMainHandItem()),"Light Sword persists beyond slash animation");sword.discard();CelestialPowers.grant(light,"glint",3);clock(level,level.getGameTime()+200);light.getFoodData().setFoodLevel(20);Zombie laser=tremorTarget(level,300,y+12,310);check(CelestialPowers.cast(light,"glint",1,0).contains("Laser")&&laser.getHealth()<170,"Mastered Glint has powerful ranged laser damage");laser.discard();
        check(CelestialPowers.swordReach(light)==10&&CelestialPowers.swordThrowRange(light)==64,"Mastered sword has ten-block melee reach and sixty-four-block throw");
        Zombie throwA=tremorTarget(level,300,y+12,312),throwB=tremorTarget(level,300,y+12,320);check(CelestialPowers.throwSword(light).contains("returning"),"Light Sword starts returning piercing projectile");celestialTicks(level,8,light);check(throwA.getHealth()<200&&throwB.getHealth()<200,"Thrown Light Sword pierces multiple enemies along its path");celestialTicks(level,40,light);check(CelestialPowers.swordFlights(light)==0&&CelestialPowers.lightSword(light.getMainHandItem()),"Thrown sword returns while equipped weapon is retained");throwA.discard();throwB.discard();
        Zombie kick=tremorTarget(level,300,y+12,307);check(CelestialPowers.cast(light,"glint",0,20).contains("Kick"),"Star Kick starts delayed explosive light attack");celestialTicks(level,9,light);check(kick.getHealth()<170,"Star Kick explodes on aimed living target");kick.discard();
        light.getFoodData().setFoodLevel(20);check(CelestialPowers.cast(light,"glint",2,0).contains("Clones")&&CelestialPowers.cloneCount(light)==5,"Mastery creates five shared-health light copies");long cloneTime=CelestialPowers.cloneRemaining(light);Vec3 original=light.position();float hp=light.getHealth();check(CelestialPowers.cast(light,"glint",2,0).contains("switched")&&!original.equals(light.position())&&CelestialPowers.cloneRemaining(light)==cloneTime&&light.getHealth()==hp,"Clone switching moves controlled body without healing or extending timer");LivingEntity copy=level.getEntitiesOfClass(LivingEntity.class,light.getBoundingBox().inflate(20)).stream().filter(e->CelestialPowers.ownedProxy(e,light)).findFirst().orElseThrow();light.damageCooldownTime=0;copy.hurtServer(level,attacker.damageSources().playerAttack(attacker),4);check(light.getHealth()<hp,"Damage to a light copy reduces owner's shared health");
        light.getFoodData().setFoodLevel(20);check(CelestialPowers.cast(light,"glint",2,20).contains("Light Body")&&CelestialPowers.formRemaining(light)==3000,"Light Body has 150-second hunger-limited timer");Vec3 synced=light.position();check(CelestialPowers.reconcileFlight(light,synced.add(1,0,0))&&light.position().distanceToSqr(synced.add(1,0,0))<.001,"Flight reconciles native client position without independent accumulated offset");check(!CelestialPowers.reconcileFlight(light,synced.add(100,0,0)),"Flight rejects impossible position jumps");light.snapTo(synced.x,synced.y,synced.z);check(CelestialPowers.swordReach(light)==12&&CelestialPowers.swordThrowRange(light)==80,"Light Body extends sword melee and throw range");hp=light.getHealth();light.damageCooldownTime=0;light.hurtServer(level,attacker.damageSources().playerAttack(attacker),5);check(light.getHealth()==hp,"Ordinary melee passes through Light Body");var lightArrow=EntityTypes.ARROW.create(level,EntitySpawnReason.EVENT);lightArrow.setOwner(attacker);light.hurtServer(level,attacker.damageSources().arrow(lightArrow,attacker),5);check(light.getHealth()==hp,"Bow arrows also pass through Light Body");lightArrow.discard();light.damageCooldownTime=0;CelestialPowers.beginElement(attacker,Element.FIRE);light.hurtServer(level,attacker.damageSources().playerAttack(attacker),5);CelestialPowers.endElement();check(light.getHealth()==hp,"Unmastered element cannot counter Light Body");Mastery.grant(attacker,Element.FIRE,3);CelestialPowers.beginElement(attacker,Element.FIRE);light.hurtServer(level,attacker.damageSources().playerAttack(attacker),5);CelestialPowers.endElement();check(light.getHealth()<hp,"Mastered elemental attacks counter Light Body");check(Dark.consume(attacker,Relics.darkFruit()),"Counter attacker consumes available Dark fruit");check(!CelestialPowers.intercept(light,attacker.damageSources().playerAttack(attacker),2),"Dark fruit attacks bypass Light Body");FruitClaims.releaseOnDeath(attacker);check(Rubber.consume(attacker,Relics.fruit()),"Counter attacker consumes released Rubber fruit");Rubber.grant(attacker,3);attacker.getFoodData().setFoodLevel(20);Rubber.cast(attacker,2,0);check(Rubber.gear(attacker)&&!CelestialPowers.intercept(light,attacker.damageSources().playerAttack(attacker),2),"Gear Five attacks bypass Light Body");FruitClaims.releaseOnDeath(attacker);Vec3 fly=light.position();Mastery.grant(light,Element.AIR,3);Progress.select(light,Element.AIR);CelestialPowers.input(light,17);celestialTicks(level,1,light);check(light.getY()>fly.y&&light.getZ()>fly.z&&CelestialPowers.form(light),"Light Body flight persists while elements are selected");CelestialPowers.input(light,0);fly=light.position();celestialTicks(level,7,light);check(light.position().distanceToSqr(fly)<.001,"Releasing light flight inputs produces stationary hover");CelestialPowers.forget(light);check(CelestialPowers.cloneCount(light)==0&&!CelestialPowers.form(light),"Cleanup removes light copies and transformation");
        CelestialPowers.grant(straw,"straw",3);check(CelestialPowers.linkCapacity(1)==5&&CelestialPowers.linkCapacity(2)==10&&CelestialPowers.linkCapacity(3)==15,"Effigy caps grow to fifteen at mastery");List<LivingEntity> linked=new ArrayList<>();for(int i=0;i<15;i++){var animal=EntityTypes.COW.create(level,EntitySpawnReason.COMMAND);animal.setNoAi(true);animal.snapTo(320,y+12,306);level.addFreshEntity(animal);straw.getFoodData().setFoodLevel(20);check(CelestialPowers.cast(straw,"straw",1,0).contains("Bound"),"Effigy accepts neutral living animals, link "+i);linked.add(animal);animal.snapTo(325+i%5,y+12,310+i/5*2);clock(level,level.getGameTime()+10);}check(CelestialPowers.linkCount(straw)==15,"All fifteen live effigies are retained");check(!CelestialPowers.form(straw)&&CelestialPowers.dollHud(straw).equals("Dolls 15/15"),"Normal Straw HUD includes remaining effigies and capacity");
        var extra=EntityTypes.COW.create(level,EntitySpawnReason.COMMAND);extra.setNoAi(true);extra.snapTo(320,y+12,306);level.addFreshEntity(extra);check(CelestialPowers.cast(straw,"straw",1,0).contains("filled"),"Sixteenth distinct target cannot exceed effigy cap");extra.discard();float ownerHp=straw.getHealth(),targetHp=linked.get(0).getHealth();straw.hurtServer(level,attacker.damageSources().playerAttack(attacker),5);check(straw.getHealth()==ownerHp&&linked.get(0).getHealth()<targetHp,"Incoming damage transfers into first linked target's health instead of Straw owner");linked.get(0).setHealth(0);check(CelestialPowers.linkCount(straw)==14,"Dead linked target loses its effigy");linked.get(1).snapTo(500,y+12,300);check(CelestialPowers.linkCount(straw)==13,"Out-of-range target loses its effigy");clock(level,level.getGameTime()+2401);check(CelestialPowers.linkCount(straw)==0,"Every effigy expires after its bounded duration");straw.damageCooldownTime=0;straw.hurtServer(level,attacker.damageSources().playerAttack(attacker),3);check(straw.getHealth()<ownerHp,"Straw owner takes normal damage after dolls are gone");for(var animal:linked)animal.discard();
        straw.getFoodData().setFoodLevel(20);Zombie snared=tremorTarget(level,320,y+12,305);check(CelestialPowers.cast(straw,"straw",1,20).contains("Misfortune")&&!snared.getActiveEffects().isEmpty(),"Misfortune applies an actual random negative status");check(CelestialPowers.cast(straw,"straw",0,20).contains("Death Knock"),"Death Knock launches its fanged straw construct");celestialTicks(level,13,straw);check(snared.getHealth()<200,"Death Knock lands its delayed area damage");check(CelestialPowers.cast(straw,"straw",2,0).contains("Snare")&&CelestialPowers.rooted(snared),"Wicker Snare catches actual enemy");Vec3 fixed=snared.position();snared.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(2,0,0));check(snared.position().equals(fixed),"Snared enemies cannot move out before release");celestialTicks(level,61,straw);check(!CelestialPowers.rooted(snared)&&snared.isNoAi(),"Snare expiry restores original mob AI state");snared.discard();
        straw.getFoodData().setFoodLevel(20);check(CelestialPowers.cast(straw,"straw",2,20).contains("Straw Man")&&CelestialPowers.formRemaining(straw)==3600&&Math.abs(straw.getEyePosition().y-straw.getY()-3.65)<.01,"Straw Man has three-minute timer and head-height aiming");celestialTicks(level,1,straw);LivingEntity strawBody=level.getEntitiesOfClass(LivingEntity.class,straw.getBoundingBox().inflate(6)).stream().filter(e->CelestialPowers.ownedProxy(e,straw)).findFirst().orElseThrow();float strawHp=straw.getHealth();straw.damageCooldownTime=0;strawBody.hurtServer(level,straw.damageSources().generic(),2);check(straw.getHealth()<strawHp,"Straw Man has hittable giant body sections that route damage to its owner");clock(level,level.getGameTime()+3600);celestialTicks(level,1,straw);check(!CelestialPowers.form(straw),"Straw Man expires at its time limit");FruitClaims.releaseOnDeath(light);FruitClaims.releaseOnDeath(straw);check(FruitClaims.owner("glint")==null&&FruitClaims.owner("straw")==null,"Death releases both new fruit claims");CelestialPowers.clear();System.out.println("CREEPERBORN_GLINT_STRAW_REGRESSION_PASSED");
    }

    private void checkSolar(ServerLevel level){
        CelestialPowers.clear();Player fire=player(level),buddha=player(level),attacker=player(level);fire.snapTo(400,y+12,400);buddha.snapTo(440,y+12,400);attacker.snapTo(460,y+12,400);for(Player p:new Player[]{fire,buddha,attacker}){p.setYRot(0);p.setXRot(0);p.getFoodData().setFoodLevel(20);}
        for(int x=390;x<=465;x++)for(int z=390;z<=470;z++)for(int dy=11;dy<=25;dy++)level.setBlock(new BlockPos(x,(int)y+dy,z),dy==11?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),3);
        check(CelestialPowers.consume(fire,Relics.celestialFruit("flame"),"flame")&&CelestialPowers.consume(buddha,Relics.celestialFruit("buddha"),"buddha"),"Flame and Buddha consume and claim unique fruit slots");FruitClaims.load(server);check(CelestialPowers.unlocked(fire,"flame")&&CelestialPowers.unlocked(buddha,"buddha")&&CombatNetwork.selection(fire)==23&&CombatNetwork.selection(buddha)==24,"New fruit ownership persists and controls route");check(!CelestialPowers.consume(player(level),Relics.celestialFruit("flame"),"flame"),"Flame rejects duplicate owner");check(CelestialPowers.spearLength(1)==10&&CelestialPowers.spearLength(2)==15&&CelestialPowers.spearLength(3)==21,"Spears grow ten/fifteen/twenty-one blocks");
        check(CelestialPowers.cast(fire,"flame",1,20).contains("Spears")&&CelestialPowers.spears(fire),"Tier-one can equip persistent ten-block spears");Zombie near=tremorTarget(level,400,y+12,409),far=tremorTarget(level,400,y+12,419);CelestialPowers.basicButtons(fire,1);check(near.getHealth()<200&&far.getHealth()==200,"Tier-one spear hits within visible length but not beyond it");near.discard();clock(level,level.getGameTime()+12);CelestialPowers.grant(fire,"flame",3);Zombie sideHit=tremorTarget(level,406,y+12,414);CelestialPowers.basicButtons(fire,2);check(sideHit.getHealth()==200,"Forward spear thrust does not sweep enemies outside its aim line");sideHit.discard();check(far.getHealth()<200,"Right spear reaches nineteen blocks at mastery");far.discard();
        Mastery.grant(fire,Element.FIRE,3);Progress.select(fire,Element.FIRE);celestialTicks(level,22,fire);check(CelestialPowers.spears(fire)&&Math.abs(CelestialPowers.fireBonus(fire)-1.6)<.001,"Spears and sixty-percent Fire bonus persist with elements selected");Zombie boosted=tremorTarget(level,400,y+12,410);Abilities.strike(level,fire,boosted,Element.FIRE,10,0);check(Math.abs(boosted.getHealth()-184)<.01,"Actual Fire element damage gains Flame tier-three bonus");boosted.discard();for(Element e:Element.values())Mastery.grant(fire,e,3);boosted=tremorTarget(level,400,y+12,410);Abilities.strike(level,fire,boosted,Element.FIRE,10,0);check(Math.abs(boosted.getHealth()-(200-16*Mastery.multiplier(fire)))<.01,"Flame bonus stacks once with Harmony");boosted.discard();fire.addTag("cb_mode_fruit");fire.getFoodData().setFoodLevel(20);
        Zombie fist=tremorTarget(level,400,y+12,414);check(CelestialPowers.cast(fire,"flame",0,0).contains("Fire Fist"),"Fire Fist launches");celestialTicks(level,10,fire);check(fist.getHealth()<200,"Fire Fist projectile damages actual enemy");fist.discard();fire.getFoodData().setFoodLevel(20);Zombie gun=tremorTarget(level,400,y+12,414);check(CelestialPowers.cast(fire,"flame",0,20).contains("Fire Gun"),"Charged Fire Gun starts a bullet stream");celestialTicks(level,40,fire);check(gun.getHealth()<170,"Fire Gun repeatedly hits with native projectiles");gun.discard();Zombie lateGun=tremorTarget(level,400,y+12,414);celestialTicks(level,28,fire);check(lateGun.getHealth()<200,"Mastered Fire Gun continues firing after its first two seconds");lateGun.discard();fire.getFoodData().setFoodLevel(20);Zombie fly=tremorTarget(level,400,y+12,414);check(CelestialPowers.cast(fire,"flame",1,0).contains("Firefly"),"Firefly places embers around aimed enemy");celestialTicks(level,25,fire);check(fly.getHealth()<200,"Firefly detonates after its ember delay");fly.discard();fire.getFoodData().setFoodLevel(20);Zombie emperor=tremorTarget(level,400,y+12,420);check(CelestialPowers.cast(fire,"flame",2,0).contains("Emperor"),"Flame Emperor charges above user's head");celestialTicks(level,42,fire);check(emperor.getHealth()<200,"Flame Emperor launches toward crosshair and explodes");emperor.discard();fire.getFoodData().setFoodLevel(20);check(CelestialPowers.cast(fire,"flame",2,20).contains("Flame Body")&&CelestialPowers.formRemaining(fire)==3600&&Math.abs(CelestialPowers.fireBonus(fire)-1.8)<.001,"Flame Body lasts three minutes with eighty-percent Fire synergy");float hp=fire.getHealth();fire.damageCooldownTime=0;fire.hurtServer(level,attacker.damageSources().playerAttack(attacker),8);check(fire.getHealth()==hp,"Ordinary melee passes through Flame Body");CelestialPowers.beginElement(attacker,Element.FIRE);Mastery.grant(attacker,Element.FIRE,3);CelestialPowers.endElement();CelestialPowers.beginElement(attacker,Element.FIRE);check(!CelestialPowers.intercept(fire,attacker.damageSources().playerAttack(attacker),8),"Mastered elements can pierce Flame Body");CelestialPowers.endElement();Progress.select(fire,Element.AIR);Vec3 at=fire.position();CelestialPowers.input(fire,17);celestialTicks(level,1,fire);check(fire.getY()>at.y&&fire.getZ()>at.z&&CelestialPowers.spears(fire),"Flame Body flies while elements and spears remain active");CelestialPowers.input(fire,0);clock(level,level.getGameTime()+3600);celestialTicks(level,1,fire);check(!CelestialPowers.form(fire)&&CelestialPowers.spears(fire),"Form timer expires without dismissing equipped spears");
        CelestialPowers.grant(buddha,"buddha",3);Zombie wave=tremorTarget(level,440,y+12,420);check(CelestialPowers.cast(buddha,"buddha",0,0).contains("Impact Palm"),"Buddha launches forward impact shockwave");celestialTicks(level,10,buddha);check(wave.getHealth()<200,"Golden shockwave damages a distant enemy");wave.discard();buddha.getFoodData().setFoodLevel(20);check(CelestialPowers.cast(buddha,"buddha",2,20).contains("Great Buddha")&&CelestialPowers.formRemaining(buddha)==3600,"Great Buddha lasts three minutes");for(int i=0;i<12;i++){CelestialPowers.basicButtons(buddha,i%2==0?1:2);if(i<11)celestialTicks(level,6,buddha);}check(CelestialPowers.palmsRemaining(buddha)==0&&CelestialPowers.palmRest(buddha)==40,"Twelve alternating Buddha palms share one pool and trigger a two-second rest");CelestialPowers.basicButtons(buddha,3);celestialTicks(level,39,buddha);check(CelestialPowers.palmRest(buddha)==1&&CelestialPowers.palmsRemaining(buddha)==0,"Holding both attack buttons cannot bypass palm rest");celestialTicks(level,1,buddha);check(CelestialPowers.palmsRemaining(buddha)==12&&CelestialPowers.palmRest(buddha)==0,"Palm pool refills after exactly forty server ticks");check(buddha.getAbsorptionAmount()>=40&&Math.abs(buddha.getEyePosition().y-buddha.getY()-5.9)<.01,"Buddha has forty protective HP and head-height aim");check(Math.abs(CelestialPowers.damage(buddha,attacker.damageSources().playerAttack(attacker),10)-1.5)<.01,"Buddha reduces ordinary damage by eighty-five percent");for(Element e:Element.values())Mastery.grant(attacker,e,3);check(Math.abs(CelestialPowers.damage(buddha,attacker.damageSources().playerAttack(attacker),10)-4.5)<.01,"Harmony partially penetrates Buddha defense while leaving tank protection");buddha.setAbsorptionAmount(0);buddha.damageCooldownTime=0;hp=buddha.getHealth();buddha.hurtServer(level,attacker.damageSources().playerAttack(attacker),10);check(Math.abs(hp-buddha.getHealth()-4.5)<.05,"Harmony counter affects actual native damage pipeline");celestialTicks(level,1,buddha);check(level.getEntitiesOfClass(LivingEntity.class,buddha.getBoundingBox().inflate(8)).stream().anyMatch(e->CelestialPowers.ownedProxy(e,buddha)),"Buddha giant body has hittable owner-linked proxies");buddha.getFoodData().setFoodLevel(20);Zombie stomp=tremorTarget(level,445,y+12,400);check(CelestialPowers.cast(buddha,"buddha",1,0).contains("Stomp")&&stomp.getHealth()<200,"Golden Stomp damages and pushes nearby enemies");stomp.discard();buddha.getFoodData().setFoodLevel(20);check(CelestialPowers.cast(buddha,"buddha",1,20).contains("Barrage"),"Buddha palm barrage creates alternating projectiles");Progress.select(buddha,Element.AIR);celestialTicks(level,1,buddha);check(CelestialPowers.form(buddha),"Buddha persists while using elements");clock(level,level.getGameTime()+3600);celestialTicks(level,1,buddha);check(!CelestialPowers.form(buddha)&&!buddha.entityTags().contains("cb_buddha_ward"),"Buddha form cleans protection at expiry");FruitClaims.releaseOnDeath(fire);FruitClaims.releaseOnDeath(buddha);check(FruitClaims.owner("flame")==null&&FruitClaims.owner("buddha")==null&&!CelestialPowers.spears(fire),"Death releases new claims and clears spear/form state");CelestialPowers.clear();check(CelestialPowers.powerShotCount()==0,"Solar projectile cleanup is bounded");System.out.println("CREEPERBORN_FLAME_BUDDHA_REGRESSION_PASSED");
    }

    private void checkElementCollection(ServerLevel level){
        Player p=player(level);p.snapTo(-20,y+8,40);p.setYRot(0);p.setXRot(0);p.addItem(new ItemStack(Items.WATER_BUCKET));
        for(int z=40;z<=50;z++)for(int x=-22;x<=-18;x++)for(int dy=7;dy<=11;dy++)level.setBlock(new BlockPos(x,(int)y+dy,z),dy==7?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),3);
        Element[] order={Element.WATER,Element.EARTH,Element.FIRE,Element.AIR};
        for(int i=0;i<order.length;i++){Element e=order[i];ItemStack heart=Relics.heart(e);var icon=net.minecraft.resources.Identifier.fromNamespaceAndPath("creeperborn","element_"+e.key());check(icon.equals(heart.get(DataComponents.ITEM_MODEL)),"Edible elemental drop uses its own elemental symbol");heart.remove(DataComponents.ITEM_MODEL);check(Relics.updateFruitModel(heart)&&icon.equals(heart.get(DataComponents.ITEM_MODEL))&&Relics.kind(heart).equals("heart:"+e.key()),"Legacy elemental item appearance migrates without losing consume identity");check(Progress.consume(p,heart),"Each new element consumes once");check(Mastery.elements(p)==i+1&&Math.abs(Mastery.collectionBonus(p)-(1+i*.1))<.001,"Every new element strengthens all unlocked elements");Progress.select(p,Element.WATER);Creeperborn.ABILITIES.clear();Creeperborn.ABILITIES.move(p,0);Zombie enemy=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);enemy.snapTo(-20,y+8,46);enemy.setNoAi(true);enemy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);level.addFreshEntity(enemy);Creeperborn.ABILITIES.cast(p);check(Math.abs(enemy.getHealth()-(20-6*(1+i*.1)))<.01,"Actual Water damage grows as new elements are consumed: count="+(i+1)+", health="+enemy.getHealth());enemy.discard();}
        for(Element e:Element.values())Mastery.grant(p,e,3);check(Mastery.harmony(p)&&Math.abs(Mastery.elementalBonus(p)-1.495)<.001,"Harmony stacks on collected elements for roughly fifty percent extra strength");Creeperborn.ABILITIES.clear();Creeperborn.ABILITIES.move(p,0);Zombie enemy=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);enemy.snapTo(-20,y+8,46);enemy.setNoAi(true);enemy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);level.addFreshEntity(enemy);Creeperborn.ABILITIES.cast(p);check(Math.abs(enemy.getHealth()-(20-6*1.495))<.01,"Harmony's final damage bonus is applied once after collection strength");enemy.discard();Creeperborn.ABILITIES.clear();
    }

    private void zoanTicks(ServerLevel level,int count,Player... players){for(int i=0;i<count;i++){clock(level,level.getGameTime()+1);for(Player p:players)ZoanPowers.tickPlayer(p);ZoanPowers.tick(level.getServer());}}
    private void checkCloneCombat(ServerLevel level,Player fox){
        clock(level,level.getGameTime()+200);fox.getFoodData().setFoodLevel(20);fox.snapTo(400,y+12,400);fox.setYRot(0);fox.setXRot(0);ZoanPowers.grant(fox,"fox",3);
        var enemies=new ArrayList<Zombie>();for(int i=0;i<6;i++)enemies.add(tremorTarget(level,390+i*4,y+12,414));FoxClones.cast(fox);zoanTicks(level,1,fox);check(FoxClones.count(fox)==6&&FoxClones.targetCount(fox)==6,"Six mastered clones independently claim six different enemies");
        boolean sawBomb=false;for(int i=0;i<90;i++){zoanTicks(level,1,fox);sawBomb|=ZoanPowers.cloneShotCount(fox)>0;check(ZoanPowers.cloneShotCount(fox)<=6,"At most one bomb per clone stays in flight");}check(sawBomb&&enemies.stream().filter(e->e.getHealth()<200).count()>=3,"Independent clones launch visible mini Beast Bombs and damage separate enemies");
        for(var e:enemies)e.discard();zoanTicks(level,1,fox);check(FoxClones.targetCount(fox)==0,"Dead or removed clone targets release their assignments");
        var hidden=tremorTarget(level,400,y+12,418);for(int xx=386;xx<=414;xx++)for(int yy=(int)y+11;yy<=(int)y+17;yy++)level.setBlock(new BlockPos(xx,yy,409),Blocks.STONE.defaultBlockState(),3);FoxClones.clear(fox);FoxClones.cast(fox);zoanTicks(level,65,fox);check(hidden.getHealth()==200&&ZoanPowers.cloneShotCount(fox)==0,"Clones cannot select or bombard enemies behind a solid wall");hidden.discard();for(int xx=386;xx<=414;xx++)for(int yy=(int)y+11;yy<=(int)y+17;yy++)level.setBlock(new BlockPos(xx,yy,409),Blocks.AIR.defaultBlockState(),3);
        FoxClones.clear(fox);fox.snapTo(400,y+12,400);var distant=tremorTarget(level,400,y+12,422);FoxClones.cast(fox);for(int i=0;i<45&&ZoanPowers.cloneShotCount(fox)==0;i++)zoanTicks(level,1,fox);check(ZoanPowers.cloneShotCount(fox)>0,"A distant enemy receives a real in-flight clone bomb");FoxClones.clear(fox);check(FoxClones.count(fox)==0&&ZoanPowers.cloneShotCount(fox)==0,"Clearing the squad immediately removes its outgoing bombs");distant.discard();
        FoxClones.cast(fox);clock(level,level.getGameTime()+401);ZoanPowers.tickPlayer(fox);check(FoxClones.count(fox)==0&&ZoanPowers.cloneShotCount(fox)==0,"Twenty-second expiry clears clone combat state");
        ZoanPowers.grant(fox,"fox",1);fox.getFoodData().setFoodLevel(20);fox.snapTo(400,y+12,400);
    }
    private void checkZoans(ServerLevel level){
        ZoanPowers.clear();Player fox=player(level),ax=player(level),enemy=player(level);fox.snapTo(400,y+12,400);fox.setYRot(0);fox.setXRot(0);ax.snapTo(440,y+12,400);ax.setYRot(0);ax.setXRot(0);enemy.snapTo(440,y+12,412);
        check(ZoanPowers.consume(fox,Relics.zoanFruit("fox"),"fox")&&ZoanPowers.consume(ax,Relics.zoanFruit("axolotl"),"axolotl"),"Zoan fruits consume and claim independent unique slots");
        check(ZoanPowers.cast(fox,"fox",0,0).contains("Shadow Clones")&&FoxClones.count(fox)==2,"Fox Z summons two bounded shadow attackers at base tier");
        Vec3 beforeSwap=fox.position();clock(level,level.getGameTime()+13);check(ZoanPowers.cast(fox,"fox",0,0).contains("Swap")&&fox.position().distanceToSqr(beforeSwap)>1,"Second Z safely swaps player and clone positions");FoxClones.clear(fox);fox.snapTo(400,y+12,400);
        check(ZoanPowers.tailCount(ZoanPowers.mode(fox))==3&&ZoanPowers.small(ax),"Fox starts with exactly three tails and Axolotl starts small");
        check(!ZoanPowers.consume(player(level),Relics.zoanFruit("fox"),"fox"),"Duplicate fox ownership rejected");
        FruitClaims.load(server);check(ZoanPowers.unlocked(fox,"fox")&&ZoanPowers.unlocked(ax,"axolotl")&&CombatNetwork.selection(fox)==25&&CombatNetwork.selection(ax)==26,"Zoan claims survive file reload and server controls route");
        // Exercise attached charge, delayed contact, every mastery combination, walls and cancellation.
        Zombie rasenganVictim=tremorTarget(level,400,y+12,404);
        ZoanPowers.press(fox,0);zoanTicks(level,8,fox);check(Rasengan.charging(fox)&&Rasengan.chargeCount()==1,"Held Z forms exactly one attached Rasengan before release");
        fox.snapTo(401,y+12,400);ZoanPowers.heartbeat(fox);zoanTicks(level,2,fox);check(Rasengan.chargeCount()==1,"Moving while charging reuses the attached orb");fox.snapTo(400,y+12,400);
        ZoanPowers.cancelInput(fox);check(!Rasengan.charging(fox),"Cancelling held Z immediately removes its charge");
        check(ZoanPowers.cast(fox,"fox",0,20).contains("Rasengan")&&rasenganVictim.getHealth()==200,"Rasengan winds forward before applying contact damage");
        zoanTicks(level,10,fox);check(rasenganVictim.getHealth()<200&&Rasengan.strikeCount()==0,"Hand Rasengan lands a real delayed strike and cleans up");rasenganVictim.discard();
        for(int mask=0;mask<16;mask++){for(Element e:Element.values())Mastery.grant(fox,e,(mask&(1<<e.ordinal()))!=0?3:2);check(Rasengan.elements(fox)==mask,"Planetary Rasengan includes only mastered elements: "+mask);}
        float plain=Rasengan.damage(3,0,1),partial=Rasengan.damage(3,1,1),harmony=Rasengan.damage(3,15,1);check(Rasengan.damage(1,0,1)<Rasengan.damage(2,0,1)&&Rasengan.damage(2,0,1)<plain&&partial>plain&&harmony>plain*2,"Rasengan grows stronger each tier and all-four Harmony gives its strongest finish");
        ZoanPowers.grant(fox,"fox",3);Zombie planet=tremorTarget(level,400,y+12,407),splash=tremorTarget(level,403,y+12,407);clock(level,level.getGameTime()+200);fox.getFoodData().setFoodLevel(20);check(ZoanPowers.cast(fox,"fox",0,60).contains("Harmony Planetary"),"Mastered elemental harmony selects planetary strike");Progress.select(fox,Element.EARTH);zoanTicks(level,10,fox);check(planet.getHealth()<100&&splash.getHealth()<100,"Harmony planetary contact damages its nearby enemies and finishes after switching elements");planet.discard();splash.discard();fox.addTag("cb_mode_fruit");
        clock(level,level.getGameTime()+200);for(int xx=398;xx<=402;xx++)for(int yy=(int)y+12;yy<=y+15;yy++)level.setBlock(new BlockPos(xx,yy,402),Blocks.STONE.defaultBlockState(),3);Zombie sheltered=tremorTarget(level,400,y+12,405);ZoanPowers.cast(fox,"fox",0,60);zoanTicks(level,10,fox);check(sheltered.getHealth()==200,"Planetary blast does not hit through a solid wall");sheltered.discard();for(int xx=398;xx<=402;xx++)for(int yy=(int)y+12;yy<=y+15;yy++)level.setBlock(new BlockPos(xx,yy,402),Blocks.AIR.defaultBlockState(),3);
        clock(level,level.getGameTime()+200);ZoanPowers.press(fox,0);zoanTicks(level,8,fox);check(Rasengan.charging(fox),"Planetary charge can be reused after cooldown");ZoanPowers.forget(fox);check(Rasengan.chargeCount()==0&&Rasengan.strikeCount()==0,"Disconnect clears attached and released Rasengan state");
        for(Element e:Element.values())for(String tag:java.util.Set.copyOf(fox.entityTags()))if(tag.equals("cb_unlock_"+e.key())||tag.startsWith("cb_uses_"+e.key()+"_")||tag.startsWith("cb_time_"+e.key()+"_"))fox.removeTag(tag);
        ZoanPowers.grant(fox,"fox",1);ZoanPowers.cast(fox,"fox",1,20);
        checkCloneCombat(level,fox);
        check(WaterRules.fruitOwner(ax)&&WaterRules.aquatic(ax)&&!WaterRules.vulnerable(ax)&&!Mastery.harmony(ax),"Axolotl water exception does not grant elemental Harmony");
        ax.setAirSupply(1);WaterRules.apply(ax);check(ax.getAirSupply()==ax.getMaxAirSupply()&&ax.canBreatheUnderwater(),"Axolotl breathes underwater without Harmony");
        ZoanPowers.grant(fox,"fox",2);check(ZoanPowers.mode(fox)==2&&fox.getAbilities().mayfly&&fox.getAbilities().flying,"Golden cloak grants native flight");
        fox.getFoodData().setFoodLevel(20);fox.setHealth(20);fox.damageCooldownTime=0;fox.hurtServer(level,enemy.damageSources().playerAttack(enemy),10);check(Math.abs(fox.getHealth()-15)<.01,"Flying tier-two Golden Cloak halves ordinary melee damage");
        ZoanPowers.grant(fox,"fox",3);fox.setHealth(20);fox.damageCooldownTime=0;fox.hurtServer(level,enemy.damageSources().playerAttack(enemy),10);check(Math.abs(fox.getHealth()-16)<.01,"Mastered Golden Cloak blocks sixty percent of ordinary melee");
        var foxArrow=EntityTypes.ARROW.create(level,EntitySpawnReason.EVENT);foxArrow.setOwner(enemy);fox.setHealth(20);fox.damageCooldownTime=0;fox.hurtServer(level,enemy.damageSources().arrow(foxArrow,enemy),10);check(Math.abs(fox.getHealth()-16)<.01,"Mastered flying Golden Cloak blocks sixty percent of projectile damage");foxArrow.discard();check(Math.abs(ZoanPowers.damage(fox,fox.damageSources().explosion(null,null),10)-6)<.01,"Golden Cloak keeps its existing defense against other damage types");fox.setHealth(20);ZoanPowers.grant(fox,"fox",2);
        Mastery.grant(fox,Element.EARTH,1);Progress.select(fox,Element.EARTH);ZoanPowers.tickPlayer(fox);check(ZoanPowers.mode(fox)==2&&fox.getAbilities().flying&&CombatNetwork.selection(fox)==0,"Golden cloak and flight persist with elements selected");fox.addTag("cb_mode_fruit");
        for(int i=0;i<9;i++){fox.getFoodData().setFoodLevel(20);check(ZoanPowers.cast(fox,"fox",1,0).contains("Fox Flash"),"Each golden dash spends one of nine charges");zoanTicks(level,6,fox);}
        check(ZoanPowers.dashRemaining(fox)==0&&ZoanPowers.cast(fox,"fox",1,0).contains("recovering"),"Nine chained dashes cannot bypass shared rest");zoanTicks(level,80,fox);check(ZoanPowers.dashRemaining(fox)==9,"Four seconds without dashing refills the full pool");
        ZoanPowers.grant(fox,"fox",3);fox.snapTo(400,y+12,400);fox.getFoodData().setFoodLevel(20);check(ZoanPowers.cast(fox,"fox",1,20).contains("Nine-Tails")&&ZoanPowers.giantFox(fox)&&!fox.getAbilities().mayfly,"Mastered X hold selects grounded full fox and restores survival flight permissions");
        check(Math.abs(fox.getBbHeight()-5)<.01&&fox.getBbWidth()>6&&ZoanPowers.tailCount(3)==9,"Full fox has a real five-block combat hitbox and nine visual tails");
        Zombie claw=tremorTarget(level,400,y+12,409);check(ZoanPowers.cast(fox,"fox",0,0).contains("Chakra Claw")&&claw.getHealth()<200,"Giant claw reaches ordinary enemies below its head while looking forward");claw.discard();
        clock(level,level.getGameTime()+21);for(int cx=(int)Math.floor((fox.getX()-5)/16);cx<=(int)Math.floor((fox.getX()+5)/16);cx++)for(int cz=(int)Math.floor((fox.getZ()-5)/16);cz<=(int)Math.floor((fox.getZ()+31)/16);cz++)level.getChunk(cx,cz);Vec3 start=fox.position();fox.getFoodData().setFoodLevel(20);check(ZoanPowers.cast(fox,"fox",1,0).contains("25 blocks"),"Full fox starts its 25-block jump dash");zoanTicks(level,25,fox);check(Math.abs(fox.getZ()-start.z-25)<.1,"Unobstructed full-fox lunge travels 25 horizontal blocks");
        check(ZoanPowers.dashRemaining(fox)==8,"Full Nine-Tails spends from the same nine-charge pool");
        for (int remaining=7; remaining>=0; remaining--) {
            fox.snapTo(start.x,start.y,start.z);
            fox.getFoodData().setFoodLevel(20);
            ZoanPowers.press(fox,1);
            ZoanPowers.release(fox,1);
            check(ZoanPowers.dashRemaining(fox)==remaining,"Quick X release links full-fox dash with "+remaining+" charges left");
            zoanTicks(level,25,fox);
        }
        check(ZoanPowers.cast(fox,"fox",1,0).contains("rest four seconds"),"Tenth full-fox dash waits for shared recovery");
        zoanTicks(level,54,fox);
        check(ZoanPowers.dashRemaining(fox)==0,"Full Fox is still empty one tick before recharge");
        zoanTicks(level,1,fox);
        check(ZoanPowers.dashRemaining(fox)==9,"Full Fox restores all nine charges together");

        clock(level,level.getGameTime()+100);fox.getFoodData().setFoodLevel(20);check(ZoanPowers.cast(fox,"fox",1,20).contains("Golden Cloak")&&fox.getAbilities().flying,"Mastery retains access to Golden Cloak");
        ZoanPowers.grant(ax,"axolotl",3);check(ZoanPowers.giantAx(ax)&&ax.getBbWidth()>7,"Axolotl mastery unlocks its large combat body");
        Mastery.grant(enemy,Element.FIRE,1);Progress.select(enemy,Element.FIRE);check(level.addFreshEntity(enemy),"Power-copy target joins actual entity queries");ax.getFoodData().setFoodLevel(20);check(ZoanPowers.cast(ax,"axolotl",1,0).contains("Fire Bolt")&&ZoanPowers.borrowed(ax).equals("fire"),"Targeted Power Imprint copies an aimed bender");
        Mastery.grant(ax,Element.EARTH,1);Progress.select(ax,Element.EARTH);ZoanPowers.tickPlayer(ax);check(ZoanPowers.giantAx(ax)&&ZoanPowers.borrowed(ax).equals("fire")&&WaterRules.aquatic(ax),"Axolotl body, copy slot and water exception persist across element selection");ax.addTag("cb_mode_fruit");
        enemy.snapTo(460,y+12,412);level.getChunk(440>>4,420>>4);Zombie victim=tremorTarget(level,440,y+12,420);check(level.getEntitiesOfClass(Zombie.class,victim.getBoundingBox().inflate(1)).contains(victim),"Borrowed-shot target is visible to server collision queries");ax.setXRot((float)Math.toDegrees(Math.atan2(ax.getEyePosition().y-victim.getBoundingBox().getCenter().y,victim.getZ()-ax.getZ())));ax.getFoodData().setFoodLevel(20);check(ZoanPowers.cast(ax,"axolotl",2,0).contains("Fire Bolt")&&ZoanPowers.borrowed(ax).isEmpty(),"Borrowed move fires once and consumes its slot");zoanTicks(level,20,ax);check(victim.getHealth()<200,"Borrowed projectile deals actual damage: ax="+ax.position()+" eye="+ax.getEyePosition()+" victim="+victim.getBoundingBox()+" health="+victim.getHealth());victim.discard();
        clock(level,level.getGameTime()+200);ax.getFoodData().setFoodLevel(20);check(ZoanPowers.cast(ax,"axolotl",1,20).contains("Guard"),"Absorption Guard arms");float health=ax.getHealth();ax.clearFire();ax.damageCooldownTime=0;Abilities.strike(level,enemy,ax,Element.FIRE,8,0);check(ax.getHealth()==health&&!ax.isOnFire()&&ZoanPowers.borrowed(ax).equals("fire")&&!ZoanPowers.guarding(ax),"Elemental damage is absorbed once and stored without losing health");
        check(FruitClaims.owner("flame")==null&&FruitClaims.owner("axolotl").equals(ax.getUUID()),"Borrowed powers never change fruit ownership");
        clock(level,level.getGameTime()+200);ax.getFoodData().setFoodLevel(20);ZoanPowers.cast(ax,"axolotl",1,20);ax.damageCooldownTime=0;ax.hurtServer(level,enemy.damageSources().playerAttack(enemy),4);check(ZoanPowers.guarding(ax),"Ordinary sword or melee damage does not consume a power absorption");
        clock(level,level.getGameTime()+200);ax.getFoodData().setFoodLevel(20);check(ZoanPowers.cast(ax,"axolotl",2,20).contains("Small Axolotl")&&ZoanPowers.small(ax)&&ax.getBbHeight()<.5,"Mastery can return to the little swimmer");
        var fish=EntityTypes.TROPICAL_FISH.create(level,EntitySpawnReason.EVENT);var fishData=new net.minecraft.nbt.CompoundTag();fishData.putInt("BucketVariantTag",0x0B050001);fish.loadFromBucketTag(fishData);fish.snapTo(ax.getX(),ax.getY(),ax.getZ()+1);level.addFreshEntity(fish);ItemStack expected=fish.getBucketItemStack();fish.saveToBucketTag(expected);ax.setShiftKeyDown(true);ax.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WATER_BUCKET));check(ZoanPowers.catchFish(ax,InteractionHand.MAIN_HAND,fish)==net.minecraft.world.InteractionResult.SUCCESS&&fish.isRemoved()&&ItemStack.isSameItemSameComponents(expected,ax.getMainHandItem()),"Small Axolotl captures a tropical fish with its original bucket variant data");ax.setShiftKeyDown(false);
        clock(level,level.getGameTime()+200);ax.getFoodData().setFoodLevel(20);ax.setHealth(8);check(ZoanPowers.cast(ax,"axolotl",0,20).contains("Regrowth"),"Axolotl starts bounded regeneration");zoanTicks(level,80,ax);check(ax.getHealth()>8&&ax.getHealth()<=20,"Regrowth restores health gradually");
        check(ZoanPowers.cast(ax,"axolotl",0,0).contains("Gill Jet"),"Tap Z Gill Jet stays available during held Z Regrowth cooldown");zoanTicks(level,26,ax);ax.getFoodData().setFoodLevel(20);check(ZoanPowers.cast(ax,"axolotl",0,0).contains("Gill Jet"),"Gill Jet can be reused without toggling G");
        clock(level,level.getGameTime()+200);fox.getFoodData().setFoodLevel(20);fox.snapTo(420,y+12,400);fox.setYRot(0);fox.setXRot(0);level.getChunk(420>>4,420>>4);Zombie bomb=tremorTarget(level,420,y+12,420);check(ZoanPowers.cast(fox,"fox",2,70).contains("Tailed Beast Bomb"),"Charged Beast Bomb launches");Progress.select(fox,Element.EARTH);zoanTicks(level,20,fox);check(bomb.getHealth()<200,"Beast Bomb finishes and deals blast damage after switching to elements");bomb.discard();
        ZoanPowers.forget(fox);check(!fox.getAbilities().mayfly&&Math.abs(fox.getBbHeight()-1.8)<.01,"Disconnect cleanup restores flight and normal collision");
        FruitClaims.releaseOnDeath(fox);FruitClaims.releaseOnDeath(ax);check(FruitClaims.owner("fox")==null&&FruitClaims.owner("axolotl")==null&&!WaterRules.aquatic(ax),"Death releases both Zoan claims and clears aquatic exception");enemy.discard();fox.discard();ax.discard();ZoanPowers.clear();
    }

    private void luffyTicks(ServerLevel level,int ticks,Player p){for(int i=0;i<ticks;i++){clock(level,level.getGameTime()+1);LuffyPowers.tickPlayer(p);LuffyPowers.tickEffects();Punches.tick();}}
    private void timeTicks(ServerLevel level,int n,Player p){for(int i=0;i<n;i++){clock(level,level.getGameTime()+1);TimePowers.tickPlayer(p);TimePowers.effects();}}
    private void checkTime(ServerLevel level){
        TimePowers.clear();Player p=player(level),attacker=player(level),other=player(level);int floor=(int)y+11;
        for(int x=400;x<=440;x++)for(int z=390;z<=430;z++){level.getChunk(x>>4,z>>4);level.setBlock(new BlockPos(x,floor,z),Blocks.STONE.defaultBlockState(),3);}
        p.snapTo(420,y+12,400);attacker.snapTo(420,y+12,410);p.setYRot(0);p.setXRot(0);p.getFoodData().setFoodLevel(20);
        check(TimePowers.consume(p,Relics.timeFruit())&&!TimePowers.consume(other,Relics.timeFruit()),"Time fruit has one persistent living owner");check(CombatNetwork.selection(p)==27,"Time fruit routes through G and normal ability keys");
        TimePowers.press(p,0);clock(level,level.getGameTime()+1);TimePowers.release(p,0);check(TimePowers.charges(p)==3&&TimePowers.remaining(p)==300,"Tier one key release opens a 15-second three-dodge window");
        Vec3 old=p.position();float health=p.getHealth();p.damageCooldownTime=0;check(!p.hurtServer(level,attacker.damageSources().playerAttack(attacker),4)&&p.getHealth()==health&&p.distanceToSqr(old)>=1&&TimePowers.visualCount(p)>0,"Actual basic melee misses and leaves a mirage at the previous position");
        int charges=TimePowers.charges(p);p.damageCooldownTime=0;p.hurtServer(level,attacker.damageSources().playerAttack(attacker),2);check(p.getHealth()==health&&TimePowers.charges(p)==charges-1,"Consecutive basic attacks trigger consecutive dodges without a vulnerability gap");p.setHealth(20);
        timeTicks(level,41,p);var arrow=EntityTypes.ARROW.create(level,EntitySpawnReason.TRIGGERED);arrow.setOwner(attacker);arrow.snapTo(p.getX(),p.getY()+1,p.getZ());level.addFreshEntity(arrow);check(!p.hurtServer(level,attacker.damageSources().arrow(arrow,attacker),4)&&arrow.isRemoved(),"Ordinary projectiles are dodged and consumed");
        timeTicks(level,41,p);check(Rubber.consume(attacker,Relics.fruit()),"Time test attacker owns Rubber");Rubber.grant(attacker,1);int before=TimePowers.charges(p);p.damageCooldownTime=0;check(ZoanPowers.poweredHit(attacker,p,"rubber",attacker.damageSources().playerAttack(attacker),2)&&TimePowers.charges(p)==before,"Tier one Time cannot evade a scoped fruit attack disguised as melee");
        TimePowers.forget(p);clock(level,level.getGameTime()+2200);TimePowers.grant(p,2);check(TimePowers.cast(p,0,0).contains("25 seconds")&&TimePowers.charges(p)==6,"Tier two extends the window and grants six dodges");p.damageCooldownTime=0;check(ZoanPowers.poweredHit(attacker,p,"rubber",attacker.damageSources().playerAttack(attacker),2),"Tier two still cannot evade fruit powers");
        TimePowers.forget(p);clock(level,level.getGameTime()+2200);p.snapTo(420,y+12,400);p.setHealth(20);TimePowers.grant(p,3);check(TimePowers.cast(p,0,0).contains("45 seconds")&&TimePowers.charges(p)==9&&TimePowers.awakened(p),"Awakened Time opens the full 45-second nine-dodge form");Rubber.grant(attacker,2);check(!ZoanPowers.poweredHit(attacker,p,"rubber",attacker.damageSources().playerAttack(attacker),2),"Awakened Time evades tier-two fruit attacks");
        timeTicks(level,21,p);Rubber.grant(attacker,3);before=TimePowers.charges(p);p.damageCooldownTime=0;check(ZoanPowers.poweredHit(attacker,p,"rubber",attacker.damageSources().playerAttack(attacker),2)&&TimePowers.charges(p)==before,"Tier-three fruit powers bypass Time without spending its charges");
        Mastery.grant(attacker,Element.FIRE,2);health=p.getHealth();Abilities.strike(level,attacker,p,Element.FIRE,2,1);check(p.getHealth()==health&&!p.isOnFire()&&TimePowers.charges(p)==before-1,"Unmastered individual elements are evaded with no residual burn or shove");
        timeTicks(level,21,p);Mastery.grant(attacker,Element.FIRE,3);before=TimePowers.charges(p);health=p.getHealth();p.damageCooldownTime=0;Abilities.strike(level,attacker,p,Element.FIRE,2,0);check(p.getHealth()<health&&TimePowers.charges(p)==before,"Mastered elements pierce the awakened dodge");p.clearFire();
        Vec3 beforeBlast=p.position();int blastCharges=TimePowers.charges(p);check(TimePowers.intercept(p,p.damageSources().explosion(attacker,attacker),3)&&p.distanceToSqr(attacker)>=225&&TimePowers.charges(p)==blastCharges-1,"Time explosion dodge clears the blast source by at least fifteen blocks");p.snapTo(beforeBlast.x,beforeBlast.y,beforeBlast.z);
        Vec3 grounded=p.position();p.snapTo(420,y+24,400);before=TimePowers.charges(p);check(!TimePowers.intercept(p,attacker.damageSources().playerAttack(attacker),2)&&TimePowers.charges(p)==before,"No grounded dodge destination means no teleport or spent charge");p.snapTo(grounded.x,grounded.y,grounded.z);
        health=p.getHealth();p.damageCooldownTime=0;p.hurtServer(level,p.damageSources().fall(),2);check(p.getHealth()<health&&TimePowers.charges(p)==before,"Environmental damage never consumes a dodge or gains immunity");
        FruitClaims.releaseOnDeath(attacker);check(StringFruit.consume(attacker,Relics.stringFruit()),"Time control test attacker consumes String");StringFruit.grant(attacker,2);timeTicks(level,21,p);check(!StringFruit.possess(attacker,p,100)&&!StringFruit.controlled(p),"Awakened Time evades tier-two Parasite before possession takes hold");
        p.snapTo(420,y+12,400);p.setDeltaMovement(Vec3.ZERO);p.setYRot(0);p.setXRot(0);Zombie target=tremorTarget(level,420,y+12,406);check(TimePowers.cast(p,0,20).contains("Borrowed Second"),"Held Z lands Borrowed Second");float hitHealth=target.getHealth();Mastery.grant(p,Element.EARTH,1);check(Progress.select(p,Element.EARTH)&&!TimePowers.selected(p),"Time combo test switches to an unlocked element");timeTicks(level,12,p);check(target.getHealth()<hitHealth&&TimePowers.echoCount()==0,"Delayed damaging echo finishes after switching to an element");p.addTag("cb_mode_fruit");
        double speed=target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);check(TimePowers.cast(p,1,0).contains("slowed")&&TimePowers.slowed(target)&&target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)<speed*.4,"Stolen Moment changes actual synchronized movement speed");timeTicks(level,111,p);check(!TimePowers.slowed(target)&&Math.abs(target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)-speed)<.001,"Temporal slow expires without changing the base attribute");target.discard();
        Zombie chrono=tremorTarget(level,p.getX(),p.getY(),p.getZ()+10);p.setYRot(0);p.setXRot(0);p.getFoodData().setFoodLevel(20);check(TimePowers.cast(p,2,0).contains("Chrono Break")&&chrono.getHealth()<200&&TimePowers.slowed(chrono),"C tap Chrono Break damages and slows an aimed enemy");chrono.discard();
        check(TimePowers.cast(p,1,20).contains("Anchor"),"Hold X records a safe Rewind Anchor");old=p.position();p.snapTo(424,y+12,400);timeTicks(level,11,p);check(TimePowers.cast(p,1,20).contains("returned")&&p.position().equals(old),"Second hold X returns to the recorded anchor");
        check(TimePowers.cast(p,2,20).contains("five seconds")&&TimePowers.channeling(p),"Hold C starts a five-second Homeward Hour");TimePowers.damaged(p);check(!TimePowers.channeling(p),"Actual damage callback cancels the home channel");
        timeTicks(level,901,p);check(TimePowers.remaining(p)==0&&TimePowers.cast(p,0,0).contains("recovering"),"Dodge expires and enters the minute-long recovery");TimePowers.forget(p);check(TimePowers.cast(p,0,0).contains("recovering"),"Reconnect cleanup does not reset persisted cooldowns");
        for(Element element:Element.values())Mastery.grant(p,element,3);
        FruitClaims.load(server);check(FruitClaims.owner("time").equals(p.getUUID()),"Time ownership survives a world registry reload");FruitClaims.releaseOnDeath(p);check(!TimePowers.unlocked(p)&&Mastery.harmony(p)&&FruitClaims.owner("time")==null&&TimePowers.visualCount(p)==0&&TimePowers.echoCount()==0,"Death releases Time ownership and clears all transient effects");FruitClaims.releaseOnDeath(attacker);p.discard();attacker.discard();other.discard();TimePowers.clear();System.out.println("CREEPERBORN_TIME_REGRESSION_PASSED");
    }

    private void checkMovingLuffyWindup(ServerLevel level,Player p){
        for(boolean gear:new boolean[]{false,true}){p.snapTo(420,y+12,400);p.setYRot(0);p.setXRot(0);p.getFoodData().setFoodLevel(20);if(gear)check(LuffyPowers.cast(p,2,20).contains("Gear 5"),"Moving-charge fixture enters Gear 5");
            LuffyPowers.press(p,0);for(int i=0;i<35;i++){p.setYRot(i*7);p.setXRot(i%2==0?35:-25);Vec3 back=p.getLookAngle().multiply(1,0,1).normalize().scale(.7);p.snapTo(p.getX()-back.x,p.getY(),p.getZ()-back.z);LuffyPowers.heartbeat(p);luffyTicks(level,1,p);if(i>=8)check(LuffyPowers.windupCount(p)==4&&LuffyPowers.windupBehind(p),"Held punch stays behind a retreating, turning player with a bounded four-piece wind-up: gear="+gear);}
            LuffyPowers.cancelInput(p);check(LuffyPowers.windupCount(p)==0,"Cancelling removes the attached wind-up immediately: gear="+gear);
            for(long held:new long[]{0,50}){p.setYRot(0);p.setXRot(0);clock(level,level.getGameTime()+200);p.getFoodData().setFoodLevel(20);check(LuffyPowers.cast(p,0,held).contains(held==0?"Red Rocket":"Kong Gun"),"Moving shot starts its real retraction: "+held);for(int i=0;i<6;i++){p.snapTo(p.getX()-p.getLookAngle().x*.8,p.getY(),p.getZ()-p.getLookAngle().z*.8);p.setYRot(p.getYRot()+10);luffyTicks(level,1,p);check(LuffyPowers.windupBehind(p),"Post-release retraction follows backward movement instead of its old world position");}luffyTicks(level,1,p);check(LuffyPowers.windupCount(p)==0&&LuffyPowers.shotCount()>0,"Released punch becomes visible on its damaging forward phase");luffyTicks(level,30,p);}
            LuffyPowers.forget(p);Rubber.forget(p);
        }clock(level,level.getGameTime()+2401);p.snapTo(420,y+12,400);p.setYRot(0);p.setXRot(0);p.getFoodData().setFoodLevel(20);
    }
    private void checkLuffy(ServerLevel level){
        LuffyPowers.clear();Rubber.clear();Player p=player(level),caster=player(level);p.snapTo(420,y+12,400);p.setYRot(0);p.setXRot(0);caster.snapTo(430,y+12,400);
        check(Rubber.consume(p,Relics.fruit()),"Updated Luffy uses existing Rubber fruit ownership");Rubber.grant(p,3);p.getFoodData().setFoodLevel(20);
        checkMovingLuffyWindup(level,p);
        Zombie rocket=tremorTarget(level,420,y+12,412);check(LuffyPowers.cast(p,0,0).contains("Red Rocket"),"Tap Z starts Red Rocket");luffyTicks(level,6,p);check(rocket.getHealth()==200,"Red Rocket retracts before its damaging launch");luffyTicks(level,12,p);check(rocket.getHealth()<200&&rocket.isOnFire(),"Red Rocket hits and ignites a real enemy");rocket.discard();
        Zombie kong=tremorTarget(level,420,y+12,412);check(LuffyPowers.cast(p,0,50).contains("Kong Gun"),"Hold Z launches the two-arm Kong Gun");luffyTicks(level,20,p);check(kong.getHealth()<150&&LuffyPowers.cast(p,0,50).contains("recovering"),"Kong Gun delivers heavy bounded damage and enforces its cooldown");kong.discard();
        Zombie hammer=tremorTarget(level,420,y+12,412);check(LuffyPowers.cast(p,1,0).contains("Hammer"),"Tap X raises Hammer leg");luffyTicks(level,18,p);check(hammer.getHealth()<200&&LuffyPowers.rooted(hammer),"Hammer lands with a real stun");Vec3 anchor=hammer.position();hammer.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(2,0,0));check(hammer.position().equals(anchor),"Hammer stun blocks actual movement");luffyTicks(level,99,p);check(LuffyPowers.rooted(hammer),"Hammer stun persists for almost five seconds");luffyTicks(level,1,p);check(!LuffyPowers.rooted(hammer),"Hammer stun releases after exactly five seconds");hammer.discard();
        Zombie puppet=tremorTarget(level,420,y+12,412);check(LuffyPowers.cast(p,1,20).contains("Octopus"),"Hold X wraps an enemy");double oldZ=puppet.getZ();for(int i=0;i<8;i++){LuffyPowers.input(p,new LuffyInputPayload(0,1,0,0));luffyTicks(level,1,p);}check(LuffyPowers.controlled(puppet)&&puppet.getZ()>oldZ&&p.distanceToSqr(puppet)<5,"Octopus steers its captive and attaches the caster behind it");LuffyPowers.damaged(p);check(!LuffyPowers.controlled(puppet)&&!LuffyPowers.attached(p),"Damaging the vulnerable rider interrupts control");puppet.discard();p.snapTo(420,y+12,400);p.setYRot(0);p.setXRot(0);
        check(LuffyPowers.cast(p,2,0).contains("Balloon")&&p.getBbWidth()>2.7,"Tap C visibly inflates the actual collision body");p.setHealth(20);p.damageCooldownTime=0;p.hurtServer(level,caster.damageSources().playerAttack(caster),8);check(p.getHealth()>18&&p.getHealth()<20,"Balloon provides actual protection");luffyTicks(level,121,p);check(!LuffyPowers.balloon(p)&&Math.abs(p.getBbWidth()-.6)<.01,"Balloon expiry restores normal dimensions");p.setHealth(20);p.getFoodData().setFoodLevel(20);
        check(LuffyPowers.cast(p,2,20).contains("Gear 5")&&Rubber.gear(p),"Hold C enters Gear 5 under the updated controls");LuffyPowers.buttons(p,2);float health=p.getHealth();check(!Lightning.hit(caster,p,20)&&LuffyPowers.caught(p).equals("lightning")&&p.getHealth()==health,"Gear 5 catches actual incoming lightning instead of merely ignoring it");
        Zombie reflected=tremorTarget(level,420,y+12,415);float yaw=p.getYRot();LuffyPowers.buttons(p,0);luffyTicks(level,6,p);check(LuffyPowers.spinAge(p)==6&&LuffyPowers.shotCount()==0&&reflected.getHealth()==200,"Return first performs half of its spin while retaining the attack");p.setYRot(90);luffyTicks(level,5,p);check(reflected.getHealth()==200&&p.getYRot()==90,"Spin does not rotate the player's camera or fire early");luffyTicks(level,10,p);check(reflected.getHealth()<200&&LuffyPowers.caught(p).isEmpty()&&LuffyPowers.spinAge(p)<0,"Attack fires after the full spin toward the aim captured on release");reflected.discard();p.setYRot(0);
        Zombie gat=tremorTarget(level,420,y+12,412);clock(level,level.getGameTime()+100);for(int i=0;i<24;i++){LuffyPowers.input(p,new LuffyInputPayload(1,0,0,0));luffyTicks(level,1,p);}check(gat.getHealth()<200&&LuffyPowers.visualCount(p)>=20&&LuffyPowers.visualCount(p)<=90,"Held attack produces alternating Gatling damage with many bounded fist afterimages");LuffyPowers.buttons(p,0);luffyTicks(level,15,p);check(Punches.activeCount()==0,"Releasing Gatling stops its damaging fists");gat.discard();
        LuffyPowers.input(p,new LuffyInputPayload(0,0,0,0));p.setOnGround(false);p.setDeltaMovement(0,-1,0);LuffyPowers.tickPlayer(p);p.setOnGround(true);p.setDeltaMovement(Vec3.ZERO);clock(level,level.getGameTime()+10);LuffyPowers.tickPlayer(p);check(p.getDeltaMovement().y>0,"Gear 5 rebounds from a landing");
        var floor=p.blockPosition().below();var before=level.getBlockState(floor);clock(level,level.getGameTime()+20-level.getGameTime()%20);LuffyPowers.tickPlayer(p);check(level.getBlockState(floor).equals(before),"Awakening changes temporary physics and visuals without replacing terrain");
        check(!new LuffyInputPayload(0,0,Float.NaN,0).valid()&&!new LuffyInputPayload(9,0,0,0).valid(),"Luffy input rejects invalid rotations and mouse masks");FruitClaims.releaseOnDeath(p);check(!Rubber.gear(p)&&LuffyPowers.shotCount()==0&&LuffyPowers.visualCount(p)==0&&!p.getAbilities().mayfly,"Death cleans Luffy visuals, stored attacks, control, and Gear flight");p.discard();caster.discard();LuffyPowers.clear();Rubber.clear();System.out.println("CREEPERBORN_LUFFY_REGRESSION_PASSED");
    }

    private void checkWild(ServerLevel level) {
        Player p = player(level);
        p.snapTo(-12.5, y + 24, 3.5);
        for (int dy = 24; dy < 27; dy++)
            for (int x = -14; x < -10; x++)
                for (int z = 2; z < 6; z++)
                    level.setBlockAndUpdate(new BlockPos(x, (int)y + dy, z), Blocks.AIR.defaultBlockState());
        check(WildPowers.consume(p, Relics.wildFruit()) && CombatNetwork.selection(p) == 29 && WildPowers.tier(p) == 1,
            "Wild-Wild is a distinct claim and selection");
        Zombie hostile = tremorTarget(level, -12.5, y + 24, 4.5);
        Zombie unprovoked = tremorTarget(level, -12.5, y + 24, 5.5);
        hostile.setTarget(p);
        check(hostile.getTarget() == p, "Wild-Wild owner in human form can be targeted normally");
        for (WildForm form : WildForm.values()) {
            clock(level, level.getGameTime() + 20);
            check(WildPowers.cast(p, form.ordinal() / 2, form.ordinal() % 2 == 0 ? 0 : 12).contains(form.title)
                && WildPowers.form(p) == form, "Wild tier one can enter " + form.title);
            unprovoked.setTarget(p);
            check(unprovoked.getTarget() == null, "Hostiles ignore unprovoked " + form.title + " form");
            if (form == WildForm.WOLF) {
                check(hostile.getTarget() == null && !net.minecraft.world.entity.ai.targeting.TargetingConditions.forCombat().test(level, hostile, p),
                    "Transforming hides an existing target from mob goals and combat sensors");
                hostile.hurtServer(level, p.damageSources().playerAttack(p), 3);
                hostile.setTarget(p);
                check(hostile.getTarget() == p && unprovoked.getTarget() == null,
                    "Successful damage provokes only the mob the Wild player hit");
            }
            check(WaterRules.protectedWater(p) == form.aquatic, "Only the aquatic Wild forms bypass the water curse");
        }
        clock(level, level.getGameTime() + 20);
        check(WildPowers.cast(p, 2, 12).contains("human") && WildPowers.form(p) == null, "Repeat form returns to human");
        unprovoked.setTarget(p);
        check(unprovoked.getTarget() == p, "Returning to human restores ordinary mob targeting");
        hostile.discard();
        unprovoked.discard();
        clock(level, level.getGameTime() + 20);
        check(WildPowers.cast(p, 1, 12).contains("Parrot") && p.getAbilities().mayfly
            && WildPowers.flightRemaining(p) == 10800, "Parrot grants survival flight for nine minutes");
        p.setOnGround(true);
        WildPowers.tickPlayer(p);
        check(WildPowers.flightRemaining(p) == 10800, "Standing does not spend Parrot flight");
        p.setOnGround(false);
        p.getAbilities().flying = true;
        for (int i = 0; i < 10800; i++) {
            clock(level, level.getGameTime() + 1);
            WildPowers.tickPlayer(p);
        }
        check(WildPowers.flightRemaining(p) == 0 && !p.getAbilities().mayfly && !p.getAbilities().flying,
            "Parrot loses granted flight after exactly 10800 airborne flight ticks");
        WildPowers.forget(p);
        WildPowers.cast(p, 1, 12);
        check(!p.getAbilities().mayfly, "Reentering Parrot during rest cannot refresh flight");
        clock(level, level.getGameTime() + WildPowers.REST_TICKS);
        WildPowers.tickPlayer(p);
        check(p.getAbilities().mayfly && WildPowers.flightRemaining(p) == 10800, "Parrot flight refills after 30 seconds");
        FruitClaims.releaseOnDeath(p);
        check(WildPowers.form(p) == null && !p.getAbilities().mayfly && FruitClaims.owner("wild") == null,
            "Losing Wild-Wild clears the native form, granted flight and claim");
        System.out.println("CREEPERBORN_WILD_REGRESSION_PASSED");
    }

    private void checkHarmonyMoves(ServerLevel level) {
        double floor = y + 8;
        int x = -12, z = 30;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -1; dz <= 11; dz++) {
            level.setBlockAndUpdate(new BlockPos(x + dx, (int)floor - 1, z + dz), Blocks.STONE.defaultBlockState());
            for (int dy = 0; dy <= 4; dy++)
                level.setBlockAndUpdate(new BlockPos(x + dx, (int)floor + dy, z + dz), Blocks.AIR.defaultBlockState());
        }
        Player caster = player(level);
        caster.snapTo(x + .5, floor, z + .5, 0, 0);
        Zombie target = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.EVENT);
        target.setNoAi(true);
        target.snapTo(x + .5, floor, z + 5.5);
        level.addFreshEntity(target);
        Mastery.grant(caster, Element.FIRE, 3);
        Progress.select(caster, Element.FIRE);
        check(!HarmonyMoves.press(caster, Element.FIRE), "One mastered element cannot unlock Hold Z");
        for (Element element : Element.values()) Mastery.grant(caster, element, 3);

        float health = target.getHealth();
        check(CombatNetwork.press(caster, 0).isEmpty() && target.getHealth() == health,
            "Harmony Z waits to distinguish a tap from a hold");
        check(HarmonyMoves.release(caster) && target.getHealth() < health, "Harmony tap Z still casts Fire Lance");
        target.clearFire();
        target.setHealth(target.getMaxHealth());
        target.damageCooldownTime = 0;

        Progress.select(caster, Element.EARTH);
        target.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        check(HarmonyMoves.metalDamage(target) == 0, "Leather is safe from Metal Crush");
        target.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        check(HarmonyMoves.metalDamage(target) == .5f, "Only the metal piece counts in mixed armor");
        HarmonyMoves.press(caster, Element.EARTH);
        clock(level, level.getGameTime() + 7);
        HarmonyMoves.tick();
        health = target.getHealth();
        check(health < target.getMaxHealth(), "Metal Crush damages an armored target on activation");
        target.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, ItemStack.EMPTY);
        target.damageCooldownTime = 0;
        clock(level, level.getGameTime() + 20);
        HarmonyMoves.heartbeat(caster);
        HarmonyMoves.tick();
        check(target.getHealth() == health, "Taking off the last metal piece stops Metal Crush");

        Progress.select(caster, Element.AIR);
        target.damageCooldownTime = 0;
        Vec3 beforeAir = target.position();
        HarmonyMoves.press(caster, Element.AIR);
        clock(level, level.getGameTime() + 7);
        HarmonyMoves.tick();
        check(target.getHealth() < health && target.position().equals(beforeAir)
                && !HarmonyMoves.rooted(target), "Vacuum damages a target in place without restraining them");
        HarmonyMoves.release(caster);

        var overworldClock = level.registryAccess().get(net.minecraft.world.clock.WorldClocks.OVERWORLD).orElseThrow();
        long savedTime = level.getOverworldClockTime();
        Progress.select(caster, Element.WATER);
        level.clockManager().setTotalTicks(overworldClock, 14000 + 24000);
        HarmonyMoves.press(caster, Element.WATER);
        clock(level, level.getGameTime() + 7);
        HarmonyMoves.tick();
        check(!HarmonyMoves.rooted(target), "Bloodbending stays unavailable outside a full moon");
        level.clockManager().setTotalTicks(overworldClock, 14000);
        HarmonyMoves.press(caster, Element.WATER);
        clock(level, level.getGameTime() + 7);
        HarmonyMoves.tick();
        check(HarmonyMoves.rooted(target), "Water Hold Z catches a target on a full-moon night");
        for (int elapsed = 1; elapsed <= 60; elapsed++) {
            clock(level, level.getGameTime() + 1);
            HarmonyMoves.heartbeat(caster);
            HarmonyMoves.tick();
            if (elapsed == 59) check(HarmonyMoves.rooted(target), "Bloodbending holds through the last tick");
        }
        check(!HarmonyMoves.rooted(target), "Bloodbending expires at three seconds");
        level.clockManager().setTotalTicks(overworldClock, savedTime);

        Progress.select(caster, Element.FIRE);
        target.damageCooldownTime = 0;
        target.setHealth(target.getMaxHealth());
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
        var cover = new BlockPos(x, (int)floor + 1, z + 3);
        level.setBlockAndUpdate(cover, Blocks.STONE.defaultBlockState());
        HarmonyMoves.press(caster, Element.FIRE);
        clock(level, level.getGameTime() + 10);
        HarmonyMoves.release(caster);
        check(target.getHealth() == target.getMaxHealth(), "Solid cover stops Blue Lightning");
        level.setBlockAndUpdate(cover, Blocks.AIR.defaultBlockState());
        clock(level, level.getGameTime() + 500);
        HarmonyMoves.press(caster, Element.FIRE);
        clock(level, level.getGameTime() + 10);
        check(target.getHealth() == target.getMaxHealth(), "Blue Lightning waits for Z release");
        HarmonyMoves.release(caster);
        check(target.getHealth() == target.getMaxHealth() - 10,
            "Blue Lightning deals five hearts on a clear hit to an unarmored target: " + target.getHealth());
        LightningBolts.cancel(caster);
        Creeperborn.ABILITIES.forget(caster);
        caster.discard();
        target.discard();
    }

    private void run(ServerLevel level) {
        try { Class.forName("net.minecraft.server.network.ServerGamePacketListenerImpl"); }
        catch (ClassNotFoundException error) { throw new AssertionError(error); }
        y = level.getMaxY() - 40;
        checkDoorFruit(level);
        checkDangerousDoors(level);
        checkTridentCuring(level);
        checkExplicitFruitCommands(level);
        checkPhoenix(level);
        checkLightning(level);
        checkLightningChargeAndFlashes(level);
        checkStaticField(level);
        checkRubberLightningCounter(level);
        checkDarkMoves(level);
        checkDarkCaptures(level);
        checkFoundSecondFruit(level);
        checkOp(level);
        checkGravity(level);
        checkStringFruit(level);checkPaw(level);checkTremor(level);checkLoveSand(level);checkIceMagma(level);checkAzure(level);checkNature(level);checkCelestial(level);checkSolar(level);checkZoans(level);checkLuffy(level);checkTime(level);checkWild(level);
        checkElementCollection(level);checkFruitArtwork(level);
        checkVortex(level);
        checkElementAreasOnTerraces(level);
        checkQuietMastery(level);
        checkGuardMaterials(level);
        checkShackleArea(level);
        checkAirborneShackle(level);
        checkElementCooldowns(level);
        checkHarmonyMoves(level);
        checkAirSteps(level);
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 12; z++) {
            level.setBlockAndUpdate(new BlockPos(x, (int)y - 1, z), Blocks.STONE.defaultBlockState());
            for (int dy = 0; dy <= 4; dy++)
                level.setBlockAndUpdate(new BlockPos(x, (int)y + dy, z), Blocks.AIR.defaultBlockState());
        }
        Player cycling = player(level);
        check(Progress.cycle(cycling, 1) == null && Progress.cycle(cycling, -1) == null, "No cycling without hearts");
        Progress.consume(cycling, Relics.heart(Element.EARTH));
        check(Progress.cycle(cycling, -1) == Element.EARTH, "Single unlocked element stays selected");
        Progress.consume(cycling, Relics.heart(Element.AIR));
        check(Progress.cycle(cycling, 1) == Element.EARTH && Progress.cycle(cycling, -1) == Element.AIR,
            "Forward and reverse cycling skip locked elements and wrap");
        Progress.consume(cycling, Relics.heart(Element.WATER));
        cycling.addTag("cb_mode_fruit");
        check(Progress.cycle(cycling,1)==Element.WATER && !cycling.entityTags().contains("cb_mode_fruit")
            && Progress.cycle(cycling,1)==Element.AIR,"First R restores Water from fruit mode and the next R cycles");
        check(new ControlPayload(4,-1).validRequest() && new ControlPayload(4,1).validRequest()
            && !new ControlPayload(4,-2).validRequest(),"Fruit-cycle packets validate both directions");
        check(new ControlPayload(0,0).validRequest() && new ControlPayload(1,-1).validRequest()
            && new ControlPayload(1,1).validRequest() && new ControlPayload(2,2).validRequest()
            && !new ControlPayload(1,0).validRequest() && !new ControlPayload(2,3).validRequest()
            && !new ControlPayload(3,0).validRequest(), "Control packets validate actions, direction and move bounds");
        Player p = player(level);
        check(!Progress.all(p) && Progress.selected(p) == null, "Starts without powers");
        ItemStack renamed = new ItemStack(Items.HEART_OF_THE_SEA);
        renamed.set(DataComponents.CUSTOM_NAME, Component.literal("Earth Creeper Heart"));
        check(!Progress.consume(p, renamed), "Renamed vanilla items cannot unlock powers");
        for (Element e : Element.values()) {
            ItemStack heart = Relics.heart(e);
            check(Progress.consume(p, heart) && heart.isEmpty() && Progress.unlocked(p, e), "Each heart unlocks and consumes once");
            ItemStack duplicate = Relics.heart(e);
            check(!Progress.consume(p, duplicate) && duplicate.getCount() == 1, "Duplicates stay available for trading");
        }
        check(Progress.all(p) && count(p, "trident") == 1 && count(p, "focus") == 0, "Hearts grant no focus; all four elements still grant exactly one trident");
        check(Mastery.tier(p, Element.EARTH) == 1 && !Mastery.allowed(p, Element.EARTH, 1), "Heart starts with basic move only");
        check(Mastery.tier(9, 300) == 1 && Mastery.tier(10, 299) == 1 && Mastery.tier(10, 300) == 2,
            "Second move requires both use count and active time");
        check(Mastery.tier(39, 1200) == 2 && Mastery.tier(40, 1199) == 2 && Mastery.tier(40, 1200) == 3,
            "Third move requires both use count and active time");
        Player learner = player(level); Progress.consume(learner, Relics.heart(Element.AIR));
        Creeperborn.ABILITIES.move(learner,1);
        check(Creeperborn.ABILITIES.cast(learner).contains("locked"), "Mastery gate blocks advanced move before unlock");
        Creeperborn.ABILITIES.move(learner,0); Creeperborn.ABILITIES.cast(learner);
        check(Mastery.uses(learner,Element.AIR) == 0, "Empty cast grants no use credit");
        Mastery.credit(learner,Element.AIR); Mastery.credit(learner,Element.AIR);
        check(Mastery.uses(learner,Element.AIR) == 1, "Use credit limited to once per second");
        Mastery.grant(learner,Element.AIR,2); Player restored = player(level);
        for (String tag : learner.entityTags()) restored.addTag(tag);
        check(Mastery.tier(restored,Element.AIR) == 2 && Mastery.seconds(restored,Element.AIR) == 300,
            "Mastery restored from persistent player tags");
        check(!Mastery.harmony(p), "Collecting four hearts alone does not grant Harmony");
        for (Element e : Element.values()) Mastery.grant(p,e,3);
        Mastery.grant(p,Element.AIR,2); // Preserve baseline checks below without all-four mastery bonus.
        check(Progress.cycle(p) == Element.EARTH, "Cycles all unlocked elements");

        Progress.select(p, Element.WATER); Creeperborn.ABILITIES.move(p, 2); p.setHealth(12);
        check(Creeperborn.ABILITIES.cast(p).equals("Mending Flow!") && p.getHealth() > 12 && p.getHealth() < 16,
            "Water still works at reduced strength without a source");
        Creeperborn.ABILITIES.clear(); Creeperborn.ABILITIES.move(p, 2); p.setHealth(12);
        ItemStack bucket = new ItemStack(Items.WATER_BUCKET);
        bucket.set(DataComponents.CUSTOM_NAME, Component.literal("Travel water")); p.addItem(bucket);
        check(Creeperborn.ABILITIES.cast(p).equals("Mending Flow!") && Math.abs(p.getHealth()-17.2)<.001, "Bucket enables collection-boosted healing");
        check(Creeperborn.ABILITIES.cast(p).startsWith("Cooling down") && Math.abs(p.getHealth()-17.2)<.001, "Cooldown prevents repeated healing");
        Progress.select(p, Element.EARTH); Creeperborn.ABILITIES.move(p, 1); Creeperborn.ABILITIES.cast(p);
        check(Creeperborn.ABILITIES.rocks.guarded(p), "Stone Guard creates frontal rocks");
        Zombie front = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND); front.snapTo(.5, y, 3.5);
        Zombie rear = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND); rear.snapTo(.5, y, -3.5);
        check(Creeperborn.ABILITIES.rocks.blocks(p, p.damageSources().mobAttack(front)), "Stone Guard blocks front");
        check(!Creeperborn.ABILITIES.rocks.blocks(p, p.damageSources().mobAttack(rear)), "Stone Guard leaves rear exposed");
        Progress.select(p, Element.FIRE); Creeperborn.ABILITIES.move(p, 2); Creeperborn.ABILITIES.cast(p);
        check(p.hasEffect(MobEffects.FIRE_RESISTANCE), "Heat Shield grants fire protection");
        p.setOnGround(false);
        p.setXRot(-45);
        Progress.select(p, Element.AIR); Creeperborn.ABILITIES.move(p, 1); Creeperborn.ABILITIES.cast(p);
        check(p.getDeltaMovement().y > .6, "Air Step launches a player aiming up");
        p.setXRot(0);
        p.setDeltaMovement(0, 0, 0);

        Zombie z = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        z.snapTo(.5, y, 6.5); z.setNoAi(true); level.addFreshEntity(z);
        Progress.select(p, Element.EARTH); Creeperborn.ABILITIES.move(p, 0); String boulderCast = Creeperborn.ABILITIES.cast(p);
        StringBuilder path = new StringBuilder();
        for (int i = 0; i < Rocks.RISE_TICKS; i++) Creeperborn.ABILITIES.rocks.tick();
        check(z.getHealth() == 20 && Creeperborn.ABILITIES.rocks.activeBoulders() == 1,
            "Boulder rises before it travels or deals damage");
        for (int i = 0; i < 10; i++) {
            Creeperborn.ABILITIES.rocks.tick(); path.append(Creeperborn.ABILITIES.rocks.activeBoulders()).append(',');
        }
        check(z.getHealth() < 20, "Earth Bolt hits hostile: cast=" + boulderCast + ", active path=" + path
            + ", visible=" + p.hasLineOfSight(z) + ", queried=" + level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(17)).contains(z)
            + ", displays=" + level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class, p.getBoundingBox().inflate(17)).stream().map(d -> d.position().toString()).toList());
        Zombie blocked = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        blocked.snapTo(.5, y, 9.5); blocked.setNoAi(true); level.addFreshEntity(blocked);
        z.discard();
        for (int x = -1; x <= 1; x++) for (int dy = 0; dy <= 2; dy++)
            level.setBlockAndUpdate(new BlockPos(x, (int)y + dy, 3), Blocks.STONE.defaultBlockState());
        Progress.select(p, Element.FIRE); Creeperborn.ABILITIES.move(p, 0); Creeperborn.ABILITIES.cast(p);
        check(blocked.getHealth() == 20, "Solid wall blocks targeted abilities"); blocked.discard();
        for (int x = -1; x <= 1; x++) for (int dy = 0; dy <= 2; dy++)
            level.setBlockAndUpdate(new BlockPos(x, (int)y + dy, 3), Blocks.AIR.defaultBlockState());

        Villager v = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
        v.snapTo(2.5, y, .5); level.addFreshEntity(v); var offers = v.getOffers();
        Player other = player(level);
        check(!Creeperborn.GUARDIANS.assign(other, v, Element.AIR), "Four elements required for villagers");
        check(Creeperborn.GUARDIANS.assign(p, v, Element.WATER), "Trident progression enables guardian assignment");
        for (Element e : Element.values()) other.addTag("cb_unlock_" + e.key());
        check(!Creeperborn.GUARDIANS.assign(other, v, Element.FIRE), "Another player cannot steal a guardian");
        check(v.getOffers() == offers, "Villager offers preserved");
        Zombie invader = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        invader.snapTo(5.5, y, .5); invader.setNoAi(true); level.addFreshEntity(invader);
        Creeperborn.GUARDIANS.tick();
        check(invader.getHealth() < 20 && v.getHealth() == 20, "Guardian attacks hostile without harming itself");
        check(Creeperborn.GUARDIANS.release(p, v) && Guardians.element(v) == null, "Owner can release guardian");
        invader.discard(); v.discard();

        Creeper c = EntityTypes.CREEPER.create(level, EntitySpawnReason.COMMAND);
        c.snapTo(.5, y, 4.5); Creeperborn.CREEPERS.assign(c, Element.FIRE); level.addFreshEntity(c);
        c.hurtServer(level, p.damageSources().playerAttack(p), 200);
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(-5, y - 2, -5, 6, y + 3, 12),
            item -> Relics.kind(item.getItem()).equals("heart:fire"));
        check(drops.size() == 1, "Player kill drops one correct elemental heart");
        Creeperborn.CREEPERS.died(c, p.damageSources().playerAttack(p));
        check(level.getEntitiesOfClass(ItemEntity.class, new AABB(-5, y - 2, -5, 6, y + 3, 12),
            item -> Relics.kind(item.getItem()).equals("heart:fire")).size() == 1, "Duplicate callbacks cannot duplicate hearts");
        check(CommandChecks.execute(server, server.createCommandSourceStack(), "creeperborn move 4") == Integer.MIN_VALUE,
            "Invalid move slot rejected");
        for (Element e : Element.values()) for (int slot = 0; slot < 3; slot++) {
            Player caster = player(level); Mastery.grant(caster,e,3); Progress.select(caster, e);
            caster.addItem(new ItemStack(Items.WATER_BUCKET)); caster.setHealth(12);
            Zombie target = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            target.snapTo(.5, y, 3.5); target.setNoAi(true); check(level.addFreshEntity(target), "Move target added");
            Creeperborn.ABILITIES.move(caster, slot);
            if (e == Element.AIR && slot == 1) caster.setOnGround(true);
            check(Creeperborn.ABILITIES.cast(caster).equals(e.moves[slot] + "!"), "Every move casts: " + e.moves[slot]);
            if (e == Element.EARTH && slot == 0) for (int i = 0; i < 10 + Rocks.RISE_TICKS; i++) Creeperborn.ABILITIES.rocks.tick();
            if(e==Element.AIR&&slot==2)Creeperborn.ABILITIES.vortices.tick();
            if(slot==1&&e==Element.FIRE)check(FireAnimations.activeCount()>0,"Flame Ring creates an expanding circle model");
            if(slot==0&&e==Element.FIRE)check(FireAnimations.activeCount()>0,"Fire Z creates a fireball and trail model");
            if(slot==0&&e==Element.WATER)check(WaterAnimations.activeCount()>0,"Water Whip creates a flowing model effect");
            if (slot == 0 || (slot == 2 && e == Element.AIR) || (slot == 1 && e == Element.FIRE))
                check(target.getHealth() < 20, "Offensive move damages hostile: " + e.moves[slot]);
            if (slot == 1 && e == Element.WATER)
                check(caster.hasEffect(MobEffects.RESISTANCE), "Defensive move grants resistance");
            if (slot == 1 && e == Element.EARTH) check(Creeperborn.ABILITIES.rocks.guarded(caster), "Frontal rock guard created");
            if (slot == 2 && e == Element.EARTH) check(Shackles.rooted(target)&&Shackles.remaining(target)==80, "Slab Shackles roots hostile for four seconds");
            if (slot == 1 && e == Element.WATER) {
                check(Creeperborn.ABILITIES.pushRemaining(target)==0,"Tidal arms rise before pushing");
                for(int phase=0;phase<WaterAnimations.GUARD_WINDUP;phase++){clock(level,level.getGameTime()+1);Creeperborn.ABILITIES.tick();}
                check(Creeperborn.ABILITIES.pushRemaining(target) == 10, "Tidal Guard requests ten-block push");
                check(target.getHealth()<20,"Tidal Guard damages hostile while pushing");
            }
            if(slot==1&&e==Element.FIRE)check(Math.abs(Creeperborn.ABILITIES.pushRemaining(target)-4*EnvironmentPower.strength(caster,e))<.001,
                "Flame Ring requests sustained four-block push scaled by environment");
            if (slot == 2 && e == Element.WATER) check(caster.getHealth() == 16, "Mending Flow heals four health");
            if (slot == 2 && e == Element.FIRE) check(caster.hasEffect(MobEffects.FIRE_RESISTANCE), "Heat Shield protects");
            if (slot == 1 && e == Element.AIR) check(caster.getDeltaMovement().y > .45, "Air Step lifts a grounded caster");
            if (slot == 2 && e == Element.AIR) check(target.getDeltaMovement().z < 0, "Vortex pulls target inward");
            if (e == Element.AIR && slot == 1)
                check(Creeperborn.ABILITIES.cast(caster).equals("Air Step!") && Mastery.uses(caster,e) == 40,
                    "Air Step repeats without cooldown and grants no use credit");
            else check(Creeperborn.ABILITIES.cast(caster).startsWith("Cooling down"), "Other moves enforce cooldowns");
            target.discard();
        }
        Creeper natural = EntityTypes.CREEPER.create(level, EntitySpawnReason.COMMAND);
        Creeperborn.config().naturalCreepers = true; Creeperborn.config().elementalChance = 1;
        Creeperborn.CREEPERS.track(natural); Element rolled = ElementalCreepers.element(natural);
        check(rolled != null, "Natural conversion uses configured probability");
        natural.removeTag("cb_creeper_" + rolled.key()); Creeperborn.CREEPERS.track(natural);
        check(ElementalCreepers.element(natural) == null, "Already examined creeper cannot reroll");
        Creeper split = EntityTypes.CREEPER.create(level, EntitySpawnReason.COMMAND); split.addTag("ns_creeper");
        Creeperborn.CREEPERS.track(split); check(ElementalCreepers.element(split) == null, "Night Splitters creepers excluded");
        for (Element e : new Element[]{Element.WATER}) {
            Creeperborn.ABILITIES.clear(); Player caster = player(level); Mastery.grant(caster,e,3);
            caster.addItem(new ItemStack(Items.WATER_BUCKET)); Progress.select(caster, e);
            Zombie target = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            target.snapTo(.5, y, 2.5); target.setNoAi(true); level.addFreshEntity(target);
            Creeperborn.ABILITIES.move(caster, e == Element.EARTH ? 2 : 1); Creeperborn.ABILITIES.cast(caster);
            double start = target.getZ(), expected = 10;
            for (int tick = 0; tick < 36; tick++) { clock(level,level.getGameTime()+1);target.travel(net.minecraft.world.phys.Vec3.ZERO); Creeperborn.ABILITIES.tick(); }
            double travelled = target.getZ() - start;
            check(travelled >= expected - 1 && travelled <= expected + 1,
                e.title + " actual push distance: " + travelled + ", expected about " + expected);
            target.discard();
        }
        Creeperborn.ABILITIES.clear(); Player tidal = player(level); Mastery.grant(tidal,Element.WATER,3);
        tidal.addItem(new ItemStack(Items.WATER_BUCKET)); Progress.select(tidal, Element.WATER);
        // Keep all four directions inside the same fully loaded entity chunk.
        for (int x = 5; x <= 12; x++) for (int gridZ = 5; gridZ <= 12; gridZ++) {
            level.setBlockAndUpdate(new BlockPos(x, (int)y - 1, gridZ), Blocks.STONE.defaultBlockState());
            for (int dy = 0; dy <= 4; dy++) level.setBlockAndUpdate(new BlockPos(x, (int)y + dy, gridZ), Blocks.AIR.defaultBlockState());
        }
        tidal.snapTo(8.5, y, 8.5);
        java.util.List<Zombie> surrounding = new java.util.ArrayList<>();
        for (int[] offset : new int[][]{{2,0},{-2,0},{0,2},{0,-2}}) {
            Zombie target = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            target.snapTo(8.5 + offset[0], y, 8.5 + offset[1]); target.setNoAi(true);
            check(level.addFreshEntity(target), "Tidal target added"); surrounding.add(target);
        }
        Creeperborn.ABILITIES.move(tidal, 1); Creeperborn.ABILITIES.cast(tidal);
        check(WaterAnimations.activeCount()==1,"Tidal Guard uses one bounded animated display");
        for(int phase=0;phase<WaterAnimations.GUARD_WINDUP;phase++){clock(level,level.getGameTime()+1);Creeperborn.ABILITIES.tick();}
        for (Zombie target : surrounding) {
            check(Creeperborn.ABILITIES.pushRemaining(target) == 10, "Tidal Guard covers front, rear and both sides: pos="
                + target.position() + ", remaining=" + Creeperborn.ABILITIES.pushRemaining(target) + ", visible=" + tidal.hasLineOfSight(target)); target.discard();
        }
        WaterAnimations.forget(tidal);check(WaterAnimations.activeCount()==0,"Water effects clean up on owner removal");
        Mastery.grant(tidal,Element.EARTH,3); Progress.select(tidal, Element.EARTH); Creeperborn.ABILITIES.move(tidal, 1);
        Creeperborn.ABILITIES.cast(tidal);
        var rockVisuals = level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class,
            new AABB(5, y - 2, 5, 12, y + 5, 12));
        check(rockVisuals.size() == 6 && rockVisuals.stream().allMatch(display -> !display.shouldBeSaved()),
            "Temporary rock visuals are excluded from world saves");
        check(new CastPayload(3,2).valid() && !new CastPayload(-1,0).valid() && !new CastPayload(4,0).valid()
            && !new CastPayload(0,3).valid(), "Combat packet bounds validated");
        var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), level.registryAccess());
        CastPayload.CODEC.encode(buffer, new CastPayload(2,1));
        check(CastPayload.CODEC.decode(buffer).equals(new CastPayload(2,1)), "Combat packet codec round trip"); buffer.release();
        checkHarmony(level);
        checkRubber(level);
        checkSpawnBudget(level);
        checkFruitWater(level);
        checkMoveRouting(level);
        checkReachAndNourishment(level);
        checkFiftyBlocksAndShield(level);
        checkStretchPunches(level);
        checkFlightCleanup(level);
        Player lavaMaster=player(level);
        for(Element e:Element.values())Mastery.grant(lavaMaster,e,3);
        check(!Rubber.unlocked(lavaMaster)&&Rubber.damage(lavaMaster,lavaMaster.damageSources().lava(),10)==0,
            "All-four mastery grants lava immunity without any fruit");
        check(WaterRules.mastered(lavaMaster)&&lavaMaster.canBreatheUnderwater(),"All-four mastery grants underwater breathing without a fruit");
        check(!lavaMaster.canFreeze(),"All-four mastery prevents native freezing");
        lavaMaster.setTicksFrozen(200);WaterRules.apply(lavaMaster);
        check(lavaMaster.getTicksFrozen()==0,"Mastery clears preexisting frozen buildup");
        check(Rubber.damage(lavaMaster,lavaMaster.damageSources().freeze(),4)==0,"Mastery rejects freezing damage without a fruit");
        lavaMaster.setAirSupply(1);WaterRules.apply(lavaMaster);
        check(lavaMaster.getAirSupply()==lavaMaster.getMaxAirSupply(),"Nonfruit master replenishes air");
        float breathBefore=lavaMaster.getHealth();
        lavaMaster.hurtServer(level,lavaMaster.damageSources().drown(),4);
        check(lavaMaster.getHealth()==breathBefore,"Native drowning damage cannot hurt a nonfruit master");
        lavaMaster.damageCooldownTime=0;
        float lavaBefore=lavaMaster.getHealth();lavaMaster.hurtServer(level,lavaMaster.damageSources().lava(),4);
        check(lavaMaster.getHealth()==lavaBefore,"Native lava damage respects elemental mastery immunity");
        lavaMaster.damageCooldownTime=0;
        check(Rubber.damage(lavaMaster,lavaMaster.damageSources().fall(),100)==0,"All-four mastery negates fall damage without a fruit");
        lavaMaster.hurtServer(level,lavaMaster.damageSources().fall(),100);
        check(lavaMaster.getHealth()==lavaBefore,"Native fall damage is blocked by all-four mastery");
        check(Rubber.damage(lavaMaster,lavaMaster.damageSources().generic(),4)==4,"Mastery leaves ordinary damage unchanged");
        lavaMaster.setRemainingFireTicks(100);WaterRules.apply(lavaMaster);
        check(!lavaMaster.isOnFire(),"Mastery clears residual burning after lava");
        Mastery.grant(lavaMaster,Element.AIR,2);
        check(Rubber.damage(lavaMaster,lavaMaster.damageSources().lava(),10)==10,"Three mastered elements are insufficient for lava immunity");
        check(Rubber.damage(lavaMaster,lavaMaster.damageSources().fall(),4)==4,"Dropping one mastery removes fall immunity");
        lavaMaster.damageCooldownTime=0;float fallBefore=lavaMaster.getHealth();
        lavaMaster.hurtServer(level,lavaMaster.damageSources().fall(),4);
        check(lavaMaster.getHealth()<fallBefore,"Native fall damage returns without full mastery");
        check(!WaterRules.mastered(lavaMaster)&&!lavaMaster.canBreatheUnderwater(),"Losing one mastery removes underwater breathing");
        check(lavaMaster.canFreeze()&&Rubber.damage(lavaMaster,lavaMaster.damageSources().freeze(),4)==4,"Losing one mastery restores normal freezing");
        lavaMaster.setTicksFrozen(180);WaterRules.apply(lavaMaster);
        check(lavaMaster.getTicksFrozen()==180,"Nonmaster keeps ordinary frozen buildup");
        check(Rubber.damage(lavaMaster,lavaMaster.damageSources().drown(),4)==4,"Drowning protection requires all-four mastery");
        Player airOnly=player(level);Mastery.grant(airOnly,Element.AIR,3);
        check(Rubber.damage(airOnly,airOnly.damageSources().fall(),4)==4,"Air-only mastery does not grant the all-four reward");
        Player budget = player(level);
        for (int i = 0; i < 64; i++) check(CombatNetwork.allow(budget), "Normal input packet budget accepted");
        check(!CombatNetwork.allow(budget), "Excess combat packets ignored");
    }
    private void checkStretchPunches(ServerLevel level){
        Player p=player(level);p.snapTo(-12,y+8,-14);
        check(Rubber.consume(p,Relics.fruit()),"Animation fixture acquires Rubber");Rubber.grant(p,3);
        var body=p.getBoundingBox();
        Zombie target=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);target.snapTo(-12,y+8,6);target.setNoAi(true);target.setNoGravity(true);level.addFreshEntity(target);
        Rubber.cast(p,0,8);
        check(Punches.activeCount()==1&&!Punches.lastLeft(p),"First punch uses right arm");
        check(target.getHealth()==20,"Distant target is not hit before fist reaches it");
        Punches.tick();check(target.getHealth()<20,"Extending fist sweeps into distant hostile");
        float after=target.getHealth();for(int tick=0;tick<5;tick++)Punches.tick();
        check(target.getHealth()==after&&Punches.activeCount()==0,"Retraction does not hit twice and displays expire");
        check(p.getBoundingBox().equals(body),"Stretch punch does not extend player body hitbox");
        var visuals=level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class,p.getBoundingBox().inflate(22));
        check(visuals.stream().noneMatch(d->d.getCustomName()!=null&&d.getCustomName().getString().startsWith("cb_punch|")),
            "Completed punch removes its temporary display entities");
        Rubber.clear();target.setHealth(20);target.damageCooldownTime=0;
        for(int dy=8;dy<=10;dy++)level.setBlockAndUpdate(new BlockPos(-12,(int)y+dy,-8),Blocks.STONE.defaultBlockState());
        Rubber.cast(p,0,8);
        var activeVisuals=level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class,p.getBoundingBox().inflate(22));
        check(activeVisuals.stream().filter(d->d.getCustomName()!=null&&d.getCustomName().getString().startsWith("cb_punch|")).allMatch(d->!d.shouldBeSaved()),
            "Punch arm and fist are excluded from world saves");
        for(int tick=0;tick<6;tick++)Punches.tick();
        check(target.getHealth()==20,"Wall blocks stretching fist before the hostile behind it");
        for(int dy=8;dy<=10;dy++)level.setBlockAndUpdate(new BlockPos(-12,(int)y+dy,-8),Blocks.AIR.defaultBlockState());
        target.discard();FruitClaims.releaseOnDeath(p);Rubber.clear();
        check(Punches.visual("cb_punch|"+p.getUUID()+"|L|F").left()&&Punches.visual("bad")==null,"Punch visual metadata validates owner and side");
    }
    private void checkFlightCleanup(ServerLevel level){
        Player p=player(level);check(Rubber.consume(p,Relics.fruit()),"Flight cleanup test acquires Rubber");Rubber.grant(p,3);
        p.getAbilities().mayfly=true;p.getAbilities().flying=true;
        Rubber.cast(p,2,0);Rubber.forget(p);
        check(p.getAbilities().mayfly&&p.getAbilities().flying,"Preexisting flight permission survives Gear ending");
        FruitClaims.releaseOnDeath(p);
        Player interrupted=player(level);interrupted.getAbilities().mayfly=true;interrupted.getAbilities().flying=true;
        interrupted.addTag("cb_rubber_gear_flight");Rubber.recoverFlight(interrupted);
        check(!interrupted.getAbilities().mayfly&&!interrupted.getAbilities().flying&&!interrupted.entityTags().contains("cb_rubber_gear_flight"),
            "Rejoin cleans up saved Gear flight marker after interrupted session");
    }
    private void checkFiftyBlocksAndShield(ServerLevel level){
        for(int distance:new int[]{40,52})for(boolean mastered:new boolean[]{false,true}){
            Player p=player(level);p.snapTo(-12,y+5,-14);p.addItem(new ItemStack(Items.WATER_BUCKET));
            Mastery.grant(p,Element.WATER,3);if(mastered)for(Element e:Element.values())Mastery.grant(p,e,3);
            Progress.select(p,Element.WATER);Creeperborn.ABILITIES.clear();Creeperborn.ABILITIES.move(p,0);
            Zombie target=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
            target.snapTo(-12,y+5,-14+distance);target.setNoAi(true);target.setNoGravity(true);level.addFreshEntity(target);
            Creeperborn.ABILITIES.cast(p);
            check((target.getHealth()<target.getMaxHealth())==(mastered&&distance<50),"Elemental bolt extends to fifty blocks and stops beyond");
            target.discard();
            Zombie rockTarget=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
            rockTarget.snapTo(-12,y+5,-14+distance);rockTarget.setNoAi(true);rockTarget.setNoGravity(true);level.addFreshEntity(rockTarget);
            Creeperborn.ABILITIES.rocks.throwBoulder(p,1);
            for(int tick=0;tick<44+Rocks.RISE_TICKS;tick++)Creeperborn.ABILITIES.rocks.tick();
            check((rockTarget.getHealth()<rockTarget.getMaxHealth())==(mastered&&distance<50),"Earth projectile extends to fifty blocks and stops beyond");
            rockTarget.discard();Creeperborn.ABILITIES.clear();
        }
        Player shield=player(level);Mastery.grant(shield,Element.FIRE,3);Progress.select(shield,Element.FIRE);
        shield.setHealth(8);
        Creeperborn.ABILITIES.move(shield,2);Creeperborn.ABILITIES.cast(shield);
        check(shield.getHealth()==18&&shield.getMaxHealth()==20,"Heat Shield heals five red hearts without changing maximum health");
        check(shield.getEffect(MobEffects.RESISTANCE).getDuration()==(int)Math.round(160*EnvironmentPower.strength(shield,Element.FIRE)),
            "Heat Shield uses doubled eight-second base protection");
        check(shield.getAbsorptionAmount()==shield.getMaxHealth()/2,"Heat Shield gives half maximum health in temporary hearts");
        check(shield.getEffect(MobEffects.ABSORPTION).getDuration()==shield.getEffect(MobEffects.RESISTANCE).getDuration(),
            "Extra hearts share Heat Shield physical-protection duration");
        float health=shield.getHealth(),absorbed=shield.getAbsorptionAmount();shield.hurtServer(level,shield.damageSources().generic(),4);
        check(shield.getHealth()==health&&shield.getAbsorptionAmount()<absorbed,"Heat Shield extra hearts absorb native damage");
        shield.removeEffect(MobEffects.ABSORPTION);check(shield.getAbsorptionAmount()==0,"Removing temporary absorption removes its extra hearts");
        Player stronger=player(level);Mastery.grant(stronger,Element.FIRE,3);Progress.select(stronger,Element.FIRE);
        stronger.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.ABSORPTION,600,3));stronger.setAbsorptionAmount(16);
        Creeperborn.ABILITIES.move(stronger,2);Creeperborn.ABILITIES.cast(stronger);
        check(stronger.getAbsorptionAmount()==16&&stronger.getEffect(MobEffects.ABSORPTION).getDuration()==600,
            "Heat Shield preserves stronger existing absorption");
        Creeperborn.ABILITIES.clear();
    }
    private void checkReachAndNourishment(ServerLevel level){
        for(boolean mastered:new boolean[]{false,true}){
            Player p=player(level);p.snapTo(-12,y+5,-14);p.addItem(new ItemStack(Items.WATER_BUCKET));
            Mastery.grant(p,Element.WATER,3);if(mastered)for(Element e:Element.values())Mastery.grant(p,e,3);
            Progress.select(p,Element.WATER);Creeperborn.ABILITIES.clear();Creeperborn.ABILITIES.move(p,0);
            Zombie target=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
            target.snapTo(-12,y+5,26);target.setNoAi(true);target.setNoGravity(true);level.addFreshEntity(target);
            Creeperborn.ABILITIES.cast(p);
            check((target.getHealth()<target.getMaxHealth())==mastered,"Harmony extends elemental Z beyond tier-three range to forty blocks");target.discard();
            p.snapTo(-14,y+5,-14);p.setYRot(-45);
            Creeperborn.ABILITIES.clear();Creeperborn.ABILITIES.rocks.throwBoulder(p,1);
            for(int tick=0;tick<26+Rocks.RISE_TICKS;tick++)Creeperborn.ABILITIES.rocks.tick();
            check(Creeperborn.ABILITIES.rocks.activeBoulders()==(mastered?1:0),"Mastered Earth boulder travels beyond baseline lifetime");Creeperborn.ABILITIES.clear();
        }
        Player nourished=player(level);Mastery.grant(nourished,Element.WATER,3);Progress.select(nourished,Element.WATER);
        nourished.getFoodData().setFoodLevel(2);nourished.setHealth(nourished.getMaxHealth());
        Creeperborn.ABILITIES.move(nourished,2);check(Creeperborn.ABILITIES.cast(nourished).equals("Mending Flow!"),"Mending Flow casts at full health while hungry");
        check(nourished.getFoodData().getFoodLevel()==20,"Mending Flow fills all hunger");
        check(Creeperborn.ABILITIES.cast(nourished).startsWith("Cooling down"),"Hunger refill preserves Mending cooldown");Creeperborn.ABILITIES.clear();
        Player rubber=player(level);rubber.snapTo(-12,y+5,-14);check(Rubber.consume(rubber,Relics.fruit()),"Reach test acquires Rubber");Rubber.grant(rubber,3);
        Zombie far=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);far.snapTo(-12,y+5,4);far.setNoAi(true);far.setNoGravity(true);level.addFreshEntity(far);
        Rubber.cast(rubber,0,8);check(far.getHealth()==far.getMaxHealth(),"Normal charged punch cannot reach eighteen blocks");
        Rubber.clear();Rubber.cast(rubber,2,0);Rubber.cast(rubber,0,0);Punches.tick();
        check(far.getHealth()<far.getMaxHealth(),"Gear 5 tap punch reaches eighteen blocks");
        Rubber.tickPlayer(rubber);
        check(rubber.getEffect(MobEffects.SPEED).getAmplifier()==2&&rubber.getEffect(MobEffects.JUMP_BOOST).getAmplifier()==3,
            "Gear 5 supplies Speed III and Jump Boost IV");
        far.discard();FruitClaims.releaseOnDeath(rubber);Rubber.clear();
    }
    private void checkMoveRouting(ServerLevel level){
        Player p=player(level);Mastery.grant(p,Element.WATER,3);p.addItem(new ItemStack(Items.WATER_BUCKET));
        Progress.select(p,Element.WATER);p.setHealth(10);
        check(CombatNetwork.press(p,2).equals("Mending Flow!")&&p.getHealth()==14,"C routes to selected Water immediately");
        check(Rubber.consume(p,Relics.fruit()),"Routing test acquires Rubber");Rubber.grant(p,3);
        check(CombatNetwork.press(p,2).isEmpty()&&p.getHealth()==14,"C press routes to newly selected Rubber, not stale Water");
        clock(level,level.getGameTime()+20);LuffyPowers.release(p,2);check(Rubber.gear(p),"Held C release activates Rubber Gear 5 after selection");
        Progress.select(p,Element.WATER);Creeperborn.ABILITIES.clear();p.setHealth(10);
        check(CombatNetwork.press(p,2).equals("Mending Flow!")&&p.getHealth()==14,"C routes back to element without a failed first cast");
        FruitClaims.releaseOnDeath(p);Rubber.clear();Creeperborn.ABILITIES.clear();
    }
    private void checkFruitWater(ServerLevel level) {
        Rubber.clear();
        for(int x=6;x<=10;x++)for(int z=-10;z<=-6;z++) {
            level.setBlockAndUpdate(new BlockPos(x,(int)y-1,z),Blocks.STONE.defaultBlockState());
            for(int dy=0;dy<4;dy++)level.setBlockAndUpdate(new BlockPos(x,(int)y+dy,z),Blocks.WATER.defaultBlockState());
        }
        Player ordinary=player(level);ordinary.snapTo(8.5,y,-8.5);
        check(WaterRules.submerged(ordinary)&&!WaterRules.suppressed(ordinary),"Ordinary submerged players retain swimming");
        check(!ordinary.canBreatheUnderwater(),"Nonfruit ordinary players retain normal breathing");
        Player fruit=player(level);Rubber.consume(fruit,Relics.fruit());Rubber.grant(fruit,3);
        check(Rubber.cast(fruit,2,0).contains("Gear 5!"),"Gear starts on land for drowning test");
        fruit.snapTo(8.5,y+1,-8.5);
        check(WaterRules.suppressed(fruit),"Fruit-only player is weak when eyes are underwater");
        fruit.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.WATER_BREATHING,600,0));
        fruit.setAirSupply(100);fruit.baseTick();
        check(fruit.getAirSupply()==99,"Fruit curse consumes normal air even with breathing potion");
        fruit.damageCooldownTime=0;fruit.setAirSupply(-19);float before=fruit.getHealth();fruit.baseTick();
        check(fruit.getHealth()<before&&Rubber.gear(fruit),"Native drowning damages an active Gear 5 player");
        WaterRules.apply(fruit);
        check(!Rubber.gear(fruit),"Submersion ends Gear 5");
        check(!fruit.getAbilities().mayfly,"Water suppression revokes Gear flight");
        fruit.setDeltaMovement(0,.8,0);double previousY=fruit.getY();
        fruit.travel(new net.minecraft.world.phys.Vec3(0,1,0));
        check(fruit.getY()<previousY&&fruit.getDeltaMovement().y<0,"Native travel overrides upward swim input with sinking");
        check(Rubber.cast(fruit,0,0).contains("disabled"),"Rubber powers disabled underwater");
        for(Element e:Element.values())Mastery.grant(fruit,e,2);
        Progress.select(fruit,Element.WATER);
        check(WaterRules.suppressed(fruit)&&Creeperborn.ABILITIES.cast(fruit).contains("disabled"),
            "Owning all hearts or selecting Water cannot bypass fruit weakness");
        fruit.snapTo(8.5,y+3.8,-8.5);
        check(!WaterRules.suppressed(fruit),"Feet in shallow water with head above surface are safe");
        fruit.snapTo(.5,y,.5);check(!WaterRules.suppressed(fruit),"Dry land does not trigger fruit weakness");
        fruit.snapTo(8.5,y+1,-8.5);
        for(Element e:Element.values())Mastery.grant(fruit,e,3);
        check(WaterRules.mastered(fruit)&&!WaterRules.suppressed(fruit)&&fruit.canBreatheUnderwater(),
            "All four fully mastered elements restore swimming and grant underwater breathing");
        fruit.setAirSupply(-19);before=fruit.getHealth();fruit.damageCooldownTime=0;fruit.baseTick();WaterRules.apply(fruit);
        check(fruit.getAirSupply()==fruit.getMaxAirSupply()&&fruit.getHealth()==before,"Mastered fruit user restores air without drowning");
        check(Rubber.damage(fruit,fruit.damageSources().drown(),2)==0,"Harmony protects against drowning damage");
        fruit.setDeltaMovement(0,.3,0);double swimY=fruit.getY();
        fruit.travel(net.minecraft.world.phys.Vec3.ZERO);
        check(fruit.getY()>swimY,"Mastery restores native upward water movement");
        check(!Creeperborn.ABILITIES.cast(fruit).contains("disabled"),"Mastered player can cast underwater");
        Mastery.grant(fruit,Element.AIR,2);
        check(WaterRules.suppressed(fruit)&&!fruit.canBreatheUnderwater(),"Losing one mastery immediately restores the weakness");
        Player restored=player(level,fruit.getUUID());for(String tag:fruit.entityTags())restored.addTag(tag);restored.snapTo(8.5,y,-8.5);
        check(WaterRules.suppressed(restored),"Restored fruit ownership still applies water weakness");
        var buffer=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),level.registryAccess());
        WaterStatePayload.CODEC.encode(buffer,new WaterStatePayload(3));
        check(WaterStatePayload.CODEC.decode(buffer).flags()==3,"Water-state packet round trip");buffer.release();
        FruitClaims.releaseOnDeath(fruit);Rubber.clear();Creeperborn.ABILITIES.clear();
        for(int x=6;x<=10;x++)for(int z=-10;z<=-6;z++)for(int dy=0;dy<4;dy++)
            level.setBlockAndUpdate(new BlockPos(x,(int)y+dy,z),Blocks.AIR.defaultBlockState());
    }
    private void startRubberLive(ServerLevel level) {
        rubberLive=player(level); rubberLive.snapTo(-8,y,-8);
        Rubber.consume(rubberLive,Relics.fruit());Rubber.grant(rubberLive,3);
        rubberTarget=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
        rubberTarget.snapTo(-8,y,-3);rubberTarget.setNoAi(true);rubberTarget.setNoGravity(true);
        check(level.addFreshEntity(rubberTarget),"Rubber live hostile fixture added");
        Rubber.press(rubberLive,0);
        for(boolean mastered:new boolean[]{false,true}){
            Player caster=player(level);caster.snapTo(mastered?-8.5:8.5,y+5,6.5);
            Mastery.grant(caster,Element.EARTH,3);if(mastered)for(Element e:Element.values())Mastery.grant(caster,e,3);
            Progress.select(caster,Element.EARTH);
            Zombie target=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);target.snapTo(mastered?-8.5:8.5,y+5,9.5);
            target.setNoAi(true);target.setNoGravity(true);level.addFreshEntity(target);
            level.setBlockAndUpdate(BlockPos.containing(target.position().add(0,-5.1,0)),Blocks.STONE.defaultBlockState());
            Creeperborn.ABILITIES.move(caster,2);Creeperborn.ABILITIES.cast(caster);
            check(Shackles.remaining(target)==(mastered?234:80),"Shackles duration follows all-four mastery");
            if(mastered)slabMaster=target;else slabNormal=target;
        }
    }
    private boolean runRubberLive() {
        rubberTicks++;Rubber.tickPlayer(rubberLive);
        if(rubberTicks==8) {
            Rubber.release(rubberLive,0);
            check(rubberTarget.getHealth()<rubberTarget.getMaxHealth(),"Held punch damages a real aimed hostile");
            check(Rubber.uses(rubberLive)==41,"Successful punch credits fruit progression");
            Rubber.press(rubberLive,1);
        }
        if(rubberTicks==16) {
            check(rubberLive.getDeltaMovement().z>0,"Held grab pulls caster toward a nonplayer target");
            Rubber.release(rubberLive,1);
            check(rubberLive.getDeltaMovement().equals(net.minecraft.world.phys.Vec3.ZERO),"Releasing X detaches grapple and stops its imposed motion");
            Rubber.press(rubberLive,2);
        }
        if(rubberTicks==20){
            for(Zombie target:new Zombie[]{slabNormal,slabMaster}){
                var before=target.position();target.setDeltaMovement(.5,.4,0);target.travel(new net.minecraft.world.phys.Vec3(0,0,1));
                check(target.position().equals(before)&&target.getDeltaMovement().lengthSqr()==0,"Root blocks native travel and jump velocity");
                target.move(net.minecraft.world.entity.MoverType.SELF,new net.minecraft.world.phys.Vec3(.5,0,0));
                check(target.position().equals(before),"Root also blocks direct custom mob movement");
            }
        }
        if(rubberTicks==24) {
            float modified=Rubber.damage(rubberLive,rubberTarget.damageSources().mobAttack(rubberTarget),10);
            check(Math.abs(modified-2)<.01,"Held C activates sustained Bounce Guard after threshold");
            check(!Rubber.gear(rubberLive),"Held C does not activate transformation");
            var level=(ServerLevel)rubberLive.level();
            var arrow=EntityTypes.ARROW.create(level,EntitySpawnReason.EVENT);
            var shot=rubberLive.damageSources().arrow(arrow,rubberTarget);
            var ownerless=rubberLive.damageSources().arrow(arrow,null);
            check(Math.abs(Rubber.damage(rubberLive,shot,10)-2)<.001,"Guard blocks eighty percent of ordinary arrow damage without Rubber penalty");
            check(Math.abs(Rubber.damage(rubberLive,ownerless,10)-2)<.001,"Guard protects against ownerless dispenser arrows");
            rubberLive.damageCooldownTime=0;float arrowBefore=rubberLive.getHealth();
            rubberLive.hurtServer(level,ownerless,4);
            check(Math.abs((arrowBefore-rubberLive.getHealth())-.8)<.01,"Native arrow damage applies Bounce Guard reduction");
            arrow.setRemainingFireTicks(100);
            check(Math.abs(Rubber.damage(rubberLive,shot,10)-3)<.001,"Flaming arrows retain heat weakness while guard still reduces damage");
            arrow.clearFire();

            check(Math.abs(rubberLive.getBbWidth()-.9)<.01&&Math.abs(rubberLive.getBbHeight()-2.7)<.01,
                "Bounce Guard scales actual player width and height by 1.5");
            Rubber.tickPlayer(rubberLive);
            check(Math.abs(rubberLive.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.SCALE)-1.5)<.001,
                "Repeated guard ticks do not stack size modifiers");
            rubberLive.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(2);
            rubberLive.refreshDimensions();
            check(Math.abs(rubberLive.getBbHeight()-5.4)<.01,"Guard multiplies existing player scale");

            Rubber.cancelInput(rubberLive);
            check(Rubber.damage(rubberLive,rubberTarget.damageSources().mobAttack(rubberTarget),10)==10,"Cancel immediately clears guard");
            check(Math.abs(Rubber.damage(rubberLive,shot,10)-15)<.001,"Releasing guard restores ordinary Rubber arrow vulnerability");
            arrow.discard();
            check(Math.abs(rubberLive.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.SCALE)-2)<.001,
                "Guard cancel preserves unrelated base scale");
            rubberLive.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(1);
            rubberLive.refreshDimensions();
            check(Math.abs(rubberLive.getBbHeight()-1.8)<.01,"Guard release restores normal hitbox");
            Rubber.press(rubberLive,2);
        }
        if(rubberTicks==25) {
            Rubber.release(rubberLive,2);check(Rubber.gear(rubberLive),"Quick C tap enters Gear 5");
            check(Math.abs(rubberLive.getBbHeight()-1.8)<.01,"Gear 5 keeps normal size");
            rubberLive.damageCooldownTime=0;float before=rubberLive.getHealth();
            rubberLive.hurtServer((ServerLevel)rubberLive.level(),rubberLive.damageSources().generic(),4);
            check(rubberLive.getHealth()==before,"Native damage path applies Gear 5 immunity");
            rubberLive.damageCooldownTime=0;
            rubberLive.hurtServer((ServerLevel)rubberLive.level(),rubberLive.damageSources().lava(),4);
            check(rubberLive.getHealth()<before,"Native lava damage bypasses Gear 5");
            rubberLive.getFoodData().setFoodLevel(20);
        }
        if(rubberTicks==26){
            check(rubberLive.getAbilities().mayfly,"Active Gear 5 permits double-tap flight");
            rubberLive.getAbilities().flying=true;
        }
        if(rubberTicks==31||rubberTicks==37){
            rubberTarget.snapTo(-8,y,-3);rubberTarget.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            float before=rubberTarget.getHealth();
            check(Rubber.cast(rubberLive,0,0).equals("Stretch Punch!"),"Gear punch recovers after six ticks");
            check(Punches.lastLeft(rubberLive)==(rubberTicks==31),"Successive punches alternate left and right");
            check(rubberTarget.getHealth()<before,"Rapid Gear punches bypass hostile hurt cooldown");
        }
        if(rubberTicks==38)rubberLive.getFoodData().setFoodLevel(7);
        if(rubberTicks==80) {
            check(!rubberLive.getAbilities().mayfly&&!rubberLive.getAbilities().flying,"Hunger ending Gear removes active flight");
            check(!Rubber.gear(rubberLive)&&rubberLive.getFoodData().getFoodLevel()==6,"Food drain ends Gear at three icons");
            rubberLive.getFoodData().setFoodLevel(20);
            check(Rubber.cast(rubberLive,2,0).contains("recovering"),"Food cannot bypass post-Gear cooldown");
            rubberTarget.discard();FruitClaims.releaseOnDeath(rubberLive);Rubber.clear();
            Shackles.tick();check(!Shackles.rooted(slabNormal)&&Shackles.rooted(slabMaster),"Four-second root releases while mastered root remains");
            var before=slabNormal.position();slabNormal.setDeltaMovement(.4,0,0);slabNormal.travel(net.minecraft.world.phys.Vec3.ZERO);
            check(slabNormal.position().distanceToSqr(before)>0,"Native movement resumes after normal root expires");
        }
        if(rubberTicks==235){
            Shackles.tick();check(!Shackles.rooted(slabMaster),"Collection-boosted mastered root expires");
            var before=slabMaster.position();slabMaster.setDeltaMovement(.4,0,0);slabMaster.travel(net.minecraft.world.phys.Vec3.ZERO);
            check(slabMaster.position().distanceToSqr(before)>0,"Mastered target resumes movement");
            slabNormal.discard();slabMaster.discard();return true;
        }
        return false;
    }
    private void checkRubber(ServerLevel level) {
        Rubber.clear(); FruitCreepers.clear();
        var look=new net.minecraft.world.phys.Vec3(0,0,1);
        check(Rubber.dodgeMotion(look,1).z>1 && Rubber.dodgeMotion(look,2).z< -1,
            "W/S dodge forward/back relative to view");
        check(Rubber.dodgeMotion(look,4).x>1 && Rubber.dodgeMotion(look,8).x< -1,
            "A/D dodge left/right relative to view");
        check(Math.abs(Rubber.dodgeMotion(look,9).horizontalDistance()-1.2)<.001,
            "Diagonal dodge has same speed, not a diagonal boost");
        check(Rubber.dodgeMotion(look,0).z< -1,"No input defaults to backward dodge");
        Player p=player(level);
        ItemStack fake=new ItemStack(Items.CHORUS_FRUIT);
        fake.set(DataComponents.CUSTOM_NAME,Component.literal("Rubber Fruit"));
        check(!Rubber.consume(p,fake),"Renamed vanilla fruit cannot unlock Rubber");
        ItemStack fruit=Relics.fruit();check(Rubber.consume(p,fruit)&&fruit.isEmpty()&&Rubber.selected(p)&&Progress.selected(p)==null,
            "Fruit-only player unlocks Rubber without bending");
        check(CombatNetwork.selection(p)==4,"Server selection reports newly consumed fruit immediately");
        ItemStack duplicate=Relics.fruit();check(!Rubber.consume(p,duplicate)&&duplicate.getCount()==1,"Duplicate fruit is shareable");
        check(Rubber.progressTier(40,3599)==2&&Rubber.progressTier(39,3600)==2&&Rubber.progressTier(40,3600)==3,
            "Gear 5 requires 40 uses AND a full active hour");
        check(Rubber.cast(p,1,0).contains("locked")&&Rubber.cast(p,2,0).contains("locked"),"Fruit mastery gates dodge and Gear 5");
        Rubber.grant(p,2);check(Rubber.seconds(p)==300&&Rubber.tier(p)==2,"Tier 2 grants five-minute progression only");
        check(Rubber.cast(p,1,0).contains("dodge")&&p.getDeltaMovement().lengthSqr()>0,"Dodge moves player");
        check(Rubber.cast(p,1,0).contains("cooling"),"Dodges share a cooldown");
        Rubber.grant(p,3);p.getFoodData().setFoodLevel(6);
        check(Rubber.cast(p,2,0).contains("Eat"),"Gear needs food above three icons");
        p.getFoodData().setFoodLevel(20);
        check(Rubber.cast(p,2,8).isEmpty()&&!Rubber.gear(p),"Holding C never triggers Gear 5 on release");
        check(Rubber.cast(p,2,0).contains("Gear 5!")&&Rubber.gear(p),"Tier 3 can activate Gear 5");
        check(p.getAbilities().mayfly&&!p.getAbilities().invulnerable&&!p.getAbilities().instabuild,"Gear grants flight without Creative privileges");
        check(Rubber.MAX_GEAR_TICKS==12000&&Rubber.GEAR_COOLDOWN==2400,"Ten-minute cap and two-minute recovery");
        check(Rubber.damage(p,p.damageSources().fall(),10)==0,"Gear 5 prevents fall damage");
        check(Rubber.damage(p,p.damageSources().generic(),10)==0,"Gear 5 prevents ordinary damage");
        check(Rubber.damage(p,p.damageSources().lava(),10)==5,"Lava bypasses Gear 5 at reduced damage");
        check(Rubber.damage(p,p.damageSources().fellOutOfWorld(),10)==10,"Void bypasses Gear 5 protection");
        Player attacker=player(level);attacker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,new ItemStack(Items.DIAMOND_SWORD));
        check(!Rubber.sharp(attacker.damageSources().playerAttack(attacker)),"Unenchanted diamond weapon cannot pierce Gear 5");
        attacker.getMainHandItem().enchant(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
            .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS),1);
        check(Rubber.sharp(attacker.damageSources().playerAttack(attacker))&&Rubber.damage(p,attacker.damageSources().playerAttack(attacker),10)==5,
            "Sharpness diamond melee weapon bypasses Gear 5");
        Rubber.fireBending(true);
        check(Rubber.damage(p,attacker.damageSources().playerAttack(attacker),10)==5,"Fire bending direct strike bypasses Gear 5");
        Rubber.fireBending(false);
        Rubber.forget(p);check(!Rubber.gear(p)&&Rubber.cast(p,2,0).contains("recovering"),"Logout ends Gear and preserves recovery");
        check(!p.getAbilities().mayfly&&!p.getAbilities().flying,"Logout removes Gear-granted flight");
        check(Rubber.damage(p,p.damageSources().lava(),10)==15,"Normal Rubber remains vulnerable to heat");
        Progress.consume(p,Relics.heart(Element.EARTH));check(!Rubber.selected(p)&&Rubber.unlocked(p),"Element selection preserves fruit unlock");
        check(CombatNetwork.selection(p)==Element.EARTH.ordinal(),"Server selection reports element switch after fruit");
        Player restored=player(level,p.getUUID());for(String tag:p.entityTags())restored.addTag(tag);
        check(Rubber.unlocked(restored)&&Rubber.tier(restored)==3,"Rubber mastery survives persistent-tag restoration");
        Player challenger=player(level);ItemStack spare=Relics.fruit();
        check(!FruitClaims.available()&&FruitClaims.owns(p)&&!Rubber.consume(challenger,spare)&&spare.getCount()==1,
            "A second player cannot consume the same fruit while owner lives");
        FruitClaims.load(level.getServer());
        check(FruitClaims.owns(p)&&!FruitClaims.available(),"Fruit claim survives world-file reload, including offline owner");
        Creeperborn.config().naturalCreepers=true;Creeperborn.config().fruitChance=1;
        Creeper blocked=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);FruitCreepers.track(blocked);
        check(!blocked.entityTags().contains("cb_fruitborn_rubber")&&FruitCreepers.fruit(blocked),"Claimed Rubber is suppressed while another unclaimed fruit may spawn");
        FruitCreepers.unload(blocked);
        Mastery.grant(p,Element.EARTH,3);Progress.select(p,Element.EARTH);
        p.damageCooldownTime=0;p.hurtServer(level,p.damageSources().genericKill(),1000);
        check(!p.isAlive(),"Native player death triggered");
        check(FruitClaims.available()&&!Rubber.unlocked(p)&&Rubber.uses(p)==0&&Rubber.seconds(p)==0,
            "Owner death releases fruit and clears fruit mastery");
        check(Progress.unlocked(p,Element.EARTH)&&Mastery.tier(p,Element.EARTH)==3&&Progress.selected(p)==Element.EARTH,
            "Death preserves elemental unlock, mastery and selection");
        check(Rubber.consume(challenger,spare)&&Rubber.tier(challenger)==1&&spare.isEmpty(),
            "New owner can eat after death and starts at tier one");
        FruitClaims.releaseOnDeath(challenger);
        Creeperborn.config().fruitChance=1;Creeperborn.config().naturalCreepers=true;
        Creeper first=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);first.snapTo(-8,y,-8);FruitCreepers.track(first);
        check(FruitCreepers.fruit(first),"Configured fruit conversion");
        Creeper second=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);second.snapTo(-6,y,-8);FruitCreepers.track(second);
        check(!FruitCreepers.fruit(second),"Nearby Fruitborn suppresses clusters");
        FruitCreepers.unload(first);FruitCreepers.track(second);check(!FruitCreepers.fruit(second),"Unloading does not reroll checked creepers");
        Creeper night=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);night.addTag("ns_creeper");FruitCreepers.track(night);
        check(!FruitCreepers.fruit(night),"Night Splitters creepers excluded from fruit conversion");
        Creeperborn.config().fruitChance=.002;Creeperborn.config().naturalCreepers=false;Rubber.clear();FruitCreepers.clear();
    }
    private void checkSpawnBudget(ServerLevel level) {
        var ledger=new SpawnBudget.Ledger();
        for(int i=0;i<4;i++)check(ledger.take("overworld",0,0,"a",false,10,12000,128,4,8),"Area allows elemental discovery "+i);
        check(!ledger.take("overworld",1,1,"b",false,10,12000,128,4,8),"Extra players and nearby chunk borders do not multiply farm allowance");
        check(ledger.take("overworld",0,0,"a",true,10,12000,128,1,2),"Fruit and element budgets are independent");
        check(!ledger.take("overworld",0,0,"b",true,10,12000,128,1,2),"Fruit budget survives killing or unloading the preceding fruit creeper");
        check(ledger.take("overworld",500,0,"b",false,10,12000,128,4,8),"A sibling exploring separately retains opportunities");
        for(int i=1;i<=4;i++)check(ledger.take("overworld",i*500,500,"a",false,10,12000,128,4,8),"Exploration can use personal allowance "+i);
        check(!ledger.take("nether",9000,9000,"a",false,10,12000,128,4,8),"Moving the farm or changing dimensions cannot bypass personal allowance");
        var gson=new com.google.gson.Gson();
        var restored=new SpawnBudget.Ledger(java.util.Arrays.asList(gson.fromJson(gson.toJson(ledger.snapshot()),SpawnBudget.Entry[].class)));
        check(!restored.take("overworld",0,0,"b",false,11,12000,128,4,8),"Serialized world budget preserves caps across restart");
        check(restored.take("overworld",0,0,"a",false,12010,12000,128,4,8),"Rolling allowance recovers when its ten-minute window expires");
        var config=Creeperborn.config();double chance=config.elementalChance;int limit=config.elementSpawnsPerArea;
        config.limitSpecialSpawns=true;config.naturalCreepers=true;config.elementalChance=1;config.elementSpawnsPerArea=1;
        Creeper first=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);first.snapTo(30000,y,30000);Creeperborn.CREEPERS.track(first);
        Creeper second=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);second.snapTo(30001,y,30000);Creeperborn.CREEPERS.track(second);
        check(ElementalCreepers.element(first)!=null&&ElementalCreepers.element(second)==null,"Successful conversion budget leaves excess creepers ordinary");
        config.elementSpawnsPerArea=100;Creeperborn.CREEPERS.track(second);
        check(ElementalCreepers.element(second)==null,"A denied creeper never rerolls when allowance or settings change");
        check(ElementalCreepers.element(first)!=null,"Previously marked special creepers retain identity after area cap");
        config.elementalChance=chance;config.elementSpawnsPerArea=limit;config.limitSpecialSpawns=false;config.naturalCreepers=false;
        Creeperborn.CREEPERS.unload(first);first.discard();second.discard();
    }
    private void checkHarmony(ServerLevel level) {
        Creeperborn.ABILITIES.clear();
        Player basic = player(level), master = player(level);
        for (Element e : Element.values()) { Mastery.grant(basic,e,3); Mastery.grant(master,e,3); }
        Mastery.grant(basic,Element.AIR,2);
        check(!Mastery.harmony(basic) && Mastery.harmony(master), "Harmony requires tier three in all four elements");
        check(Mastery.multiplier(basic) == 1 && Mastery.multiplier(master) == 1.15, "Harmony is a single fifteen-percent bonus");
        basic.addItem(new ItemStack(Items.WATER_BUCKET)); master.addItem(new ItemStack(Items.WATER_BUCKET));
        Zombie normalTarget = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        Zombie boostedTarget = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        for (Zombie target : new Zombie[]{normalTarget,boostedTarget}) {
            target.snapTo(.5,y,3.5); target.setNoAi(true);
            target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
            level.addFreshEntity(target);
        }
        Abilities.strike(level,basic,normalTarget,Element.EARTH,8,.35);
        Abilities.strike(level,master,boostedTarget,Element.EARTH,8,.35);
        check(Math.abs(normalTarget.getHealth()-12) < .001 && Math.abs(boostedTarget.getHealth()-10.8) < .001,
            "Harmony increases actual ability damage by fifteen percent");
        check(normalTarget.getDeltaMovement().equals(boostedTarget.getDeltaMovement()), "Harmony leaves strike knockback unchanged");
        normalTarget.discard(); boostedTarget.discard();
        for (Player caster : new Player[]{basic,master}) {
            Progress.select(caster,Element.WATER); Creeperborn.ABILITIES.move(caster,2);
            caster.setHealth(10); Creeperborn.ABILITIES.cast(caster);
        }
        check(Math.abs(basic.getHealth()-15.2) < .001 && Math.abs(master.getHealth()-15.98) < .001,
            "Collection and Harmony stack on real Mending Flow healing");
        for (Player caster : new Player[]{basic,master}) {
            Creeperborn.ABILITIES.move(caster,1); Creeperborn.ABILITIES.cast(caster);
        }
        check(basic.getEffect(MobEffects.RESISTANCE).getDuration() == 104
            && master.getEffect(MobEffects.RESISTANCE).getDuration() == 120, "Tidal Guard duration gets fifteen percent");
        check(Abilities.elementRadius(basic,Element.WATER,5)==10&&Abilities.elementRadius(master,Element.WATER,5)==12.5,"Mastered tidal diameter is twenty blocks, Harmony twenty-five");
        check(Abilities.elementRadius(basic,Element.FIRE,4)==10&&Abilities.elementRadius(master,Element.FIRE,4)==12.5,"Mastered flame ring shares the expanded damage radius");
        for (Player caster : new Player[]{basic,master}) {
            Progress.select(caster,Element.EARTH); Creeperborn.ABILITIES.move(caster,1); Creeperborn.ABILITIES.cast(caster);
        }
        check(Creeperborn.ABILITIES.rocks.guardTicks(basic) == 130 && Creeperborn.ABILITIES.rocks.guardTicks(master) == 208,
            "Collection strength extends normal and Harmony guards");
        for (Player caster : new Player[]{basic,master}) {
            Progress.select(caster,Element.FIRE); Creeperborn.ABILITIES.move(caster,2); Creeperborn.ABILITIES.cast(caster);
            int expected = (int)Math.round(160 * EnvironmentPower.strength(caster,Element.FIRE) * Mastery.elementalBonus(caster));
            check(caster.getEffect(MobEffects.FIRE_RESISTANCE).getDuration() == expected,
                "Harmony multiplies environmental strength rather than removing weaknesses");
            Progress.select(caster,Element.AIR); Creeperborn.ABILITIES.move(caster,1); Creeperborn.ABILITIES.cast(caster);
            check(Creeperborn.ABILITIES.cast(caster).equals("Air Step!"), "Harmony keeps Air Step unlimited");
        }
        check(Math.abs(master.getDeltaMovement().length()/basic.getDeltaMovement().length()-1.15)<.001, "Harmony also boosts Air Step movement");
        for (boolean boosted : new boolean[]{false,true}) {
            Player fireShield = player(level);
            for (Element e : Element.values()) Mastery.grant(fireShield,e,3);
            if (!boosted) Mastery.grant(fireShield,Element.AIR,2);
            Progress.select(fireShield,Element.FIRE); Creeperborn.ABILITIES.move(fireShield,2); Creeperborn.ABILITIES.cast(fireShield);
            int expectedResistance = (int)Math.round(160 * EnvironmentPower.strength(fireShield,Element.FIRE) * Mastery.elementalBonus(fireShield));
            check(fireShield.getEffect(MobEffects.RESISTANCE).getDuration() == expectedResistance,
                "Heat Shield physical protection receives the same Harmony duration bonus");
        }
        Mastery.grant(master,Element.AIR,2);
        check(!Mastery.harmony(master) && Mastery.multiplier(master) == 1, "Dropping a mastery tier removes Harmony immediately");
        Creeperborn.ABILITIES.clear();
    }
    private static int count(Player p, String kind) {
        int count = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack item = p.getInventory().getItem(i); if (Relics.kind(item).equals(kind)) count += item.getCount();
        }
        return count;
    }
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}





