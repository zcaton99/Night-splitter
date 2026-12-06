package com.rdt.connectedfreedom;

import java.nio.file.Path;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import com.rdt.connectedfreedom.mixin.MobGoalsAccessor;

public final class DogTraining implements ModInitializer {
    public static Item JOURNAL,TOY;
    public static final class Data {public Map<String,PupState> pups=new HashMap<>();}
    private static Data data=new Data();private static Path path;
    private static final Map<UUID,Integer> requests=new HashMap<>();
    public static boolean managed(Entity e){return e instanceof Wolf&&e.entityTags().contains("rdt_pup");}
    public static PupState state(Player p){return data.pups.get(p.getUUID().toString());}
    public static PupState state(Wolf dog){return data.pups.values().stream().filter(s->dog.getUUID().toString().equals(s.dog)).findFirst().orElse(null);}
    public static Wolf dog(MinecraftServer server,PupState s){if(s==null)return null;for(var level:server.getAllLevels()){Entity e=level.getEntity(UUID.fromString(s.dog));if(e instanceof Wolf w&&w.isAlive())return w;}return null;}
    private static Item item(String name){var id=Identifier.fromNamespaceAndPath("rdt",name);return Registry.register(BuiltInRegistries.ITEM,id,new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id)).stacksTo(1)));}
    @Override public void onInitialize(){
        JOURNAL=item("field_guide");TOY=item("tug_toy");
        PayloadTypeRegistry.serverboundPlay().register(JournalPayload.TYPE,JournalPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CoachPayload.TYPE,CoachPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(JournalPayload.TYPE,(packet,ctx)->{
            var p=ctx.player();int tick=p.level().getServer().getTickCount();int last=requests.getOrDefault(p.getUUID(),-100);
            if(packet.valid()&&tick-last>=3){requests.put(p.getUUID(),tick);action(p,packet.action(),packet.value());}
        });
        ServerLifecycleEvents.SERVER_STARTING.register(DogTraining::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(s->save());
        ServerLifecycleEvents.SERVER_STOPPED.register(s->{data=new Data();requests.clear();path=null;});
        ServerEntityEvents.ENTITY_LOAD.register((e,l)->{if(e instanceof Wolf w&&managed(w))install(w);});
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e,source,amount)->!managed(e));
        ServerTickEvents.END_SERVER_TICK.register(DogTraining::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((h,s)->{requests.remove(h.player.getUUID());var state=state(h.player);if(state!=null)stopTug(state);save();});
        ServerPlayConnectionEvents.JOIN.register((h,sender,server)->{
            var p=h.player;var s=state(p);if(s!=null){s.playerLast=null;s.stillTicks=0;s.pendingName=false;var w=dog(server,s);if(w!=null&&s.leashed&&w.level()==p.level())w.setLeashedTo(p,true);}
            p.awardRecipesByKey(List.of(ResourceKey.create(Registries.RECIPE,Identifier.fromNamespaceAndPath("rdt","field_guide"))));
            send(p,false);
        });
        UseItemCallback.EVENT.register((p,l,hand)->{if(p.getItemInHand(hand).is(JOURNAL)){if(p instanceof ServerPlayer sp)send(sp,true);return InteractionResult.SUCCESS;}if(p.getItemInHand(hand).is(TOY)){if(p instanceof ServerPlayer sp)action(sp,"toy","");return InteractionResult.SUCCESS;}return InteractionResult.PASS;});
        UseEntityCallback.EVENT.register((p,l,hand,e,hit)->{if(!managed(e))return InteractionResult.PASS;if(p instanceof ServerPlayer sp){var s=state(sp);if(s!=null&&e.getUUID().toString().equals(s.dog)){if(p.getItemInHand(hand).is(TOY))action(sp,"toy","");else send(sp,true);}else sp.sendSystemMessage(Component.literal("This pup already has a walking partner. Open your own RDT field guide to meet yours."));}return InteractionResult.SUCCESS;});
        CommandRegistrationCallback.EVENT.register((dispatcher,access,env)->dispatcher.register(Commands.literal("rdt").executes(ctx->{send(ctx.getSource().getPlayerOrException(),true);return 1;})));
    }
    public static void load(MinecraftServer server){path=server.getWorldPath(LevelResource.ROOT).resolve("rdt-progress.json");data=WorldStore.read(path,Data.class,new Data());if(data.pups==null)throw new IllegalStateException("Invalid RDT progress");for(var entry:data.pups.entrySet()){var s=entry.getValue();if(s==null||s.learning==null||s.dog==null||!entry.getKey().equals(s.owner))throw new IllegalStateException("Invalid RDT pup record");UUID.fromString(s.dog);s.runtime();s.installed=false;s.pendingName=false;s.exploreTarget=null;if(Set.of("work","here_hold","together").contains(s.learning.mode)||s.learning.mode.startsWith("tug_"))s.learning.mode="settle";}}
    public static void save(){if(path!=null)WorldStore.write(path,data);}
    public static String cleanName(String text){String name=text.strip().replaceAll("[^\\p{L}\\p{N} '\\-]","");return name.isBlank()?"Pup":name.substring(0,Math.min(24,name.length()));}
    public static PupState adopt(ServerPlayer p,String name){
        if(state(p)!=null)return state(p);
        if(p.level().dimension()!=Level.OVERWORLD||!p.isAlive()||p.isSpectator()||!p.onGround()||p.isInWater())return null;
        var level=(ServerLevel)p.level();Wolf dog=EntityTypes.WOLF.create(level,EntitySpawnReason.EVENT);if(dog==null)return null;
        Vec3 at=p.position().add(p.getLookAngle().horizontal().normalize().scale(2));dog.snapTo(at.x,p.getY(),at.z);
        if(!level.noCollision(dog)){dog.snapTo(p.getX(),p.getY(),p.getZ());if(!level.noCollision(dog))return null;}
        PupState s=new PupState();s.owner=p.getUUID().toString();s.dog=dog.getUUID().toString();s.name=cleanName(name);s.dimension=level.dimension().identifier().toString();s.x=dog.getX();s.y=dog.getY();s.z=dog.getZ();
        dog.addTag("rdt_pup");dog.setTame(true,false);dog.setOwner(p);dog.setCustomName(Component.literal(s.name));dog.setCustomNameVisible(true);dog.setPersistenceRequired();dog.setPermanentlyInvulnerable(true);
        data.pups.put(s.owner,s);
        if(!level.addFreshEntity(dog)){data.pups.remove(s.owner);return null;}
        install(dog);dog.setLeashedTo(p,true);give(p,JOURNAL);give(p,TOY);save();return s;
    }
    private static void give(ServerPlayer p,Item item){if(!p.getInventory().contains(new ItemStack(item)))if(!p.addItem(new ItemStack(item)))p.spawnAtLocation((ServerLevel)p.level(),new ItemStack(item));}
    public static void install(Wolf dog){PupState s=state(dog);if(s==null)return;s.runtime();if(s.installed)return;
        MobGoalsAccessor goals=(MobGoalsAccessor)dog;goals.rdt$goals().removeAllGoals(g->true);goals.rdt$targets().removeAllGoals(g->true);goals.rdt$goals().addGoal(0,new WalkingGoal(dog,s));
        dog.setTarget(null);dog.setOrderedToSit(false);dog.setPersistenceRequired();dog.setPermanentlyInvulnerable(true);s.installed=true;
    }
    static void stopTug(PupState state) {
        if (state.tug == null) return;
        state.tug.clear();
        state.tug = null;
        state.learning.mode = "settle";
    }

    private static void toggleLine(ServerPlayer player, Wolf dog, PupState state) {
        if (!state.leashed && dog.distanceToSqr(player) > 16) {
            state.learning.notice = "Come within four blocks of your pup to pick up the line.";
            return;
        }
        state.leashed = !state.leashed;
        if (state.leashed) dog.setLeashedTo(player, true);
        else dog.removeLeash();
        state.atLimit = state.tangled = state.helping = state.pendingName = state.returning = false;
        state.blockedTicks = state.clearTicks = 0;
        state.exploreTarget = null;
        state.learning.notice = state.leashed
            ? "Line picked up."
            : "Line set down. Your pup will walk near you when free. Come close to pick it back up.";
    }

    public static void action(ServerPlayer p,String action,String value){
        if(action.equals("open")){send(p,true);return;}
        if(!p.isAlive()||p.isSpectator())return;
        if(action.equals("adopt")){var s=adopt(p,value);if(s==null)p.sendSystemMessage(Component.literal("Meet your pup on clear, dry ground in the Overworld."));send(p,true);return;}
        PupState s=state(p);if(s==null){send(p,true);return;}Wolf w=dog(p.level().getServer(),s);
        if(w==null||w.level()!=p.level()||w.distanceToSqr(p)>32*32){s.learning.notice="Your pup is waiting near "+(int)s.x+", "+(int)s.y+", "+(int)s.z+" in "+s.dimension+". Return to continue together.";send(p,false);return;}
        int now=p.level().getServer().getTickCount();Learning l=s.learning;
        if((s.holding||s.recall!=null)&&!Set.of("yes","good","help","line","lead").contains(action)){
            l.notice="Finish this job with Yes before changing activities. Good means keep going.";send(p,false);return;
        }
        if (s.tug != null) {
            switch (action) {
                case "yes" -> {
                    if (!s.tug.release(l)) l.notice = "Keep playing. Use Out after your pup wins to start a pause.";
                    send(p, false);
                    return;
                }
                case "out", "toy", "ready", "celebrate", "name", "letsgo", "here", "help" -> {
                    if (action.equals("out")) s.tug.out(l);
                    else if (action.equals("celebrate") && l.mode.equals("tug_win")) l.notice = "Take a short victory lap together, then choose Out.";
                    else l.notice = "Finish this play round with Out and Yes to restart, or Done to change activities.";
                    send(p, false);
                    return;
                }
                default -> {}
            }
        }
        if (action.equals("toy") && !l.curious) action = l.mode.equals("investigate") ? "observe" : "ready";
        switch(action){
            case "yes"->{s.recall=null;s.holding=false;s.holdAt=null;s.recallHelp=false;s.atLimit=false;s.helping=false;s.returning=false;l.yes();s.exploreTarget=null;s.pendingName=false;w.setOrderedToSit(false);}
            case "letsgo","here"->{
                if(l.connections<3){l.notice="Start with 3 name check-ins on your walk. That familiar return will help us teach a recall.";break;}
                if(now-s.lastRecall<80){l.notice="Take a short pause and release with Yes between repetitions. One clear cue is enough.";break;}
                if(w.distanceTo(p)<2.8){l.notice="Say Yes, give your pup a little space on the line, then try the recall. We need a real return to practice.";break;}
                s.lastRecall=now;s.recallAt=now;s.recall=action;s.recallHelp=false;s.recallArrival=0;s.pendingName=false;s.returning=false;s.helping=false;s.atLimit=false;s.celebrateAt=-1;s.exploreTarget=null;
                l.ready=false;l.mode="work";l.notice=s.recalls.familiar(action)?"Say the cue once. Give your pup an opportunity to respond before help.":"A new cue! Say it once. Familiar help follows shortly; the word does not have meaning yet.";
            }
            case "name"->{
                if(now-s.lastCue<40){l.notice="Say the name once, then give your pup time. Help them succeed instead of repeating it.";break;}
                s.lastCue=now;s.nameAt=now;s.pendingName=true;w.setIsInterested(true);
                l.notice=s.atLimit?"Pause. Say "+s.name+" once. A turn toward you is a connection, not a front-sit recall. Help follows if needed.":"Say "+s.name+" once. Notice their response. Practice the line lesson when the pup reaches its limit.";
            }
            case "help"->{if(s.recall!=null){if(now-s.recallAt>=15){s.recallHelp=true;l.notice="Help begins after the cue: encourage the familiar return. Here finishes in a front sit; Let's go reconnects for movement.";}else l.notice="Give the cue a brief moment, then help.";}else if(s.tangled){s.helping=true;l.notice="Walk back toward the same side of the obstacle and encourage your pup. Help means finding a clear path, not dragging.";w.getNavigation().moveTo(p,1.0);}else if(s.pendingName&&now-s.nameAt>=15){s.helping=true;s.returning=true;l.notice="Help the pup turn and come closer. Your name cue is still being learned.";}else l.notice="Give the pup a moment after your cue. At a tangle, pause and help them find the route back.";}
            case "celebrate"->{if(s.celebrateAt>=0){l.notice="Celebrate together for a short lap; let your pup move with you.";break;}if(l.connections+l.obstacles+s.recalls.letsGo+s.recalls.here<=l.celebrations){l.notice="Build a successful check-in or solve a line problem first. Then share a moving celebration.";break;}s.celebrateAt=now;s.celebrateTicks=0;s.celebrateLast=p.position();l.mode="celebrate";l.notice="Celebrate! Move in a small, clear loop together. Match this pup's pace and give them room.";}
            case "observe" -> l.notice = "Give your pup a moment to come over and investigate the toy.";
            case "toy" -> {
                if (!TugSession.holdingToy(p)) {
                    l.notice = "Hold the RDT Play Toy and choose Tug.";
                    break;
                }
                if (w.distanceToSqr(p) > 16 || p.isInWater() || w.isInWater()) {
                    l.notice = "Find a dry, clear spot and start close to your pup.";
                    break;
                }
                s.celebrateAt = -1;
                s.pendingName = s.returning = s.helping = false;
                s.tug = new TugSession();
                s.tug.tease(l);
                l.ready = false;
            }
            case "out" -> l.notice = "Out asks for the toy during play. Try it after your pup wins a tug round.";
            case "lead" -> toggleLine(p, w, s);
            case "ready"->{
                if(!p.getMainHandItem().is(TOY)&&!p.getOffhandItem().is(TOY)&&p.getOffhandItem().isEmpty()){
                    for(int slot=0;slot<p.getInventory().getContainerSize();slot++)if(p.getInventory().getItem(slot).is(TOY)){p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,p.getInventory().removeItem(slot,1));break;}
                }
                if(!p.getMainHandItem().is(TOY)&&!p.getOffhandItem().is(TOY)){l.notice="Hold your RDT Play Toy before Ready, then Yes. Let the pup investigate it in their own time.";break;}
                if(l.invite())w.setOrderedToSit(false);s.exploreTarget=null;
            }
            case "done"->{stopTug(s);l.done();s.pendingName=false;s.helping=false;s.returning=false;s.celebrateAt=-1;w.getNavigation().stop();w.setIsInterested(false);}
            case "line"->{s.line=s.line<4?5:s.line<6?7:3;s.exploreTarget=null;l.notice="Line length: "+(int)s.line+" blocks. Give room where it is suitable; shorten it before tight spaces.";}
            case "good"->l.notice="Good reassures the pup to continue. It is different from Yes, which releases them.";
            default->{return;}
        }
        save();send(p,false);
    }
    public static CoachPayload.View view(ServerPlayer p){PupState s=state(p);if(s==null)return new CoachPayload.View("",-1,0,0,0,0,0,0,20,10,5,false,false,"welcome","Meet a hesitant, curious pup. They do not know your words yet.","Choose a name. We will begin with a shared walk, not a demand to play.");Wolf w=dog(p.level().getServer(),s);var l=s.learning;return new CoachPayload.View(s.name,w==null?-1:w.getId(),l.chapterStep(),l.connections,l.celebrations,l.obstacles,l.walkBlocks,l.socialDogs.size(),(int)l.comfort,(int)l.engagement,s.line,s.leashed,l.complete,l.mode,l.notice,l.next());}
    public static void send(ServerPlayer p,boolean open){if(ServerPlayNetworking.canSend(p,CoachPayload.TYPE))ServerPlayNetworking.send(p,new CoachPayload(WorldStore.JSON.toJson(view(p)),open));}
    public static void tick(MinecraftServer server){
        for(var p:server.getPlayerList().getPlayers()){
            var s=state(p);if(s==null)continue;Wolf w=dog(server,s);if(w==null||w.level()!=p.level()||!p.isAlive()){s.playerLast=null;stopTug(s);continue;}if(!s.installed)install(w);
            if(s.leashed&&w.getLeashHolder()!=p)w.setLeashedTo(p,true);
            if(!s.leashed&&w.getLeashHolder()!=null)w.removeLeash();
            s.x=w.getX();s.y=w.getY();s.z=w.getZ();s.dimension=w.level().dimension().identifier().toString();
            double dogMoved=s.dogLast==null?0:w.position().distanceTo(s.dogLast);s.dogLast=w.position();
            double moved=s.playerLast==null?0:p.position().distanceTo(s.playerLast);s.playerLast=p.position();s.stillTicks=moved<.03?s.stillTicks+1:0;
            if(s.learning.comfort>=30&&s.learning.released&&!s.atLimit&&!s.tangled
                &&(s.learning.mode.equals("explore")||s.learning.mode.equals("celebrate"))){
                var peers=w.level().getEntitiesOfClass(Wolf.class,w.getBoundingBox().inflate(18),other->other!=w&&other.isAlive()&&other.getTarget()==null&&other.getPersistentAngerEndTime()<=w.level().getGameTime()&&other.distanceToSqr(w)>=36&&other.distanceToSqr(w)<=324&&w.hasLineOfSight(other));
                Wolf other=peers.stream().min(java.util.Comparator.comparingDouble(w::distanceToSqr)).orElse(null);
                if(other==null){s.neutralTicks=0;s.neutralPartner=null;}
                else if(!s.learning.socialDogs.contains(other.getUUID().toString())){
                    String partner=other.getUUID().toString();if(!partner.equals(s.neutralPartner)){s.neutralPartner=partner;s.neutralTicks=0;}
                    if(moved>.03&&moved<1.5&&dogMoved>.01&&dogMoved<1)s.neutralTicks++;
                    if(s.neutralTicks>=30){s.learning.socialDogs.add(partner);s.neutralTicks=0;s.learning.notice="You kept moving together near another dog, with room and connection. That is neutral socialization practice. No greeting needed.";send(p,false);}
                }
            }else {s.neutralTicks=0;s.neutralPartner=null;}
            if(dogMoved>.01&&moved<2&&s.learning.released&&w.distanceToSqr(p)<s.line*s.line&&w.position().distanceTo(p.position())<12){s.learning.walked(moved);s.travelRemainder+=moved;if(s.travelRemainder>=1){int blocks=(int)s.travelRemainder;s.learning.walkBlocks+=blocks;s.travelRemainder-=blocks;}}
            if(s.celebrateAt>=0){if(dogMoved>.01&&moved>.08&&moved<1.5&&w.distanceToSqr(p)<16)s.celebrateTicks++;if(s.celebrateTicks>=45){s.learning.celebrate();s.learning.mode="explore";s.celebrateAt=-1;s.exploreTarget=null;send(p,false);}else if(server.getTickCount()-s.celebrateAt>240){s.celebrateAt=-1;s.learning.mode="explore";s.learning.notice="Try a smaller celebration together when you have room. There is no hurry.";}}
            if(server.getTickCount()%20==0)send(p,false);
        }
        if(server.getTickCount()%100==0)save();
    }
}
