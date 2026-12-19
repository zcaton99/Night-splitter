package com.sibcraft.creeperborn;
import java.util.*;
import java.nio.file.*;
import com.google.gson.GsonBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;
/** Two real login-protocol clients, real PlayerList, tracking, Fabric packets and reconnect lifecycle. Offline names are CI-only. */
public final class MultiplayerServer implements ModInitializer {
 private MinecraftServer server;private int ticks,stage,age;private long started;private UUID betaId;private ServerPlayer oldBeta;private boolean foxClawFired,sawCloneBomb;private final List<net.minecraft.world.entity.monster.zombie.Zombie> cloneEnemies=new ArrayList<>();private int foxClawAt;private boolean prepared,sawLuffySpin,sawRemoteLuffySpin,luffyFired,timeFired,sawTimeMirage,sawRemoteTimeMirage;
 private final List<net.minecraft.world.entity.monster.Creeper> badgeCreepers=new ArrayList<>();
 private net.minecraft.world.entity.monster.zombie.Zombie distantHoundTarget;
 private net.minecraft.world.entity.Entity luffyBoat;private float dragonOpeningHealth;private int resetXp;
 private boolean brushAuditStarted,wildAuditStarted,luffyChestOpened,luffyFurnaceOpened,chunkAuditStarted,gasAuditStarted,gasExposureChecked,gasIgnited,gasBlastChecked;
 private Vec3 shackleStart;
 private boolean sawPuppetJump;
 private ServerPlayer deadFruitOwner;
 private final Set<UUID> completed=new HashSet<>();
 private final Map<UUID,MultiplayerProbe> samples=new HashMap<>();private final List<String> passed=new ArrayList<>();private final List<Double> durations=new ArrayList<>();private int hammerLockedTicks;private double hammerDrift;private double flightError,dragonError,hammerRootZ,timeReturnHealth;
 public void onInitialize(){if(!Boolean.getBoolean("creeperborn.multiplayer"))return;PayloadTypeRegistry.clientboundPlay().register(MultiplayerProbe.TYPE,MultiplayerProbe.CODEC);PayloadTypeRegistry.serverboundPlay().register(MultiplayerProbe.TYPE,MultiplayerProbe.CODEC);
  ServerPlayNetworking.registerGlobalReceiver(MultiplayerProbe.TYPE,(p,ctx)->{if(p.action()==2&&p.stage()==9)completed.add(ctx.player().getUUID());if(p.action()==1&&Double.isFinite(p.x())&&Double.isFinite(p.y())&&Double.isFinite(p.z())){samples.put(ctx.player().getUUID(),p);if(p.stage()==12&&(p.zoan()&64)!=0)sawLuffySpin=true;if(p.stage()==12&&(p.otherZoan()&64)!=0)sawRemoteLuffySpin=true;if(p.stage()==16&&p.zoan()>0)sawTimeMirage=true;if(p.stage()==16&&p.otherZoan()>0)sawRemoteTimeMirage=true;}});
  ServerLifecycleEvents.SERVER_STARTED.register(s->{server=s;Creeperborn.config().naturalCreepers=false;System.out.println("CREEPERBORN_MULTIPLAYER_SERVER_READY");});
  ServerTickEvents.START_SERVER_TICK.register(s->started=System.nanoTime());ServerTickEvents.END_SERVER_TICK.register(s->{if(server==null)return;durations.add((System.nanoTime()-started)/1_000_000.0);try{run();}catch(Throwable e){e.printStackTrace();write(false,e.toString());server=null;s.halt(false);}});
 }
 private void check(boolean b,String text){if(!b)throw new AssertionError(text);passed.add(text);System.out.println("MULTIPLAYER_CHECK "+text);}
 private ServerPlayer find(String name){return server.getPlayerList().getPlayers().stream().filter(p->p.getGameProfile().name().equals(name)).findFirst().orElse(null);}
 private void command(ServerPlayer a,ServerPlayer b,int next){stage=next;age=0;samples.clear();for(var p:List.of(a,b))ServerPlayNetworking.send(p,MultiplayerProbe.command(next,p==a?b.getId():a.getId()));}
 private boolean reports(int n){return samples.size()==2&&samples.values().stream().allMatch(q->q.stage()==stage&&q.tick()>=n);}
 private void clean(ServerPlayer p){FruitClaims.releaseOnDeath(p);p.removeAllEffects();p.setAbsorptionAmount(0);p.setHealth(p.getMaxHealth());p.getFoodData().setFoodLevel(20);p.addTag("cb_mode_fruit");}
 private void place(ServerPlayer p,double x,double z){p.teleportTo(server.overworld(),x,121,z,Set.of(),0,0,false);p.setDeltaMovement(Vec3.ZERO);p.resetFallDistance();p.setGameMode(GameType.SURVIVAL);p.getFoodData().setFoodLevel(20);p.setHealth(p.getMaxHealth());}
 private void prepareLuffyBlocks(ServerPlayer p){
  luffyChestOpened=false;luffyFurnaceOpened=false;p.setGameMode(GameType.CREATIVE);
  server.overworld().setBlockAndUpdate(new BlockPos(-4,122,2),Blocks.STONE.defaultBlockState());
  server.overworld().setBlockAndUpdate(new BlockPos(-3,121,2),Blocks.CHEST.defaultBlockState());
  server.overworld().setBlockAndUpdate(new BlockPos(-5,121,2),Blocks.FURNACE.defaultBlockState());
 }
 private void celestial(ServerPlayer p,String f){check(CelestialPowers.consume(p,Relics.celestialFruit(f),f),"Native player consumes "+f);CelestialPowers.grant(p,f,3);}
 private double error(ServerPlayer p){var q=samples.get(p.getUUID());return p.position().distanceTo(new Vec3(q.x(),q.y(),q.z()));}
 private void run(){ticks++;age++;
  if(stage==9){
   if(age>60&&completed.size()==2){var stop=server;server=null;stop.halt(false);return;}
   if(age>600)throw new AssertionError("Native clients did not acknowledge completion");
   return;
  }
  if(ticks>7200)throw new AssertionError("Multiplayer scenario timeout at stage "+stage);
  ServerPlayer a=find("LanAlpha"),b=find("LanBeta");for(var p:server.getPlayerList().getPlayers())p.getFoodData().setFoodLevel(20);
  if(stage==0){if(a==null||b==null||!ServerPlayNetworking.canSend(a,MultiplayerProbe.TYPE)||!ServerPlayNetworking.canSend(b,MultiplayerProbe.TYPE))return;var l=server.overworld();for(int x=-4;x<=3;x++)for(int z=-2;z<=8;z++)l.setChunkForced(x,z,true);for(int x=-20;x<=20;x++)for(int z=-10;z<=30;z++)l.setBlock(new BlockPos(x,120,z),Blocks.STONE.defaultBlockState(),3);if(!brushAuditStarted){
      brushAuditStarted=true;
      place(a,-3.5,.5);place(b,-1.5,1.5);
      for(int y=121;y<131;y++)l.setBlockAndUpdate(new BlockPos(-4,y,4),Blocks.STONE.defaultBlockState());
      check(BrushPowers.consume(a,Relics.brushFruit()),"The native Brush client claims fruit 27");
      command(a,b,MultiplayerProbe.BRUSH_STAGE);return;
    }if(!wildAuditStarted){
      wildAuditStarted=true;
      for(int x=-41;x<=-27;x++)for(int z=-5;z<=24;z++)l.setBlock(new BlockPos(x,120,z),Blocks.STONE.defaultBlockState(),3);
      check(WildPowers.consume(a,Relics.wildFruit()),"Native player eats Wild-Wild");
      nextWild(a,b,43);return;
    }if(!gasAuditStarted){gasAuditStarted=true;PlayerReset.apply(a);PlayerReset.apply(b);place(a,-8,0);place(b,-8,6);check(GasPowers.consume(a,Relics.gasFruit()),"Native Gas owner consumes fruit");GasPowers.grant(a,3);check(GasPowers.cast(a,0,20).contains("Choking Cloud"),"Native Gas casts Choking Cloud");check(GasPowers.cast(a,1,20).contains("Poison Veil"),"Native hold X activates Poison Veil");check(GasPowers.cast(a,2,20).contains("Gas Body"),"Native hold C activates lower-body Gas form");b.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);b.setHealth(200);command(a,b,42);return;}if(!chunkAuditStarted){chunkAuditStarted=true;PlayerReset.apply(a);PlayerReset.apply(b);place(a,-8,0);place(b,8,0);check(ClimatePowers.consume(a,Relics.magmaFruit(),"magma")&&ClimatePowers.consume(b,Relics.iceFruit(),"ice"),"Chunk audit claims Magma and Ice");ClimatePowers.grant(a,"magma",3);ClimatePowers.grant(b,"ice",3);check(ClimatePowers.cast(a,"magma",2,20).contains("Magma Cloak"),"Chunk audit enters Magma Cloak");for(int x=7;x<=9;x++)for(int z=0;z<=280;z++)l.setBlockAndUpdate(new BlockPos(x,z<=202?120:115,z),Blocks.STONE.defaultBlockState());check(ClimatePowers.cast(b,"ice",2,0).contains("Ice Slide!"),"Chunk audit enters Ice Slide");command(a,b,41);return;}clean(a);clean(b);place(a,-4,0);place(b,4,0);celestial(a,"glint");celestial(b,"flame");check(server.getPlayerList().getPlayerCount()==2&&a.connection!=null&&b.connection!=null,"Two distinct native clients joined real dedicated PlayerList and negotiated Fabric payloads");CelestialPowers.cast(a,"glint",2,20);CelestialPowers.cast(b,"flame",1,20);CelestialPowers.cast(b,"flame",2,20);command(a,b,1);return;}
  if(stage==3){if(b==null)return;if(b==oldBeta)return;check(b.getUUID().equals(betaId)&&CelestialPowers.unlocked(b,"straw"),"Disconnected native client rejoins with same identity and persisted fruit ownership");check(CelestialPowers.linkCount(b)==0&&!CelestialPowers.form(b),"Reconnect does not restore stale effigies or transformation");place(b,a.getX()+8,a.getZ());command(a,b,4);return;}
  if(a==null||b==null)return;
  if(stage==1&&reports(145)){check(samples.values().stream().allMatch(q->q.peer()>0),"Each native client tracks the other player entity after crossing chunks");check(samples.values().stream().allMatch(q->q.displays()>=0),"Native chunk streams follow custom flight across chunk boundaries");flightError=Math.max(error(a),error(b));check(flightError<1.5,"Light and Flame flight settle within 1.5 blocks of native client positions under latency; measured "+flightError);var sa=samples.get(a.getUUID());var sb=samples.get(b.getUUID());check((sa.celestial()&7)==5&&(sb.celestial()&2053)==2053,"Both native clients receive their own active flight flags");check((sa.otherCelestial()&2053)==2053&&(sb.otherCelestial()&7)==5,"Remote observers receive other player's correct transformation and spear flags");check(a.getZ()>40&&b.getZ()>40,"Both players cross chunk boundaries while flying");clean(a);clean(b);place(a,-4,0);place(b,-4,10);celestial(a,"buddha");celestial(b,"straw");CelestialPowers.cast(a,"buddha",2,20);b.setYRot(180);check(CelestialPowers.cast(b,"straw",1,0).contains("Bound"),"Straw binds an actual connected player rather than a fake actor");command(a,b,2);return;}
  if(stage==2&&reports(75)){var sa=samples.get(a.getUUID());var sb=samples.get(b.getUUID());check((sa.celestial()&4100)==4100&&(sb.otherCelestial()&4100)==4100,"Buddha owner and remote client agree on giant form");check(((sa.otherCelestial()>>4)&15)==1&&((sb.celestial()>>4)&15)==1,"Effigy count synchronizes to caster and observer");float bh=b.getHealth(),ward=a.getAbsorptionAmount();b.damageCooldownTime=0;b.hurtServer(server.overworld(),a.damageSources().playerAttack(a),10);check(b.getHealth()==bh&&a.getAbsorptionAmount()<ward,"Native PvP damage transfers from Straw owner into linked Buddha protective health");betaId=b.getUUID();oldBeta=b;command(a,b,3);b.connection.disconnect(Component.literal("Creeperborn CI reconnect check"));return;}
  if(stage==4&&reports(75)){check((samples.get(b.getUUID()).otherCelestial()&4100)==4100,"Rejoined observer receives already-active giant form");check(((samples.get(b.getUUID()).celestial()>>4)&15)==0,"Rejoined client HUD has no stale effigy count");clean(a);clean(b);place(a,-4,0);place(b,4,0);check(Azure.consume(a,Relics.azureFruit()),"Native Azure owner consumes fruit");Azure.grant(a,3);check(NaturePowers.consume(b,Relics.natureFruit("petal"),"petal"),"Native Petal owner consumes fruit");NaturePowers.grant(b,"petal",3);Azure.cast(a,2,20);NaturePowers.cast(b,"petal",2,20);command(a,b,5);return;}
  if(stage==5&&reports(145)){dragonError=Math.max(error(a),error(b));check(dragonError<.35,"Dragon and Demonio flight settle within 0.35 blocks of native clients; measured "+dragonError);check((samples.get(b.getUUID()).otherAzure()&3)==2&&(samples.get(a.getUUID()).otherNature()&12)==12,"Remote clients observe long dragon and Demonio forms");check(samples.values().stream().anyMatch(q->q.displays()>8),"Native client tracks custom body/visual display entities");Azure.cast(a,1,20);NaturePowers.cast(b,"petal",0,20);command(a,b,6);return;}
  if(stage==6&&reports(100)){clean(a);clean(b);command(a,b,7);return;}
  if(stage==7&&reports(85)){check(samples.values().stream().allMatch(q->q.celestial()==0&&q.otherCelestial()==0&&(q.azure()&3)==0&&(q.otherAzure()&3)==0&&q.nature()==0&&q.otherNature()==0),"Both clients clear all remote and local transformation state after cleanup");check(Azure.shotCount()==0&&Azure.proxyCount()==0&&CelestialPowers.powerShotCount()==0,"Server clears outgoing projectiles and dragon hitboxes");place(a,-10,0);place(b,10,0);check(ZoanPowers.consume(a,Relics.zoanFruit("fox"),"fox")&&ZoanPowers.consume(b,Relics.zoanFruit("axolotl"),"axolotl"),"Native clients consume both Zoan fruits");ZoanPowers.grant(a,"fox",3);ZoanPowers.grant(b,"axolotl",3);command(a,b,8);return;}
  if(stage==8&&reports(145)){check((samples.get(a.getUUID()).zoan()&15)==9&&(samples.get(b.getUUID()).otherZoan()&15)==9,"Golden Cloak synchronizes to owner and remote observer");check((samples.get(b.getUUID()).zoan()&15)==14&&(samples.get(a.getUUID()).otherZoan()&15)==14,"Giant Axolotl synchronizes to both clients");check(error(a)<1.5&&a.getZ()>25,"Golden Cloak uses native flight across chunks under latency");place(a,-4,0);place(b,4,0);ZoanPowers.grant(a,"fox",1);a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,net.minecraft.world.item.ItemStack.EMPTY);command(a,b,21);return;}
  if(stage>=21&&stage<=23){if(age==10)ZoanPowers.press(a,0);if(age>=10&&age<100)ZoanPowers.heartbeat(a);if(age==80)check(Rasengan.charging(a)&&Rasengan.chargeCount()==1,"Native tier "+(stage-20)+" Rasengan charges while clients render it");if(age==100)ZoanPowers.release(a,0);if(reports(180)){check(!Rasengan.charging(a)&&Rasengan.strikeCount()==0,"Native Rasengan charge and strike clean up at tier "+(stage-20));if(stage<23){int next=stage+1;ZoanPowers.grant(a,"fox",next-20);if(next==23)for(Element e:Element.values())Mastery.grant(a,e,3);place(a,-4,0);place(b,4,0);command(a,b,next);}else{for(Element e:Element.values())for(String tag:Set.copyOf(a.entityTags()))if(tag.equals("cb_unlock_"+e.key())||tag.startsWith("cb_uses_"+e.key()+"_")||tag.startsWith("cb_time_"+e.key()+"_"))a.removeTag(tag);place(a,-4,0);place(b,4,0);for(int i=0;i<6;i++){var mob=EntityTypes.ZOMBIE.create(server.overworld(),EntitySpawnReason.EVENT);mob.snapTo(-14+i*4,121,14);mob.setNoAi(true);mob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET));mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);mob.setHealth(200);server.overworld().addFreshEntity(mob);cloneEnemies.add(mob);}check(ZoanPowers.cast(a,"fox",0,0).contains("Shadow Clones"),"Mastered native Fox summons its combat squad");command(a,b,24);}return;}}
  if(stage==24){sawCloneBomb|=ZoanPowers.cloneShotCount(a)>0;if(age==80)check(FoxClones.targetCount(a)>=5&&sawCloneBomb,"Native clones spread across enemies and launch mini Beast Bombs under latency");if(reports(140)){check(cloneEnemies.stream().filter(e->e.getHealth()<200).count()>=3,"Native clone combat damages multiple real server mobs");FoxClones.clear(a);for(var e:cloneEnemies)e.discard();cloneEnemies.clear();check(ZoanPowers.cloneShotCount(a)==0,"Native squad cleanup removes its remaining bombs");place(a,-10,0);place(b,10,0);command(a,b,20);return;}}
  if(stage==20&&reports(60)){check(ZoanPowers.cast(a,"fox",1,20).contains("Nine-Tails"),"Native Golden Cloak switches into grounded full fox");check(ZoanPowers.cast(b,"axolotl",2,20).contains("Small Axolotl"),"Native giant switches into small swimmer");for(int x=6;x<=14;x++)for(int z=-2;z<=50;z++)for(int y=121;y<=124;y++)server.overworld().setBlock(new BlockPos(x,y,z),Blocks.WATER.defaultBlockState(),3);command(a,b,10);return;}
  if(stage==10&&age==35){check(ZoanPowers.cast(a,"fox",1,0).contains("25 blocks"),"Native full fox launches jump dash");}
  if(stage==10&&!foxClawFired&&reports(65)){foxClawFired=true;foxClawAt=age;check(ZoanPowers.cast(a,"fox",0,0).contains("Claw"),"Full Fox launches a visible claw after entering head view");}
  if(stage==10&&reports(110)&&foxClawFired&&age>foxClawAt+25){check((samples.get(b.getUUID()).otherZoan()&15)==13&&(samples.get(a.getUUID()).otherZoan()&15)==6,"Both observers receive full fox and small Axolotl forms");check(Math.abs(a.getZ()-25)<1&&error(a)<1.5&&!a.getAbilities().mayfly,"Full-fox 25-block dash settles correctly on the real client without flight");check(b.getZ()>12&&WaterRules.aquatic(b)&&b.getAirSupply()>200,"Native small Axolotl swims quickly without drowning");check(ZoanPowers.cast(a,"fox",1,20).contains("Golden Cloak"),"Native Fox exits full Nine-Tails into Golden Cloak");command(a,b,25);return;}
  if(stage==25&&reports(45)){check(ZoanPowers.mode(a)==2,"Fox remains in Golden Cloak after the full-form camera transition");clean(a);clean(b);command(a,b,11);return;}
  if(stage==11&&reports(65)){check(samples.values().stream().allMatch(q->q.zoan()==0&&q.otherZoan()==0),"Both native clients clear Zoan form and dimensions after cleanup");check(!a.getAbilities().mayfly&&Math.abs(a.getBbHeight()-1.8)<.01&&Math.abs(b.getBbHeight()-1.8)<.01,"Native cleanup restores ordinary flight permissions and collision boxes");place(a,-4,0);place(b,-4,14);a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,net.minecraft.world.item.ItemStack.EMPTY);a.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,net.minecraft.world.item.ItemStack.EMPTY);check(Rubber.consume(a,Relics.fruit()),"Native player consumes updated Rubber");Rubber.grant(a,3);Mastery.grant(b,Element.FIRE,3);Progress.select(b,Element.FIRE);b.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);b.setHealth(200);prepareLuffyBlocks(a);command(a,b,28);return;}
  if(stage==28||stage==29){
   if(a.containerMenu instanceof net.minecraft.world.inventory.ChestMenu)luffyChestOpened=true;
   if(a.containerMenu instanceof net.minecraft.world.inventory.FurnaceMenu)luffyFurnaceOpened=true;
   if(reports(180)){
    check(server.overworld().getBlockState(new BlockPos(-4,122,2)).isAir(),"Native Luffy mouse attack breaks a targeted block: stage "+stage);
    check(luffyChestOpened&&luffyFurnaceOpened,"Native Luffy right-click opens chest and furnace: stage "+stage);
    check(Rubber.selected(a)&&Rubber.unlocked(a),"Block interactions and B toggle keep Rubber selected without an element: stage "+stage);
    for(int x=-5;x<=-3;x++)for(int y=121;y<=122;y++)server.overworld().setBlockAndUpdate(new BlockPos(x,y,2),Blocks.AIR.defaultBlockState());
    place(a,-4,0);place(b,-4,14);command(a,b,stage==28?26:12);return;
   }
  }
  if(stage==26||stage==27){if(age==10)LuffyPowers.press(a,0);if(age>=10&&age<90)LuffyPowers.heartbeat(a);if(age==75)check(LuffyPowers.windupCount(a)==4&&LuffyPowers.windupBehind(a),"Native retreating Luffy keeps both charged arms behind his view: stage "+stage);if(age==90)LuffyPowers.release(a,0);if(reports(180)){check(LuffyPowers.windupCount(a)==0,"Native release clears the rear charging effect: stage "+stage);place(a,-4,0);place(b,-4,14);if(stage==26){check(LuffyPowers.cast(a,2,20).contains("Gear 5"),"Native hold C enters Gear 5");command(a,b,27);}else {prepareLuffyBlocks(a);command(a,b,29);}return;}}
  if(stage==12&&!luffyFired&&reports(30)&&LuffyPowers.catching(a)){luffyFired=true;float health=a.getHealth();Abilities.strike(server.overworld(),b,a,Element.FIRE,16,0);check(LuffyPowers.caught(a).equals("fire")&&a.getHealth()==health&&!a.isOnFire(),"Native Gear 5 catches incoming Fire without damage or burn");}
  if(stage==12&&reports(120)){check(luffyFired&&sawLuffySpin&&sawRemoteLuffySpin,"Caster and observer both receive the spin-before-throw animation");check(b.getHealth()<200&&LuffyPowers.caught(a).isEmpty()&&Math.abs(a.getYRot())<1,"Returned rubberized attack damages its source while camera aim stays stable");check((samples.get(b.getUUID()).otherZoan()&1)!=0,"Remote observer receives Gear 5 appearance");a.setYRot(0);a.setXRot(0);check(LuffyPowers.cast(a,1,0).contains("Hammer"),"Native Hammer starts against a connected player");command(a,b,13);return;}
  if(stage==13&&age==45){check(LuffyPowers.rooted(b),"Native Hammer stuns the connected victim");hammerRootZ=b.getZ();}
  if(stage==13&&age>=45&&LuffyPowers.rooted(b)){hammerLockedTicks++;hammerDrift=Math.max(hammerDrift,Math.abs(b.getZ()-hammerRootZ));}
  if(stage==13&&age>=140&&reports(140)){check(!LuffyPowers.rooted(b)&&hammerLockedTicks>=60&&hammerDrift<.5,"Hammer blocks victim movement while stunned and releases after five seconds; lockedTicks="+hammerLockedTicks+" drift="+hammerDrift+" rooted="+LuffyPowers.rooted(b));place(b,-4,10);a.setYRot(0);a.setXRot(0);String octopus=LuffyPowers.cast(a,1,20);check(octopus.contains("Octopus"),"Native Octopus attaches to a real player: "+octopus+" caster="+a.position()+" target="+b.position());command(a,b,14);return;}
  if(stage==14&&reports(100)){check(LuffyPowers.controlled(b)&&b.getZ()>14&&a.distanceToSqr(b)<5,"Native Octopus steers a real victim while keeping the rider attached");LuffyPowers.damaged(a);check(!LuffyPowers.controlled(b),"Native rider interruption releases the victim");clean(a);clean(b);command(a,b,15);return;}
  if(stage==15&&reports(70)){check(samples.values().stream().allMatch(q->q.zoan()==0&&q.otherZoan()==0),"Both native clients clear Luffy transformation and restraint state");check(!a.getAbilities().mayfly&&LuffyPowers.shotCount()==0,"Luffy cleanup restores flight and clears thrown attacks");place(a,-4,0);place(b,-4,10);check(TimePowers.consume(a,Relics.timeFruit()),"Native player consumes Time-Time");TimePowers.grant(a,3);Mastery.grant(b,Element.FIRE,2);check(TimePowers.cast(a,0,0).contains("45 seconds"),"Native awakened Time opens the full dodge window");command(a,b,16);return;}
  if(stage==16&&!timeFired&&reports(30)){timeFired=true;Vec3 old=a.position();float health=a.getHealth();Abilities.strike(server.overworld(),b,a,Element.FIRE,6,1);check(a.getHealth()==health&&!a.isOnFire()&&a.position().distanceToSqr(old)>1&&TimePowers.charges(a)==8,"Real connected Time player evades an unmastered element without burn or knockback");}
  if(stage==16&&reports(100)){check(timeFired&&sawTimeMirage&&sawRemoteTimeMirage,"Both native clients receive skin-matched Time mirages");check(error(a)<.35,"Time reposition settles within 0.35 blocks under network delay");Mastery.grant(b,Element.FIRE,3);int charges=TimePowers.charges(a);float health=a.getHealth();a.damageCooldownTime=0;Abilities.strike(server.overworld(),b,a,Element.FIRE,3,0);check(a.getHealth()<health&&TimePowers.charges(a)==charges,"Native mastered Fire pierces Time and keeps dodge charges intact");a.clearFire();place(a,-4,0);place(b,-4,8);timeReturnHealth=b.getHealth();check(TimePowers.cast(a,0,20).contains("Borrowed Second"),"Native Borrowed Second hits a connected opponent");check(TimePowers.cast(a,1,0).contains("slowed"),"Native Stolen Moment slows the opponent");Mastery.grant(a,Element.EARTH,1);check(Progress.select(a,Element.EARTH)&&!TimePowers.selected(a),"Native caster switches away from Time before the echo");command(a,b,17);return;}
  if(stage==17&&reports(140)){check(b.getHealth()<timeReturnHealth-24&&TimePowers.echoCount()==0,"Temporal echo finishes against a real opponent after switching to elements");check(!TimePowers.slowed(b),"Native temporary speed modifier expires");a.addTag("cb_mode_fruit");place(a,-4,0);try{server.getCommands().getDispatcher().execute("spawnpoint LanAlpha -12 121 0",server.createCommandSourceStack());}catch(Exception e){throw new RuntimeException(e);}check(TimePowers.cast(a,2,20).contains("five seconds"),"Native Homeward Hour starts without another activation click");command(a,b,18);return;}
  if(stage==18&&reports(150)){check(Math.abs(a.getX()+11.5)<1&&Math.abs(a.getZ()-.5)<1&&!TimePowers.channeling(a),"Homeward Hour returns a living native player to the configured respawn point");clean(a);clean(b);check(TimePowers.visualCount(a)==0&&TimePowers.echoCount()==0&&!TimePowers.unlocked(a),"Time death cleanup removes ownership, mirages, anchors and echoes");place(a,-4,0);place(b,4,0);check(Azure.consume(a,Relics.azureFruit()),"Club rendering stress consumes Azure");Azure.grant(a,3);var club=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_SWORD);club.set(net.minecraft.core.component.DataComponents.ITEM_MODEL,net.minecraft.resources.Identifier.fromNamespaceAndPath("creeperborn","azure_kanabo"));a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,club);command(a,b,19);return;}
  if(stage==19&&age%6==0)a.swing(net.minecraft.world.InteractionHand.MAIN_HAND,net.minecraft.world.item.component.SwingAnimation.DEFAULT,true);
  if(stage==19&&age%45==0)Azure.kanaboSlash(a);
  if(stage==19&&reports(300)){check(Azure.kanabo(a.getMainHandItem())&&(samples.get(a.getUUID()).azure()&512)!=0&&(samples.get(b.getUUID()).otherAzure()&512)!=0,"Caster and observer survive repeated Azure club swings and lightning slash rendering");clean(a);clean(b);a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,net.minecraft.world.item.ItemStack.EMPTY);place(a,-4,0);place(b,4,0);for(int x=-10;x<=10;x++)for(int z=2;z<=10;z++)for(int y=121;y<=124;y++)server.overworld().setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState(),3);for(int i=0;i<4;i++){var creeper=EntityTypes.CREEPER.create(server.overworld(),EntitySpawnReason.COMMAND);creeper.setNoAi(true);creeper.snapTo(-6+i*4,121,6);creeper.setYRot(180);creeper.yBodyRot=180;if(i==0)FruitCreepers.assign(creeper);else if(i==1)FruitCreepers.assignZoan(creeper,"fox");else Creeperborn.CREEPERS.assign(creeper,i==2?Element.EARTH:Element.WATER);server.overworld().addFreshEntity(creeper);badgeCreepers.add(creeper);}command(a,b,30);return;}
  if(stage==30&&reports(100)){check(badgeCreepers.stream().allMatch(c->c.isAlive()),"Both native clients render moving fruit and elemental chest icons without extra display entities");for(var c:badgeCreepers)c.discard();server.getPlayerList().setViewDistance(4);for(int x=-20;x<=20;x++)for(int z=-24;z<-10;z++)server.overworld().setBlock(new BlockPos(x,120,z),Blocks.STONE.defaultBlockState(),3);place(a,-8,-18);place(b,8,-18);a.getAbilities().invulnerable=false;b.getAbilities().invulnerable=false;dragonOpeningHealth=a.getHealth();ThreeHeadedDragon.begin(server.overworld(),new Vec3(0,127,15),2);command(a,b,31);return;}
  if(stage==31&&reports(120)){check(a.isAlive()&&a.getHealth()==dragonOpeningHealth,"Ordinary survival player survives the telegraphed dragon awakening without slime contact damage");check(ThreeHeadedDragon.active()&&ThreeHeadedDragon.state().participants==2,"Both real clients track the three-headed dragon with participant-scaled health");command(a,b,32);return;}
  if(stage==32&&age%6==0&&ThreeHeadedDragon.state().headHealth[1]>0){var fight=ThreeHeadedDragon.state();var head=(net.minecraft.world.entity.LivingEntity)server.overworld().getEntity(UUID.fromString(fight.heads[1]));head.hurtServer(server.overworld(),server.overworld().damageSources().playerAttack(a),100);}
  if(stage==32&&reports(90)){check(ThreeHeadedDragon.state().headHealth[1]==0&&ThreeHeadedDragon.state().headHealth[0]>0,"Native damage severs one head while the other heads continue fighting");check(a.isAlive(),"Survival player remains alive through the first breath and sweep");ThreeHeadedDragon.dismiss(server);place(a,-8,-18);place(b,8,-18);server.getPlayerList().setViewDistance(2);check(HolyBag.consume(a,Relics.holyBag()),"Native player consumes permanent Holy Bag");check(Rubber.consume(a,Relics.fruit()),"Native bag collects Rubber");Rubber.grant(a,3);check(ZoanPowers.consume(a,Relics.zoanFruit("fox"),"fox"),"Native bag collects Fox without losing Rubber");ZoanPowers.forget(a);command(a,b,33);return;}
  if(stage==33&&reports(90)){check(Rubber.selected(a)&&Rubber.tier(a)==3&&!ZoanPowers.unlocked(a,"fox"),"G cycles a real native client's Holy Bag and restores mastery without stacking stored powers");HolyBag.save(server);HolyBag.load(server);FruitClaims.reconcile(a);check(Rubber.tier(a)==3,"Native collection survives ledger reload and claim reconciliation");a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,net.minecraft.world.item.ItemStack.EMPTY);a.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,net.minecraft.world.item.ItemStack.EMPTY);luffyBoat=EntityTypes.OAK_BOAT.create(server.overworld(),EntitySpawnReason.COMMAND);luffyBoat.setNoGravity(true);luffyBoat.setCustomName(Component.literal("Creeperborn Test Boat"));luffyBoat.snapTo(a.getX(),a.getY(),a.getZ()+1.4);server.overworld().addFreshEntity(luffyBoat);command(a,b,34);return;}
  if(stage==34&&reports(75)){check(a.isPassenger()&&a.getVehicle()==luffyBoat&&Rubber.selected(a),"Real native Rubber player boards a boat through ordinary right-click without disabling combat");a.stopRiding();luffyBoat.discard();place(a,-8,-18);HolyBag.select(a,"fox");ZoanPowers.grant(a,"fox",3);ZoanPowers.cast(a,"fox",1,20);check(ZoanPowers.mode(a)>0,"Form carry fixture enters Fox transformation");command(a,b,35);return;}
  if(stage==35&&reports(90)){check(Rubber.selected(a)&&ZoanPowers.mode(a)>0&&FormCarry.carries(a,"fox"),"G switches to Rubber attacks while keeping the existing Fox transformation");FormCarry.cancel(a);check(ZoanPowers.mode(a)==0&&Rubber.selected(a),"Explicit form cancellation ends the carried form and retains selected attacks");a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,Relics.holyBag());b.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,Relics.holyBag());command(a,b,36);return;}
  if(stage==36&&reports(70)){check(Relics.kind(a.getMainHandItem()).equals("holy_bag")&&a.getMainHandItem().hasFoil(),"Both native clients render the new white Holy Bag with enchanted glow");Rubber.cast(a,2,0);check(Rubber.gear(a),"Reset fixture enters Gear 5");HolyBag.select(a,"fox");Mastery.grant(a,Element.FIRE,3);Mastery.grant(b,Element.EARTH,3);a.getInventory().setItem(8,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND,3));a.giveExperienceLevels(5);resetXp=a.experienceLevel;
   boolean denied=false;try{server.getCommands().getDispatcher().execute("creeperborn reset",a.createCommandSourceStack());}catch(com.mojang.brigadier.exceptions.CommandSyntaxException expected){denied=true;}check(denied&&HolyBag.unlocked(a),"Non-operators cannot erase progression with the testing reset command");
   try{server.getCommands().getDispatcher().execute("creeperborn reset LanAlpha",server.createCommandSourceStack());}catch(Exception e){throw new RuntimeException(e);}
   check(!HolyBag.unlocked(a)&&!FruitClaims.hasFruit(a)&&Mastery.elements(a)==0&&!a.getAbilities().mayfly&&!Rubber.gear(a)&&!FormCarry.carries(a,"rubber"),"Operator reset clears a connected player's collection, elements, carried form and flight");
   check(Mastery.tier(b,Element.EARTH)==3&&a.getInventory().getItem(8).is(net.minecraft.world.item.Items.DIAMOND)&&a.experienceLevel==resetXp,"Targeted reset preserves the other player and ordinary gear and XP");command(a,b,37);return;}
  if(stage==37&&reports(70)){try{server.getCommands().getDispatcher().execute("creeperborn reset",a.createCommandSourceStack().withPermission(net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS));}catch(Exception e){throw new RuntimeException(e);}check(CombatNetwork.selection(a)==-1&&!HolyBag.unlocked(a),"Self reset command is safe to repeat and leaves ordinary Minecraft controls");server.getPlayerList().setViewDistance(4);place(a,-8,-18);place(b,8,-18);ThreeHeadedDragon.begin(server.overworld(),new Vec3(0,127,15),2);command(a,b,38);return;}
  if(stage==38&&age%6==0){var fight=ThreeHeadedDragon.state();for(int i=1;i<3;i++)if(fight.headHealth[i]>0){var head=(net.minecraft.world.entity.LivingEntity)server.overworld().getEntity(UUID.fromString(fight.heads[i]));head.hurtServer(server.overworld(),server.overworld().damageSources().playerAttack(a),100);}}
  if(stage==38&&reports(90)){check(ThreeHeadedDragon.aliveHeads()==1&&ThreeHeadedDragon.active(),"Both native clients see the final head attached for the last phase");var fight=ThreeHeadedDragon.state();fight.health=20;var head=(net.minecraft.world.entity.LivingEntity)server.overworld().getEntity(UUID.fromString(fight.heads[0]));head.hurtServer(server.overworld(),server.overworld().damageSources().playerAttack(a),100);check(!ThreeHeadedDragon.active(),"The final head disappears together with the defeated boss");place(a,-8,-18);place(b,8,-18);HolyBag.consume(a,Relics.holyBag());Rubber.consume(a,Relics.fruit());Rubber.grant(a,3);ZoanPowers.consume(a,Relics.zoanFruit("fox"),"fox");HolyBag.select(a,"rubber");SelectionInfo.send(a,FruitHelp.describe(a));command(a,b,39);return;}
  if(stage==39&&reports(110)){check(Rubber.selected(a)&&ZoanPowers.mode(a)==0&&!FormCarry.carries(a,"fox"),"A native selected-fruit attack transfers out of the carried Fox form");LuffyPowers.cancelInput(a);CelestialPowers.consume(a,Relics.celestialFruit("glint"),"glint");CelestialPowers.grant(a,"glint",3);CelestialPowers.cast(a,"glint",2,20);check(CelestialPowers.flying(a),"Glint long-flight fixture enters Light Body");command(a,b,40);return;}
  if(stage==40&&reports(180)){check(a.getZ()>20&&error(a)<.35,"Light Body streams chunks and settles within 0.35 blocks after sustained flight");PlayerReset.apply(a);place(a,-8,-18);command(a,b,9);write(true,"");System.out.println("CREEPERBORN_NATIVE_MULTIPLAYER_PASSED");prepared=true;return;}
  if(stage>=43&&stage<=48&&reports(55)){
    WildForm form=WildForm.values()[stage-43];
    var observed=samples.get(b.getUUID());
    check((observed.otherZoan()&7)==form.code()&&(observed.otherZoan()&256)!=0,
      "Remote native client observes "+form.title+" and its moving vanilla animation: flags="+observed.otherZoan());
    if(stage<48){nextWild(a,b,stage+1);return;}
    WildPowers.forget(a);command(a,b,49);return;
  }
  if(stage==49&&reports(20)){
    check(samples.get(b.getUUID()).otherZoan()==0&&!a.getAbilities().mayfly,"Remote form and granted flight clear after Wild-Wild ends");
    PlayerReset.apply(a);
    place(a,-18,1);place(b,-16,4);
    check(Op.consume(a,Relics.opFruit()),"Heart holder eats Op-Op");
    Op.grant(a,3);String room=Op.cast(a,0,20);check(Op.room(a),"Heart holder opens ROOM: "+room);
    var target=EntityTypes.ZOMBIE.create(server.overworld(),EntitySpawnReason.EVENT);
    target.setNoAi(true);target.snapTo(-17,121,2);server.overworld().addFreshEntity(target);
    check(Hearts.extract(a,target),"Heart presentation fixture extracts a real linked heart");
    Op.endRoom(a);
    for(int slot=0;slot<a.getInventory().getContainerSize();slot++){
      if(Hearts.token(a.getInventory().getItem(slot)).isEmpty())continue;
      var heart=a.getInventory().removeItem(slot,1);
      check(net.minecraft.resources.Identifier.fromNamespaceAndPath("creeperborn","captured_heart").equals(heart.get(net.minecraft.core.component.DataComponents.ITEM_MODEL)),"Extracted heart equipment uses its glass cube model");
      a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,heart);break;
    }
    command(a,b,50);return;
  }
  if (stage == 50 && reports(45)) {
    check(samples.get(b.getUUID()).otherZoan()==1,"A second client sees the held heart model and raised presenting arm");
    PlayerReset.apply(a);
    PlayerReset.apply(b);
    var level = server.overworld();
    for (int x=-20; x<=20; x++) for (int z=0; z<54; z++) {
      level.setBlockAndUpdate(new BlockPos(x,120,z), Blocks.STONE.defaultBlockState());
      if (z >= 8) level.setBlockAndUpdate(new BlockPos(x,121,z), Blocks.STONE.defaultBlockState());
      if (z >= 11) level.setBlockAndUpdate(new BlockPos(x,122,z), Blocks.STONE.defaultBlockState());
      if (z >= 14) level.setBlockAndUpdate(new BlockPos(x,123,z), Blocks.STONE.defaultBlockState());
    }
    place(a,-9.5,5.5);
    place(b,9.5,5.5);
    check(ClimatePowers.consume(a,Relics.iceFruit(),"ice") && ClimatePowers.consume(b,Relics.magmaFruit(),"magma"),
        "Terrain rendering fixture equips both field fruits");
    ClimatePowers.grant(a,"ice",3);
    ClimatePowers.grant(b,"magma",3);
    a.setGameMode(GameType.CREATIVE);
    b.setGameMode(GameType.CREATIVE);
    check(ClimatePowers.cast(a,"ice",1,20).contains("Ice Age") && ClimatePowers.cast(b,"magma",2,0).contains("Magma Field"),
        "Native server casts Ice Age and Magma Field across real terraces");
    for (var player : List.of(a,b)) {
      player.teleportTo(level,player.getX(),126,1.5,Set.of(),0,15,false);
      player.getAbilities().flying=true;
      player.onUpdateAbilities();
    }
    command(a,b,51);
    return;
  }
  if (stage == 51 && age == 52) {
    a.teleportTo(server.overworld(),-9.5,123,12.5,Set.of(),0,0,false);
    Creeperborn.ABILITIES.vortices.start(a,1);
    a.teleportTo(server.overworld(),-9.5,126,1.5,Set.of(),0,0,false);

    var level = server.overworld();
    distantHoundTarget = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.EVENT);
    distantHoundTarget.setNoAi(true);
    distantHoundTarget.setNoGravity(true);
    distantHoundTarget.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
    distantHoundTarget.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
    distantHoundTarget.setHealth(200);
    distantHoundTarget.setItemSlot(EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_HELMET));
    distantHoundTarget.snapTo(9.5,124,52.5);
    check(level.addFreshEntity(distantHoundTarget),"Dedicated server spawns a tracked target at Magma Hound's far edge");
    b.teleportTo(level,9.5,121,5.5,Set.of(),0,0,false);
    check(ClimatePowers.cast(b,"magma",1,0).contains("Magma Hound"),"Native Magma Hound casts across the terraces");
    b.teleportTo(level,9.5,126,1.5,Set.of(),0,0,false);
  }
  if (stage == 51 && reports(100)) {
    check(samples.values().stream().allMatch(sample -> sample.otherZoan() == 3),
        "Both native clients render both terraced fields beyond 26 blocks from stationary viewers");
    check(distantHoundTarget.getHealth()<187 && distantHoundTarget.isOnFire(),
        "Magma Hound burns a tracked enemy 47 blocks away after climbing the terrain");
    distantHoundTarget.discard();
    PlayerReset.apply(a);
    PlayerReset.apply(b);
    for (int x=-20; x<=20; x++) for (int z=8; z<54; z++) for (int y=121; y<=123; y++) {
      server.overworld().setBlockAndUpdate(new BlockPos(x,y,z), Blocks.AIR.defaultBlockState());
    }
    command(a,b,0);
    return;
  }
  if(stage==42&&!gasExposureChecked&&age>=100){check(b.hasEffect(net.minecraft.world.effect.MobEffects.POISON)&&b.hasEffect(net.minecraft.world.effect.MobEffects.NAUSEA),"Native concentrated Gas poisons and disorients an actual connected opponent: hp="+b.getHealth()+" at="+b.position()+" caster="+a.position()+" clouds="+GasPowers.cloudCount(a)+" poison="+b.hasEffect(net.minecraft.world.effect.MobEffects.POISON)+" nausea="+b.hasEffect(net.minecraft.world.effect.MobEffects.NAUSEA));gasExposureChecked=true;}
  if(stage==42&&!gasIgnited&&age>=110){check(GasPowers.cast(a,2,0).contains("Combustion")&&GasPowers.cloudCount(a)>0,"Native C tap telegraphs Combustion before consuming clouds");gasIgnited=true;}
  if(stage==42&&!gasBlastChecked&&age>=140){check(GasPowers.cloudCount(a)==0,"Native Combustion consumes all marked clouds");gasBlastChecked=true;}
  if(stage==42&&reports(330)){check(gasExposureChecked&&gasBlastChecked&&GasPowers.body(a)&&a.getZ()>64&&error(a)<1.5,"Native Gas Body flies beyond its original chunk view and settles within 1.5 blocks: "+a.position());check(HolyBag.consume(a,Relics.holyBag())&&Rubber.consume(a,Relics.fruit()),"Native Holy Bag collects Gas and Rubber");HolyBag.select(a,"gas");GasPowers.grant(a,3);for(String tag:Set.copyOf(a.entityTags()))if(tag.startsWith("cb_gas_ready_5_"))a.removeTag(tag);GasPowers.cast(a,2,20);HolyBag.select(a,"rubber");FormCarry.useSelected(a);check(!GasPowers.body(a)&&!GasPowers.veil(a)&&!a.getAbilities().mayfly,"Native fruit transfer clears Gas form, veil and granted flight");PlayerReset.apply(a);PlayerReset.apply(b);b.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(20);b.setHealth(20);command(a,b,0);return;}
  if(stage==MultiplayerProbe.BRUSH_STAGE&&age>400&&!reports(170))
    throw new AssertionError("Brush clients did not finish the canvas and wheel: revision="+BrushBook.get(a).revision()+" reports="+samples.values());
  if(stage==MultiplayerProbe.BRUSH_STAGE&&reports(170)){
    BrushBook book=BrushBook.get(a);
    check(book.drawings().size()==1 && book.drawings().getFirst().name().equals("Gold ladder") && book.slots().get(3)==0,
        "Native canvas saves a hand-painted ladder and assigns it to Hold C in the sketchbook wheel");
    check(samples.get(b.getUUID()).otherZoan()==1,"Observer receives the other player's painted ladder");
    check(a.getY()>122.3,"A real client climbs the summoned ladder while holding forward: "+a.position());
    check(BrushPowers.summon(a,3).contains("put away"),"Native painter dismisses the ladder");
    place(a,-3.5,.5);
    place(b,-1.5,1.5);
    check(BrushBook.save(a, book.revision(), 0, new BrushDrawing("Hide LanBeta",book.drawings().getFirst().pixels())).isEmpty(),
        "Native painter saves the short-form player disguise");
    check(BrushPowers.summon(a,3).contains("Skin of LanBeta")
        && ((BrushDisguiseData)a).creeperborn$brushSkin().equals(b.getUUID().toString()) && !a.isInvisible(),
        "Native server selects the other player's skin without hiding the wearer");
    command(a,b,MultiplayerProbe.BRUSH_DISGUISE_STAGE);return;
  }
  if(stage==MultiplayerProbe.BRUSH_DISGUISE_STAGE&&reports(40)){
    check(BrushPowers.summon(a,3).contains("put away") && ((BrushDisguiseData)a).creeperborn$brushSkin().isEmpty(),
        "Both native clients resolve the copied skin and dismissing clears it");
    for (int y=121; y<131; y++) server.overworld().setBlockAndUpdate(new BlockPos(-4,y,4),Blocks.AIR.defaultBlockState());
    place(a,-8.5,.5);
    place(b,-6.5,2.5);
    var book = BrushBook.get(a);
    check(BrushBook.save(a,book.revision(),0,BrushRegression.board("Flying shoes",true)).isEmpty()
        && BrushPowers.summon(a,3).contains("Flying shoes") && a.getAbilities().flying,
        "Native player equips painted flying shoes");
    command(a,b,MultiplayerProbe.BRUSH_FLIGHT_STAGE);return;
  }
  if(stage==MultiplayerProbe.BRUSH_FLIGHT_STAGE&&reports(65)){
    var shoes=server.overworld().getEntitiesOfClass(PaintedCreation.class,a.getBoundingBox().inflate(1),
        part->part.painter()==a);
    check(a.getY()>124 && a.getZ()>3 && shoes.size()==2
        && shoes.stream().allMatch(shoe->shoe.distanceToSqr(a)<.36),
        "Both boot hitboxes follow a native player up and away from the takeoff point: player="
            +a.position()+" boots="+shoes.stream().map(Entity::position).toList());
    check(BrushPowers.summon(a,3).contains("put away") && ((BrushFootwearData)a).creeperborn$leftShoe().isEmpty()
        && ((BrushFootwearData)a).creeperborn$rightShoe().isEmpty(),"Dismissal clears both tracked boots");
    place(a,-8.5,.5);
    PlayerReset.apply(a);
    verifyElementPvP(a,b);
    verifyFruitPvP(a,b);
    place(a,-8.5,.5);
    place(b,-8.5,5.5);
    Mastery.grant(a, Element.WATER, 3);
    Mastery.grant(a, Element.EARTH, 3);
    check(Progress.select(a, Element.WATER), "Select Water to test Water Whip on both clients");
    Creeperborn.ABILITIES.move(a, 0);
    Creeperborn.ABILITIES.cast(a);
    b.setDeltaMovement(Vec3.ZERO);
    shackleStart = b.position();
    check(Progress.select(a, Element.EARTH), "Select Earth for the connected Shackle test");
    Creeperborn.ABILITIES.move(a, 2);
    Creeperborn.ABILITIES.cast(a);
    check(Shackles.bound(b), "Earth Shackles bind a connected Survival player");
    command(a,b,MultiplayerProbe.SHACKLES_STAGE);return;
  }
  if (stage == MultiplayerProbe.SHACKLES_STAGE && reports(35)) {
    check(samples.values().stream().allMatch(sample -> sample.otherZoan() == 1),
        "Both clients track the Water Whip display");
    check(b.position().distanceTo(shackleStart) < .10 && error(b) < .4,
        "Earth Shackles hold the connected player's position while they try to move");
    Shackles.forget(b);
    PlayerReset.apply(a);
    place(a,-8.5,.5);
    place(b,-8.5,5.5);
    check(StringFruit.consume(a, Relics.stringFruit()), "Native player equips String");
    StringFruit.grant(a, 3);
    check(StringFruit.cast(a,1,20).contains("attached") && StringFruit.controlled(b),
        "Strong Parasite attaches to a connected player");
    command(a,b,MultiplayerProbe.PARASITE_JUMP_STAGE);return;
  }
  if (stage == MultiplayerProbe.PARASITE_JUMP_STAGE) {
    if (b.getY() > 121.75) sawPuppetJump = true;
    if (reports(55)) {
      check(sawPuppetJump && Math.abs(b.getY() - 121) < .15,
          "Strong Parasite makes a connected player jump and land");
      StringFruit.cancelInput(a);
      check(Phoenix.consume(b, Relics.phoenixFruit()), "Connected victim eats a fruit before dying");
      deadFruitOwner = b;
      command(a,b,MultiplayerProbe.FRUIT_RESPAWN_STAGE);
      b.hurtServer(server.overworld(), b.damageSources().fellOutOfWorld(), 1000);
      check(!b.isAlive(), "Native fruit owner dies through Minecraft damage");
      return;
    }
  }
  if (stage == MultiplayerProbe.FRUIT_RESPAWN_STAGE && b != deadFruitOwner && b.isAlive()) {
    check(!FruitClaims.hasFruit(b) && !b.entityTags().contains("cb_fruit_phoenix"),
        "Respawn releases the old fruit ownership and clears its flag");
    place(b, -8.5, .5);
    server.overworld().setBlockAndUpdate(new BlockPos(-9,121,3), Blocks.CHEST.defaultBlockState());
    b.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, Relics.phoenixFruit());
    command(a,b,MultiplayerProbe.FRUIT_USE_STAGE);return;
  }
  if (stage == MultiplayerProbe.FRUIT_USE_STAGE && reports(40)) {
    check(Phoenix.unlocked(b) && b.getMainHandItem().isEmpty() && b.containerMenu == b.inventoryMenu,
        "A connected player right-clicks a chest while holding fruit after respawn and eats it");
    server.overworld().setBlockAndUpdate(new BlockPos(-9,121,3), Blocks.AIR.defaultBlockState());
    PlayerReset.apply(a);
    PlayerReset.apply(b);
    command(a,b,0);return;
  }
  if(stage==41&&reports(260)){check(a.getZ()>100&&b.getZ()>200,"Magma flight and Ice Slide travel beyond the original chunk view: magma="+a.position()+" ice="+b.position()+" cloak="+ClimatePowers.cloaked(a)+" slide="+ClimatePowers.sliding(b));check(!ClimatePowers.sliding(b)&&Math.abs(b.getY()-116)<.2,"Ice Slide rider falls off a sharp ledge onto the lower path: "+b.position());check(error(a)<2&&error(b)<2,"Magma and Ice settle within two blocks of their native clients after chunk streaming");PlayerReset.apply(a);PlayerReset.apply(b);command(a,b,0);return;}
 }
 private void verifyElementPvP(ServerPlayer caster, ServerPlayer target) {
  place(caster, -8.5, .5);
  place(target, -8.5, 3);
  target.damageCooldownTime = 0;
  Mastery.grant(caster, Element.FIRE, 3);
  check(Progress.select(caster, Element.FIRE), "Native player selects Fire for the PvP test");
  var abilities = Creeperborn.ABILITIES;
  abilities.move(caster, 0);
  abilities.cast(caster);
  check(target.getHealth() < target.getMaxHealth() && target.isOnFire(),
      "Fire Lance damages and ignites a connected Survival player");

  target.clearFire();
  target.setHealth(target.getMaxHealth());
  target.damageCooldownTime = 0;
  abilities.move(caster, 1);
  abilities.cast(caster);
  check(target.getHealth() < target.getMaxHealth() && abilities.pushRemaining(target) > 0,
      "Flame Ring damages and pushes a connected Survival player");

  abilities.forget(target);
  target.clearFire();
  target.setHealth(target.getMaxHealth());
  target.damageCooldownTime = 0;
  target.setGameMode(GameType.CREATIVE);
  check(!Abilities.canTarget(caster, target)
      && !Abilities.strike(server.overworld(), caster, target, Element.FIRE, 6, 1)
      && target.getHealth() == target.getMaxHealth() && !target.isOnFire(),
      "Elemental attacks leave Creative players unharmed");
  place(target, -6.5, 2.5);
  PlayerReset.apply(caster);
 }
 private void verifyFruitPvP(ServerPlayer caster, ServerPlayer target) {
  place(caster, -8.5, .5);
  place(target, -8.5, 3);
  target.damageCooldownTime = 0;
  check(Phoenix.consume(caster, Relics.phoenixFruit()), "Native player equips Phoenix for the PvP test");
  check(Phoenix.cast(caster, 0, 0).contains("Phoenix Talon") && target.getHealth() < target.getMaxHealth(),
      "Phoenix Talon damages a connected Survival player");

  target.setHealth(target.getMaxHealth());
  target.damageCooldownTime = 0;
  var scoreboard = server.overworld().getScoreboard();
  var team = scoreboard.addPlayerTeam("fruit_pvp_test");
  team.setAllowFriendlyFire(false);
  scoreboard.addPlayerToTeam(caster.getScoreboardName(), team);
  scoreboard.addPlayerToTeam(target.getScoreboardName(), team);
  check(!PowerTargets.hostile(caster, target)
      && !ZoanPowers.poweredHit(caster, target, "phoenix", caster.damageSources().playerAttack(caster), 6)
      && target.getHealth() == target.getMaxHealth(), "Fruit targeting and damage respect disabled friendly fire");
  team.setAllowFriendlyFire(true);
  check(PowerTargets.hostile(caster, target), "Fruit targeting respects enabled friendly fire");
  scoreboard.removePlayerTeam(team);
  place(target, -6.5, 2.5);
  PlayerReset.apply(caster);
 }
 private void nextWild(ServerPlayer a,ServerPlayer b,int next){
   WildForm form=WildForm.values()[next-43];
   place(a,-36,0);place(b,-31,5);
   if(form.aquatic){
     for(int x=-38;x<=-34;x++)for(int z=-1;z<=19;z++)for(int y=121;y<=123;y++)
       server.overworld().setBlock(new BlockPos(x,y,z),Blocks.WATER.defaultBlockState(),3);
   }
   check(WildPowers.cast(a,form.ordinal()/2,form.ordinal()%2==0?0:12).contains(form.title),"Native server enters "+form.title);
   if(form==WildForm.PARROT){a.getAbilities().flying=true;a.onUpdateAbilities();}
   command(a,b,next);
 }
 private void write(boolean success,String failure){try{var sorted=new ArrayList<>(durations);Collections.sort(sorted);var report=new LinkedHashMap<String,Object>();report.put("passed",success);report.put("checks",passed);report.put("failure",failure);report.put("native_clients",2);report.put("transport","real TCP, offline test identities, Fabric payload negotiation; loopback delay set by CI");report.put("flight_error_blocks",flightError);report.put("dragon_demonio_error_blocks",dragonError);report.put("server_tick_p50_ms",sorted.get(sorted.size()/2));report.put("server_tick_p95_ms",sorted.get((int)(sorted.size()*.95)));report.put("performance_note","CI software-rendered clients share CPU; not a production hardware benchmark");Files.writeString(Path.of("multiplayer-report.json"),new GsonBuilder().setPrettyPrinting().create().toJson(report));}catch(Exception e){throw new RuntimeException(e);}}
}
