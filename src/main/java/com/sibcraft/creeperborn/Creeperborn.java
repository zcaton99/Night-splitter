package com.sibcraft.creeperborn;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class Creeperborn implements ModInitializer {
    public static final Abilities ABILITIES = new Abilities();
    public static final Guardians GUARDIANS = new Guardians();
    public static final ElementalCreepers CREEPERS = new ElementalCreepers();
    public static final class Config { public boolean naturalCreepers = true; public double elementalChance = .02; public double fruitChance = .002;
        public boolean limitSpecialSpawns = true;
        public int specialSpawnWindowSeconds = 600, specialSpawnRadius = 128;
        public int elementSpawnsPerArea = 4, fruitSpawnsPerArea = 1;
        public int elementSpawnsPerPlayer = 8, fruitSpawnsPerPlayer = 2; }
    private static Config config = new Config();
    public static Config config() { return config; }
    @Override public void onInitialize() {
        NationItems.init();
        CombatNetwork.init();
        PaintedCreation.register();
        BrushNetwork.init();
        MirrorPortalNetwork.init();
        ServerLifecycleEvents.SERVER_STARTING.register(MirrorPortals::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> MirrorPortals.clear());
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) -> MirrorPortals.disconnect(handler.player));
        ServerLifecycleEvents.SERVER_STARTING.register(BrushBook::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> BrushPowers.clear());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> BrushBook.clear());
        SelectionInfo.init();
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((p,level,hand,target,hit)->{if(level instanceof ServerLevel&&CombatNetwork.selection(p)>=4)FormCarry.useSelected(p);return InteractionResult.PASS;});
        ServerLifecycleEvents.SERVER_STARTING.register(FruitClaims::load);
        ServerLifecycleEvents.SERVER_STARTING.register(SpawnBudget::load);
        ServerLifecycleEvents.SERVER_STARTING.register(Nations::load);
        ServerLifecycleEvents.SERVER_STARTING.register(HolyBag::load);
        ServerLifecycleEvents.SERVER_STARTING.register(ThreeHeadedDragon::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SpawnBudget.clear());
        ServerLifecycleEvents.SERVER_STARTING.register(Hearts::load);
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler,sender,server) -> { BrushPowers.recover(handler.player);WildPowers.recover(handler.player);GasPowers.recover(handler.player);ZoanPowers.recover(handler.player);NaturePowers.recover(handler.player);DoorSpace.recover(handler.player); Rubber.recoverFlight(handler.player); Phoenix.recoverFlight(handler.player); Lightning.recoverFlight(handler.player); FruitClaims.reconcile(handler.player);Hearts.join(handler.player);Relics.refreshFruitModels(handler.player); });
        Path path = FabricLoader.getInstance().getConfigDir().resolve("creeperborn.json");
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        try {
            if (Files.exists(path)) config = gson.fromJson(Files.readString(path), Config.class);
            if (config == null || !Double.isFinite(config.elementalChance) || config.elementalChance < 0 || config.elementalChance > 1 || !Double.isFinite(config.fruitChance) || config.fruitChance < 0 || config.fruitChance > 1)
                throw new IllegalArgumentException("elementalChance must be 0–1");
            if (config.specialSpawnWindowSeconds < 1 || config.specialSpawnWindowSeconds > 86400
                || config.specialSpawnRadius < 16 || config.specialSpawnRadius > 512
                || config.elementSpawnsPerArea < 0 || config.elementSpawnsPerArea > 1024
                || config.fruitSpawnsPerArea < 0 || config.fruitSpawnsPerArea > 1024
                || config.elementSpawnsPerPlayer < 0 || config.elementSpawnsPerPlayer > 1024
                || config.fruitSpawnsPerPlayer < 0 || config.fruitSpawnsPerPlayer > 1024)
                throw new IllegalArgumentException("Invalid special spawn budget settings");
            Files.createDirectories(path.getParent()); Files.writeString(path, gson.toJson(config) + "\n");
        } catch (Exception error) { throw new IllegalStateException("Invalid Creeperborn config", error); }
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> { if(entity instanceof net.minecraft.world.entity.item.ItemEntity item)Relics.updateFruitModel(item.getItem()); FruitCreepers.track(entity); CREEPERS.track(entity); GUARDIANS.track(entity);Nations.loaded(entity);ThreeHeadedDragon.loaded(entity); });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> { FruitCreepers.unload(entity); CREEPERS.unload(entity); GUARDIANS.unload(entity); });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {for(var p:server.getPlayerList().getPlayers())FormCarry.cancel(p);HolyBag.save(server);ThreeHeadedDragon.stop(server);WildPowers.clear();GasPowers.clear();TimePowers.clear();ZoanPowers.clear();FlightReconciliation.clear();CelestialPowers.clear();NaturePowers.clear();FireAnimations.clear();WaterAnimations.clear();DoorSpace.clear();Phoenix.clear();Lightning.clear();Dark.clear();Gravity.clear();StringFruit.clear();Paw.clear();Tremor.clear();PairPowers.clear();ClimatePowers.clear();Azure.clear();Op.clear();});
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {Nations.clear();HolyBag.clear();ThreeHeadedDragon.clear(); WildPowers.clear();GasPowers.clear();TimePowers.clear();ZoanPowers.clear();FlightReconciliation.clear();CelestialPowers.clear();NaturePowers.clear(); DoorSpace.clear(); DoorFruit.clear(); Phoenix.clear(); Lightning.clear(); Dark.clear();Gravity.clear();StringFruit.clear();Paw.clear();Tremor.clear();PairPowers.clear();ClimatePowers.clear();Azure.clear();Op.clear(); Hearts.clear();FruitClaims.clear(); WaterRules.clear(); Rubber.clear(); FruitCreepers.clear(); ABILITIES.clear(); Mastery.clear(); CombatNetwork.clear(); GUARDIANS.clear(); CREEPERS.clear(); });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            BrushPowers.tick(server);
            MirrorPortals.tick(server);
            Nations.tick(server);ThreeHeadedDragon.tick(server);if(server.getTickCount()%200==0)HolyBag.save(server);WildPowers.tick(server);GasPowers.tick(server);TimePowers.tick(server);LuffyPowers.tick(server);ZoanPowers.tick(server);DoorSpace.tick(server); CombatNetwork.tick(server); WaterRules.tick(server); ABILITIES.tick(); Rubber.tick(server); Phoenix.tick(server); Lightning.tick(server); Dark.tick(server);Gravity.tick(server);StringFruit.tick(server);Paw.tick(server);Tremor.tick(server);PairPowers.tick(server);ClimatePowers.tick(server);Azure.tick(server);CelestialPowers.tick(server);NaturePowers.tick(server);Op.tick(server);Hearts.tick(server);for(var p:server.getPlayerList().getPlayers())FormCarry.tick(p);
            if (server.getTickCount() % 20 == 0) {Mastery.tick(server);DoorFruit.tick(server);for(var p:server.getPlayerList().getPlayers())Relics.refreshFruitModels(p);}
            if (server.getTickCount() % 10 == 0) { CREEPERS.tick(); GUARDIANS.tick(); }
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity,source,baseDamage,damageTaken,blocked)->{if(entity instanceof Player p&&damageTaken>0){HarmonyMoves.interrupt(p);TimePowers.damaged(p);StringFruit.damaged(p);LuffyPowers.damaged(p);}WildPowers.provoke(entity,source,damageTaken);Azure.kanaboThorns(entity,source,damageTaken);});
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !ABILITIES.rocks.blocks(entity, source));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity,source)->Nations.died(entity));
        ServerLivingEntityEvents.AFTER_DEATH.register(Dark::died);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity,source)->Hearts.died(entity));
        ServerLivingEntityEvents.AFTER_DEATH.register(CREEPERS::died);
        ServerLivingEntityEvents.AFTER_DEATH.register(FruitCreepers::died);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> { if(entity instanceof Player p) FruitClaims.releaseOnDeath(p); });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {FormCarry.cancel(handler.player);ABILITIES.forget(handler.player);HolyBag.save(server); BrushPowers.forget(handler.player);WildPowers.forget(handler.player);GasPowers.forget(handler.player);TimePowers.forget(handler.player);ZoanPowers.forget(handler.player);CelestialPowers.forget(handler.player);NaturePowers.forget(handler.player);FireAnimations.forget(handler.player);WaterAnimations.forget(handler.player); StringFruit.forget(handler.player);Paw.forget(handler.player);Tremor.forget(handler.player);PairPowers.forget(handler.player);ClimatePowers.forget(handler.player);Azure.forget(handler.player);Op.forget(handler.player);Hearts.forget(handler.player);Gravity.forget(handler.player);Dark.forget(handler.player); Lightning.forget(handler.player); Phoenix.forget(handler.player); DoorSpace.forget(handler.player); DoorFruit.forget(handler.player); Rubber.forget(handler.player); WaterRules.forget(handler.player); CombatNetwork.forget(handler.player); });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (!alive && !HolyBag.unlocked(oldPlayer)
                    && (FruitClaims.hasFruit(oldPlayer) || oldPlayer.entityTags().contains("cb_mode_fruit"))) {
                FruitClaims.releaseOnDeath(oldPlayer);
            }
            for (String tag : oldPlayer.entityTags()) if (tag.startsWith("cb_")) newPlayer.addTag(tag);
            Creeperborn.ABILITIES.forget(oldPlayer);
            WaterRules.forget(newPlayer); CombatNetwork.forget(newPlayer);
        });
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player,level,hand,hit)->{
            InteractionResult fruit = useFruit(player, hand);
            if (fruit != InteractionResult.PASS) return fruit;
            ItemStack cube=player.getItemInHand(hand);
            if(Relics.kind(cube).equals("dragon_covenant")||Relics.kind(cube).equals("holy_bag")){if(level instanceof ServerLevel)say(player,Relics.kind(cube).equals("dragon_covenant")?ThreeHeadedDragon.summon(player,cube):HolyBag.consume(player,cube)?"Holy Bag unlocked permanently! G cycles your collection.":"Holy Bag already unlocked.");return InteractionResult.SUCCESS;}
            if(!Relics.kind(cube).equals("op:heart"))return InteractionResult.PASS;
            if(player.isSpectator())return InteractionResult.FAIL;
            if(level instanceof ServerLevel)say(player,Hearts.use(player,cube));
            return InteractionResult.SUCCESS;
        });
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player,level,hand,hit)->{if(!CelestialPowers.spears(player))return InteractionResult.PASS;if(level instanceof ServerLevel)CelestialPowers.basicButtons(player,2);return InteractionResult.SUCCESS;});
        UseItemCallback.EVENT.register((player, level, hand) -> {
            InteractionResult fruit = useFruit(player, hand);
            if (fruit != InteractionResult.PASS) return fruit;
            if(CelestialPowers.spears(player)){if(level instanceof ServerLevel)CelestialPowers.basicButtons(player,2);return InteractionResult.SUCCESS;} ItemStack stack = player.getItemInHand(hand); if(CelestialPowers.lightSword(stack)){if(level instanceof ServerLevel)say(player,CelestialPowers.throwSword(player));return InteractionResult.SUCCESS;} if(Azure.kanabo(stack)){if(level instanceof ServerLevel)say(player,Azure.kanaboSlash(player));return InteractionResult.SUCCESS;} String kind = Relics.kind(stack);
            if (kind.isEmpty()) return InteractionResult.PASS;
            if (player.isSpectator()) return InteractionResult.FAIL;
            if (!(level instanceof ServerLevel)) return InteractionResult.SUCCESS;
            if(StringFruit.locked(player))return InteractionResult.FAIL;
            if(kind.equals("holy_bag")){say(player,HolyBag.consume(player,stack)?"Holy Bag consumed! Fruit collection and mastery now survive death. G cycles collected fruits.":"You already have the Holy Bag unlock.");
            }else if(kind.equals("dragon_covenant")){say(player,ThreeHeadedDragon.summon(player,stack));
            }else if(kind.equals("op:heart")){say(player,Hearts.use(player,stack));
            } else if (kind.startsWith("heart:")) {
                say(player, Progress.consume(player, stack) ? "Element unlocked! "+Mastery.elements(player)+"/4 | elemental strength "+Mastery.elementalPercent(player)+"% — R changes elements; Z/X/C moves."
                    : "You already know this element. Keep the heart for a friend.");
            } else if (kind.equals("trident")) {
                if (player.isShiftKeyDown()) {
                    Element e = Progress.cycle(player); say(player, e == null ? "No elements unlocked." : "Selected " + e.title);
                }
                else say(player, "Use on an adult villager to grant the selected element. Sneak-use to change element.");
            }
            return InteractionResult.SUCCESS;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (player instanceof ServerPlayer serverPlayer && MirrorPortals.interact(serverPlayer, entity))
                return InteractionResult.SUCCESS;
            InteractionResult fruit = useFruit(player, hand);
            if (fruit != InteractionResult.PASS) return fruit;
            InteractionResult caught=ZoanPowers.catchFish(player,hand,entity);if(caught!=InteractionResult.PASS)return caught;
            if(CelestialPowers.spears(player)){if(level instanceof ServerLevel)CelestialPowers.basicButtons(player,2);return InteractionResult.SUCCESS;}
            if(Relics.kind(player.getItemInHand(hand)).equals("op:heart")&&player.isShiftKeyDown()&&entity instanceof net.minecraft.world.entity.LivingEntity target){
                if(level instanceof ServerLevel)say(player,Hearts.giveBack(player,target,player.getItemInHand(hand))?"Heart returned.":"This heart belongs to someone else.");
                return InteractionResult.SUCCESS;
            }
            if (!Relics.kind(player.getItemInHand(hand)).equals("trident")) return InteractionResult.PASS;
            if (!(entity instanceof Villager) && !(entity instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager)) return InteractionResult.PASS;
            if (player.isSpectator()) return InteractionResult.FAIL;
            if (level instanceof ServerLevel) {
                if(entity instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager zombie){
                    Element original=Guardians.element(zombie);
                    boolean cured=GUARDIANS.cure(player,zombie);
                    say(player,cured?(original==null?"Zombie villager cured!":original.title+" guardian restored to its original faction.")
                        :"Curing with the Elemental Trident requires all four unlocked elements.");
                }else if(entity instanceof Villager v){
                    Element e = Progress.selected(player);
                    say(player, e != null && GUARDIANS.assign(player, v, e)
                        ? Nations.converted(player,v,e)
                        : "Requires all four elements, an adult villager, and ownership (or an unclaimed villager).");
                }
            }
            return InteractionResult.SUCCESS;
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            var root = Commands.literal("creeperborn").executes(ctx -> {
                ctx.getSource().sendSuccess(() -> Component.literal("Creeperborn: /creeperborn element earth|water|fire|air; /creeperborn move 1|2|3; /creeperborn cast; /creeperborn status. R changes elements; Z/X/C cast moves."), false);
                return 1;
            });
            root.then(Commands.literal("nations").executes(ctx->{Nations.show(ctx.getSource().getPlayerOrException());return 1;}));
            root.then(Commands.literal("ritual").executes(ctx->{var p=ctx.getSource().getPlayerOrException();chat(p,Nations.ritual(p));return 1;}));
            var nationCommand=Commands.literal("nation");
            for(String action:java.util.List.of("found","start","offer")){
                var command=Commands.literal(action);
                for(Element element:Element.values())command.then(Commands.literal(element.key()).executes(ctx->{var p=ctx.getSource().getPlayerOrException();chat(p,switch(action){case "found"->Nations.found(p,element);case "start"->Nations.start(p,element);default->Nations.offer(p,element);});return 1;}));
                nationCommand.then(command);
            }
            root.then(nationCommand);
            root.then(Commands.literal("reset").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .executes(ctx->{var p=ctx.getSource().getPlayerOrException();PlayerReset.apply(p);chat(p,"Creeperborn reset: elements, fruits, Holy Bag, mastery and power items cleared. Ordinary gear and XP kept.");return 1;})
                .then(Commands.argument("player",net.minecraft.commands.arguments.EntityArgument.player()).executes(ctx->{var p=net.minecraft.commands.arguments.EntityArgument.getPlayer(ctx,"player");PlayerReset.apply(p);ctx.getSource().sendSuccess(()->Component.literal("Creeperborn reset for "+p.getName().getString()+". Ordinary gear and XP kept."),true);return 1;})));
            root.then(Commands.literal("formoff").executes(ctx->{var p=ctx.getSource().getPlayerOrException();FormCarry.cancel(p);chat(p,"Transformation ended.");return 1;}));
            root.then(Commands.literal("testholybag").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.holyBag());return 1;}));
            root.then(Commands.literal("testdragon").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).executes(ctx->{var p=ctx.getSource().getPlayerOrException();if(ThreeHeadedDragon.active())return 0;ThreeHeadedDragon.begin((ServerLevel)p.level(),p.position().add(0,6,24),1);return 1;}));
            root.then(Commands.literal("canceldragon").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).executes(ctx->{ThreeHeadedDragon.dismiss(ctx.getSource().getServer());return 1;}));
            var bagCommand=Commands.literal("bag").executes(ctx->{HolyBag.show(ctx.getSource().getPlayerOrException());return 1;});
            for(String fruit:Dark.FRUITS)bagCommand.then(Commands.literal(fruit).executes(ctx->{var p=ctx.getSource().getPlayerOrException();chat(p,HolyBag.select(p,fruit));return 1;}));
            root.then(bagCommand);
            root.then(Commands.literal("status").executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                String known = Arrays.stream(Element.values()).filter(e -> Progress.unlocked(p, e)).map(e -> e.title).reduce((a,b) -> a + ", " + b).orElse("none");
                Element selected = Progress.selected(p);
                String active=BrushPowers.selected(p)?"Brush-Brush":WildPowers.selected(p)?"Wild-Wild":GasPowers.selected(p)?"Gas-Gas":TimePowers.selected(p)?"Time-Time":!ZoanPowers.current(p).isEmpty()?ZoanPowers.current(p):CelestialPowers.selected(p,"flame")?"Flame-Flame":CelestialPowers.selected(p,"buddha")?"Golden Buddha":CelestialPowers.selected(p,"glint")?"Glint-Glint":CelestialPowers.selected(p,"straw")?"Straw-Straw":NaturePowers.selected(p,"tree")?"Tree Tree":NaturePowers.selected(p,"petal")?"Petal Petal":Azure.selected(p)?"Azure Dragon":ClimatePowers.selected(p,"ice")?"Ice-Ice":ClimatePowers.selected(p,"magma")?"Magma-Magma":PairPowers.selected(p,"love")?"Love-Love":PairPowers.selected(p,"sand")?"Sand-Sand":Tremor.selected(p)?"Tremor":Paw.selected(p)?"Paw-Paw":StringFruit.selected(p)?"String":Gravity.selected(p)?"Gravity":Op.selected(p)?"Op-Op":Dark.selected(p)?"Dark":Lightning.selected(p)?"Lightning":Phoenix.selected(p)?"Phoenix":DoorFruit.selected(p)?"Door-Door":Rubber.selected(p)?"Rubber":selected==null?"none":selected.title;
                chat(p,"Creeperborn 0.1.0-alpha.104 | Active: "+active+" | Mode: "+p.gameMode());
                chat(p,"Elements unlocked: "+known);chat(p,GasPowers.status(p));chat(p,TimePowers.status(p));for(String f:ZoanPowers.FRUITS)chat(p,ZoanPowers.status(p,f));
                if(selected!=null)chat(p,selected.title+" mastery "+Mastery.tier(p,selected)+"/3 | Uses: "+Mastery.uses(p,selected)
                    +" | Active time: "+Mastery.seconds(p,selected)+"s | Power: "+Math.round(EnvironmentPower.strength(p,selected)*100)+"%");
                chat(p,"Elements: "+Mastery.elements(p)+"/4 | strength "+Mastery.elementalPercent(p)+"%"+(Mastery.harmony(p)?" | Harmony":""));chat(p,CelestialPowers.status(p,"glint"));chat(p,CelestialPowers.status(p,"straw"));chat(p,NaturePowers.status(p,"tree"));chat(p,NaturePowers.status(p,"petal"));chat(p,Azure.status(p));chat(p,LuffyPowers.status(p));chat(p,DoorFruit.status(p));chat(p,Phoenix.status(p));chat(p,Lightning.status(p));chat(p,Dark.status(p));chat(p,Op.status(p));chat(p,Gravity.status(p));chat(p,StringFruit.status(p));chat(p,Paw.status(p));chat(p,Tremor.status(p));chat(p,PairPowers.status(p,"love"));chat(p,PairPowers.status(p,"sand"));chat(p,ClimatePowers.status(p,"ice"));chat(p,ClimatePowers.status(p,"magma"));
                chat(p,"Dark claim: "+(FruitClaims.darkAvailable()?"available":FruitClaims.ownsDark(p)?"yours":"another living owner or reserved capture"));
                chat(p,"Lightning claim: "+(FruitClaims.lightningAvailable()?"available":FruitClaims.ownsLightning(p)?"yours":"another living player"));
                chat(p,"Phoenix claim: "+(FruitClaims.phoenixAvailable()?"available":FruitClaims.ownsPhoenix(p)?"yours":"another living player"));
                chat(p,"Door claim: "+(FruitClaims.doorAvailable()?"available":FruitClaims.ownsDoor(p)?"yours":"another living player"));
                chat(p,"Rubber claim: "+(FruitClaims.available()?"available":FruitClaims.owns(p)?"yours":"another living player"));
                chat(p,"All-four mastery: "+(Mastery.harmony(p)?"ON — +15%, water breathing, lava/fire/fall/freezing immunity":"not yet mastered"));
                chat(p,"Water: "+(WaterRules.scuba(p)?"Painted scuba mask":WaterRules.aquatic(p)?"Axolotl swimming and water breathing":WaterRules.mastered(p)?"mastery protection":WaterRules.suppressed(p)?"SINKING — powers disabled":WaterRules.fruitOwner(p)?"fruit weakness applies when submerged":"normal")
                    +" | Eyes submerged: "+WaterRules.submerged(p)+" | Air: "+p.getAirSupply()+"/"+p.getMaxAirSupply());
                if(Progress.unlocked(p,Element.AIR)){
                    long now=p.level().getGameTime();int steps=ABILITIES.airSteps.remaining(p,now);
                    chat(p,steps<0?"Air Step: unlimited (all-four mastery)":"Air Step: "+steps+"/5 | Full refill 3s after last step");
                }
                chat(p,"Controls: R elements, Shift+R backward, G fruit, Z/X/C moves, B combat.");
                return 1;
            }));
            root.then(Commands.literal("cast").executes(ctx -> { ServerPlayer p = ctx.getSource().getPlayerOrException(); say(p, ABILITIES.cast(p)); return 1; }));
            root.then(Commands.literal("move").then(Commands.argument("slot", IntegerArgument.integer(1, 3)).executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException(); int index = IntegerArgument.getInteger(ctx, "slot") - 1;
                ABILITIES.move(p, index); Element e = Progress.selected(p); say(p, "Move " + (index + 1) + (e == null ? "" : ": " + e.moves[index])); return 1;
            })));
            var element = Commands.literal("element");
            for (Element e : Element.values()) element.then(Commands.literal(e.key()).executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException(); say(p, Progress.select(p, e) ? "Selected " + e.title : "Consume this element's heart first."); return 1;
            }));
            root.then(element);
            var use = Commands.literal("use");
            var mastery = Commands.literal("mastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
            for (Element e : Element.values()) {
                use.then(Commands.literal(e.key()).then(Commands.argument("slot", IntegerArgument.integer(1, 3)).executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (!Progress.select(p,e)) { say(p, "Consume the " + e.title + " heart first."); return 0; }
                    ABILITIES.move(p, IntegerArgument.getInteger(ctx, "slot") - 1); say(p, ABILITIES.cast(p)); return 1;
                })));
                mastery.then(Commands.literal(e.key()).then(Commands.argument("tier", IntegerArgument.integer(1, 3)).executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (!Progress.unlocked(p,e)) { say(p, "Consume this heart first."); return 0; }
                    Mastery.grant(p, e, IntegerArgument.getInteger(ctx, "tier")); say(p, e.title + " testing mastery set to " + Mastery.tier(p,e)); return 1;
                })));
            }
            root.then(use); root.then(mastery);
            root.then(Commands.literal("guardpost").executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException(); Villager v = nearestOwned(p);
                if (v == null) { say(p, "Stand within six blocks of one of your guardians."); return 0; }
                GUARDIANS.post(v, p.blockPosition()); say(p, "Nearest guardian's post set to your position."); return 1;
            }));
            root.then(Commands.literal("release").executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException(); Villager v = nearestOwned(p);
                if (v == null) return 0; GUARDIANS.release(p, v); say(p, "Guardian released; vanilla villager routines continue."); return 1;
            }));
            var test = Commands.literal("testcreeper").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
            var hearts = Commands.literal("testheart").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
            for (Element e : Element.values()) {
                test.then(Commands.literal(e.key()).executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException(); ServerLevel level = (ServerLevel)p.level();
                    Creeper c = EntityTypes.CREEPER.create(level, EntitySpawnReason.COMMAND); if (c == null) return 0;
                    c.snapTo(p.getX() + 5, p.getY(), p.getZ()); CREEPERS.assign(c, e);
                    if (!level.noCollision(c, c.getBoundingBox()) || !level.addFreshEntity(c)) { CREEPERS.unload(c); say(p, "No clear spawn space five blocks east."); return 0; }
                    say(p, e.title + " test creeper spawned five blocks east. Kill it before it explodes to collect its heart."); return 1;
                }));
                hearts.then(Commands.literal(e.key()).executes(ctx -> { Progress.give(ctx.getSource().getPlayerOrException(), Relics.heart(e)); return 1; }));
            }
            root.then(Commands.literal("door").then(Commands.literal("exit").executes(ctx->{say(ctx.getSource().getPlayerOrException(),DoorSpace.exit(ctx.getSource().getPlayerOrException()));return 1;})));
            root.then(Commands.literal("doormastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{
                    ServerPlayer p=ctx.getSource().getPlayerOrException();if(!DoorFruit.unlocked(p))return 0;
                    DoorFruit.grant(p,IntegerArgument.getInteger(ctx,"tier"));say(p,DoorFruit.status(p));return 1;
                })));
            root.then(Commands.literal("sharedfruits")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal("Shared fruit testing is "
                        + (FruitClaims.sharedFruitTesting() ? "on." : "off.")), false);
                    return 1;
                })
                .then(Commands.literal("on").executes(ctx -> {
                    FruitClaims.setSharedFruitTesting(true);
                    ctx.getSource().sendSuccess(() -> Component.literal("Shared fruit testing is on. Multiple players can eat the same fruit."), true);
                    return 1;
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    FruitClaims.setSharedFruitTesting(false);
                    ctx.getSource().sendSuccess(() -> Component.literal("Shared fruit testing is off. Existing fruit powers are kept. New duplicate claims are blocked."), true);
                    return 1;
                })));
            root.then(Commands.literal("testfruit").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .executes(ctx -> { chat(ctx.getSource().getPlayerOrException(),"Usage: /creeperborn testfruit rubber|door|phoenix|lightning|dark|op|gravity|string|paw|tremor|love|sand|ice|magma|azure|tree|petal|glint|straw|brush"); return 0; })
                .then(Commands.literal("fox").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.zoanFruit("fox"));return 1;}))
                .then(Commands.literal("brush").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.brushFruit());return 1;}))
                .then(Commands.literal("wild").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.wildFruit());return 1;}))
                .then(Commands.literal("gas").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.gasFruit());return 1;}))
                .then(Commands.literal("time").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.timeFruit());return 1;}))
                .then(Commands.literal("axolotl").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.zoanFruit("axolotl"));return 1;}))
                .then(Commands.literal("flame").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.celestialFruit("flame"));return 1;}))
                .then(Commands.literal("buddha").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.celestialFruit("buddha"));return 1;}))
                .then(Commands.literal("glint").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.celestialFruit("glint"));return 1;}))
                .then(Commands.literal("straw").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.celestialFruit("straw"));return 1;}))
                .then(Commands.literal("tree").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.natureFruit("tree"));return 1;}))
                .then(Commands.literal("petal").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.natureFruit("petal"));return 1;}))
                .then(Commands.literal("azure").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.azureFruit());return 1;}))
                .then(Commands.literal("ice").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.iceFruit());return 1;}))
                .then(Commands.literal("magma").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.magmaFruit());return 1;}))
                .then(Commands.literal("love").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.loveFruit());return 1;}))
                .then(Commands.literal("sand").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.sandFruit());return 1;}))
                .then(Commands.literal("tremor").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.tremorFruit());return 1;}))
                .then(Commands.literal("paw").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.pawFruit());return 1;}))
                .then(Commands.literal("string").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.stringFruit());return 1;}))
                .then(Commands.literal("gravity").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.gravityFruit());return 1;}))
                .then(Commands.literal("op").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.opFruit());return 1;}))
                .then(Commands.literal("rubber").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.fruit());return 1;}))
                .then(Commands.literal("door").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.doorFruit());return 1;}))
                .then(Commands.literal("phoenix").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.phoenixFruit());return 1;}))
                .then(Commands.literal("lightning").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.lightningFruit());return 1;}))
                .then(Commands.literal("dark").executes(ctx->{Progress.give(ctx.getSource().getPlayerOrException(),Relics.darkFruit());return 1;})));
            root.then(Commands.literal("lightningmastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{
                    var p=ctx.getSource().getPlayerOrException();if(!Lightning.unlocked(p))return 0;
                    Lightning.grant(p,IntegerArgument.getInteger(ctx,"tier"));chat(p,Lightning.status(p));return 1;
                })));
            root.then(Commands.literal("phoenixmastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{
                    var p=ctx.getSource().getPlayerOrException();if(!Phoenix.unlocked(p))return 0;
                    Phoenix.grant(p,IntegerArgument.getInteger(ctx,"tier"));say(p,Phoenix.status(p));return 1;
                })));
            for(String fruit:Dark.FRUITS){
                if(java.util.Set.of("gas","time","rubber","wild","brush").contains(fruit))root.then(Commands.literal(fruit+"mastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{var player=ctx.getSource().getPlayerOrException();if(!FruitClaims.owns(player, fruit)){chat(player,"Eat the "+fruit+" Creeper fruit first.");return 0;}Dark.grantFruit(player,fruit,IntegerArgument.getInteger(ctx,"tier"));chat(player,fruit+" mastery set to tier "+IntegerArgument.getInteger(ctx,"tier"));return 1;})));
            }
            root.then(Commands.literal("fruitmastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx -> {
                    ServerPlayer p=ctx.getSource().getPlayerOrException();int tier=IntegerArgument.getInteger(ctx,"tier");
                    if(BrushPowers.unlocked(p)){BrushPowers.grant(p,tier);chat(p,BrushPowers.status(p));}
                    else if(WildPowers.unlocked(p)){WildPowers.grant(p,tier);chat(p,WildPowers.status(p));}
                    else if(GasPowers.unlocked(p)){GasPowers.grant(p,tier);chat(p,GasPowers.status(p));}
                    else if(TimePowers.unlocked(p)){TimePowers.grant(p,tier);chat(p,TimePowers.status(p));}
                    else if(ZoanPowers.owns(p)){String f=ZoanPowers.owned(p);ZoanPowers.grant(p,f,tier);chat(p,ZoanPowers.status(p,f));}
                    else if(CelestialPowers.unlocked(p,"flame")||CelestialPowers.unlocked(p,"buddha")||CelestialPowers.unlocked(p,"glint")||CelestialPowers.unlocked(p,"straw")){String f=CelestialPowers.unlocked(p,"flame")?"flame":CelestialPowers.unlocked(p,"buddha")?"buddha":CelestialPowers.unlocked(p,"glint")?"glint":"straw";CelestialPowers.grant(p,f,tier);chat(p,CelestialPowers.status(p,f));}
                    else if(NaturePowers.unlocked(p,"tree")||NaturePowers.unlocked(p,"petal")){String f=NaturePowers.unlocked(p,"tree")?"tree":"petal";NaturePowers.grant(p,f,tier);chat(p,NaturePowers.status(p,f));}
                    else if(Dark.unlocked(p)){Dark.grantFruit(p,Dark.choice(p),tier);chat(p,Dark.status(p));}
                    else if(Azure.unlocked(p)){Azure.grant(p,tier);chat(p,CelestialPowers.status(p,"glint"));chat(p,CelestialPowers.status(p,"straw"));chat(p,NaturePowers.status(p,"tree"));chat(p,NaturePowers.status(p,"petal"));chat(p,Azure.status(p));}
                    else if(ClimatePowers.unlocked(p,"ice")){ClimatePowers.grant(p,"ice",tier);chat(p,ClimatePowers.status(p,"ice"));}
                    else if(ClimatePowers.unlocked(p,"magma")){ClimatePowers.grant(p,"magma",tier);chat(p,ClimatePowers.status(p,"magma"));}
                    else if(PairPowers.unlocked(p,"love")){PairPowers.grant(p,"love",tier);chat(p,PairPowers.status(p,"love"));}
                    else if(PairPowers.unlocked(p,"sand")){PairPowers.grant(p,"sand",tier);chat(p,PairPowers.status(p,"sand"));chat(p,ClimatePowers.status(p,"ice"));chat(p,ClimatePowers.status(p,"magma"));}
                    else if(Tremor.unlocked(p)){Tremor.grant(p,tier);chat(p,Tremor.status(p));chat(p,PairPowers.status(p,"love"));chat(p,PairPowers.status(p,"sand"));chat(p,ClimatePowers.status(p,"ice"));chat(p,ClimatePowers.status(p,"magma"));}
                    else if(Paw.unlocked(p)){Paw.grant(p,tier);chat(p,Paw.status(p));chat(p,Tremor.status(p));chat(p,PairPowers.status(p,"love"));chat(p,PairPowers.status(p,"sand"));chat(p,ClimatePowers.status(p,"ice"));chat(p,ClimatePowers.status(p,"magma"));}
                    else if(StringFruit.unlocked(p)){StringFruit.grant(p,tier);chat(p,StringFruit.status(p));chat(p,Paw.status(p));chat(p,Tremor.status(p));chat(p,PairPowers.status(p,"love"));chat(p,PairPowers.status(p,"sand"));chat(p,ClimatePowers.status(p,"ice"));chat(p,ClimatePowers.status(p,"magma"));}
                    else if(Gravity.unlocked(p)){Gravity.grant(p,tier);chat(p,Gravity.status(p));chat(p,StringFruit.status(p));chat(p,Paw.status(p));chat(p,Tremor.status(p));chat(p,PairPowers.status(p,"love"));chat(p,PairPowers.status(p,"sand"));chat(p,ClimatePowers.status(p,"ice"));chat(p,ClimatePowers.status(p,"magma"));}
                    else if(Op.unlocked(p)){Op.grant(p,tier);chat(p,Op.status(p));}
                    else if(Lightning.unlocked(p)){Lightning.grant(p,tier);chat(p,Lightning.status(p));}
                    else if(Phoenix.unlocked(p)){Phoenix.grant(p,tier);chat(p,Phoenix.status(p));}
                    else if(DoorFruit.unlocked(p)){DoorFruit.grant(p,tier);chat(p,DoorFruit.status(p));}
                    else if(Rubber.unlocked(p)){Rubber.grant(p,tier);chat(p,LuffyPowers.status(p));}
                    else {chat(p,"Eat a Devil Fruit first; fruitmastery changes the fruit you own.");return 0;}
                    return 1;
                })));
            root.then(Commands.literal("fruit").executes(ctx -> {
                ServerPlayer p=ctx.getSource().getPlayerOrException();if(!BrushPowers.unlocked(p)&&!WildPowers.unlocked(p)&&!GasPowers.unlocked(p)&&!TimePowers.unlocked(p)&&!ZoanPowers.owns(p)&&!CelestialPowers.unlocked(p,"flame")&&!CelestialPowers.unlocked(p,"buddha")&&!CelestialPowers.unlocked(p,"glint")&&!CelestialPowers.unlocked(p,"straw")&&!NaturePowers.unlocked(p,"tree")&&!NaturePowers.unlocked(p,"petal")&&!Azure.unlocked(p)&&!Rubber.unlocked(p)&&!DoorFruit.unlocked(p)&&!Phoenix.unlocked(p)&&!Lightning.unlocked(p)&&!Dark.unlocked(p)&&!Op.unlocked(p)&&!Gravity.unlocked(p)&&!StringFruit.unlocked(p)&&!Paw.unlocked(p)&&!Tremor.unlocked(p)&&!PairPowers.unlocked(p,"love")&&!PairPowers.unlocked(p,"sand")&&!ClimatePowers.unlocked(p,"ice")&&!ClimatePowers.unlocked(p,"magma"))return 0;
                p.addTag("cb_mode_fruit");say(p,BrushPowers.unlocked(p)?BrushPowers.status(p):WildPowers.unlocked(p)?WildPowers.status(p):GasPowers.unlocked(p)?GasPowers.status(p):TimePowers.unlocked(p)?TimePowers.status(p):ZoanPowers.owns(p)?ZoanPowers.status(p,ZoanPowers.owned(p)):CelestialPowers.unlocked(p,"flame")?CelestialPowers.status(p,"flame"):CelestialPowers.unlocked(p,"buddha")?CelestialPowers.status(p,"buddha"):CelestialPowers.unlocked(p,"glint")?CelestialPowers.status(p,"glint"):CelestialPowers.unlocked(p,"straw")?CelestialPowers.status(p,"straw"):NaturePowers.unlocked(p,"tree")?NaturePowers.status(p,"tree"):NaturePowers.unlocked(p,"petal")?NaturePowers.status(p,"petal"):Dark.unlocked(p)?Dark.status(p):Azure.unlocked(p)?Azure.status(p):ClimatePowers.unlocked(p,"ice")?ClimatePowers.status(p,"ice"):ClimatePowers.unlocked(p,"magma")?ClimatePowers.status(p,"magma"):PairPowers.unlocked(p,"love")?PairPowers.status(p,"love"):PairPowers.unlocked(p,"sand")?PairPowers.status(p,"sand"):Tremor.unlocked(p)?Tremor.status(p):Paw.unlocked(p)?Paw.status(p):StringFruit.unlocked(p)?StringFruit.status(p):Gravity.unlocked(p)?Gravity.status(p):Op.unlocked(p)?Op.status(p):Lightning.unlocked(p)?Lightning.status(p):Phoenix.unlocked(p)?Phoenix.status(p):DoorFruit.unlocked(p)?DoorFruit.status(p):LuffyPowers.status(p));return 1;
            }));
            test.then(Commands.literal("rubber").executes(ctx -> {
                ServerPlayer p=ctx.getSource().getPlayerOrException();ServerLevel level=(ServerLevel)p.level();
                Creeper c=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);if(c==null)return 0;
                c.snapTo(p.getX()+5,p.getY(),p.getZ());FruitCreepers.assign(c);
                if(!level.noCollision(c,c.getBoundingBox())||!level.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;
            }));
            test.then(Commands.literal("door").executes(ctx->{
                ServerPlayer p=ctx.getSource().getPlayerOrException();ServerLevel level=(ServerLevel)p.level();
                Creeper c=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);if(c==null)return 0;
                c.snapTo(p.getX()+5,p.getY(),p.getZ());FruitCreepers.assignDoor(c);
                if(!level.noCollision(c,c.getBoundingBox())||!level.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;
            }));
            test.then(Commands.literal("phoenix").executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();var level=(ServerLevel)p.level();
                Creeper c=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);if(c==null)return 0;
                c.snapTo(p.getX()+5,p.getY(),p.getZ());FruitCreepers.assignPhoenix(c);
                if(!level.noCollision(c,c.getBoundingBox())||!level.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;
            }));
            test.then(Commands.literal("lightning").executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();var level=(ServerLevel)p.level();
                Creeper c=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);if(c==null)return 0;
                c.snapTo(p.getX()+5,p.getY(),p.getZ());FruitCreepers.assignLightning(c);
                if(!level.noCollision(c,c.getBoundingBox())||!level.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;
            }));
            test.then(Commands.literal("dark").executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();var level=(ServerLevel)p.level();
                Creeper c=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);if(c==null)return 0;
                c.snapTo(p.getX()+5,p.getY(),p.getZ());FruitCreepers.assignDark(c);
                if(!level.noCollision(c,c.getBoundingBox())||!level.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;
            }));
            var dark=Commands.literal("dark").executes(ctx->{for(var capture:Dark.captures(ctx.getSource().getPlayerOrException()))Dark.show(ctx.getSource().getPlayerOrException(),capture);return 1;});
            dark.then(Commands.literal("captures").executes(ctx->{for(var capture:Dark.captures(ctx.getSource().getPlayerOrException()))Dark.show(ctx.getSource().getPlayerOrException(),capture);return 1;}));
            for(String action:new String[]{"eat","materialize"})dark.then(Commands.literal(action)
                .executes(ctx->{chat(ctx.getSource().getPlayerOrException(),Dark.decide(ctx.getSource().getPlayerOrException(),"",action.equals("eat")));return 1;})
                .then(Commands.argument("token",StringArgument.word()).executes(ctx->{chat(ctx.getSource().getPlayerOrException(),Dark.decide(ctx.getSource().getPlayerOrException(),StringArgument.getString(ctx,"token"),action.equals("eat")));return 1;})));
            root.then(dark);
            root.then(Commands.literal("darkmastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{var p=ctx.getSource().getPlayerOrException();if(!Dark.unlocked(p))return 0;Dark.grant(p,IntegerArgument.getInteger(ctx,"tier"));chat(p,Dark.status(p));return 1;})));
            test.then(Commands.literal("op").executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();var level=(ServerLevel)p.level();
                Creeper c=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);if(c==null)return 0;
                c.snapTo(p.getX()+5,p.getY(),p.getZ());FruitCreepers.assignOp(c);
                if(!level.noCollision(c,c.getBoundingBox())||!level.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;
            }));
            root.then(Commands.literal("opmastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{var p=ctx.getSource().getPlayerOrException();if(!Op.unlocked(p))return 0;Op.grant(p,IntegerArgument.getInteger(ctx,"tier"));chat(p,Op.status(p));return 1;})));
            test.then(Commands.literal("gravity").executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();var level=(ServerLevel)p.level();
                Creeper c=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);if(c==null)return 0;
                c.snapTo(p.getX()+5,p.getY(),p.getZ());FruitCreepers.assignGravity(c);
                if(!level.noCollision(c,c.getBoundingBox())||!level.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;
            }));
            root.then(Commands.literal("gravitymastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{var p=ctx.getSource().getPlayerOrException();if(!Gravity.unlocked(p))return 0;Gravity.grant(p,IntegerArgument.getInteger(ctx,"tier"));chat(p,Gravity.status(p));chat(p,StringFruit.status(p));chat(p,Paw.status(p));chat(p,Tremor.status(p));chat(p,PairPowers.status(p,"love"));chat(p,PairPowers.status(p,"sand"));chat(p,ClimatePowers.status(p,"ice"));chat(p,ClimatePowers.status(p,"magma"));return 1;})));
            test.then(Commands.literal("string").executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();var level=(ServerLevel)p.level();
                Creeper c=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);if(c==null)return 0;
                c.snapTo(p.getX()+5,p.getY(),p.getZ());FruitCreepers.assignString(c);
                if(!level.noCollision(c,c.getBoundingBox())||!level.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;
            }));
            root.then(Commands.literal("stringmastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{var p=ctx.getSource().getPlayerOrException();if(!StringFruit.unlocked(p))return 0;StringFruit.grant(p,IntegerArgument.getInteger(ctx,"tier"));chat(p,StringFruit.status(p));chat(p,Paw.status(p));chat(p,Tremor.status(p));chat(p,PairPowers.status(p,"love"));chat(p,PairPowers.status(p,"sand"));chat(p,ClimatePowers.status(p,"ice"));chat(p,ClimatePowers.status(p,"magma"));return 1;})));
            for(String f:java.util.List.of("glint","straw","flame","buddha")){
                root.then(Commands.literal(f+"mastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{var p=ctx.getSource().getPlayerOrException();if(!CelestialPowers.unlocked(p,f))return 0;CelestialPowers.grant(p,f,IntegerArgument.getInteger(ctx,"tier"));chat(p,CelestialPowers.status(p,f));return 1;})));
                test.then(Commands.literal(f).executes(ctx->{var p=ctx.getSource().getPlayerOrException();var c=EntityTypes.CREEPER.create(p.level(),EntitySpawnReason.COMMAND);c.snapTo(p.getX()+3,p.getY(),p.getZ());FruitCreepers.assignCelestial(c,f);p.level().addFreshEntity(c);return 1;}));
            }
            for(String f:java.util.List.of("tree","petal")){
                root.then(Commands.literal(f+"mastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{var p=ctx.getSource().getPlayerOrException();if(!NaturePowers.unlocked(p,f))return 0;NaturePowers.grant(p,f,IntegerArgument.getInteger(ctx,"tier"));chat(p,NaturePowers.status(p,f));return 1;})));
                test.then(Commands.literal(f).executes(ctx->{var p=ctx.getSource().getPlayerOrException();var level=(ServerLevel)p.level();Creeper c=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);if(c==null)return 0;c.snapTo(p.getX()+5,p.getY(),p.getZ());FruitCreepers.assignNature(c,f);if(!level.noCollision(c,c.getBoundingBox())||!level.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;}));
            }
            root.then(Commands.literal("azuremastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{var p=ctx.getSource().getPlayerOrException();if(!Azure.unlocked(p))return 0;Azure.grant(p,IntegerArgument.getInteger(ctx,"tier"));chat(p,CelestialPowers.status(p,"glint"));chat(p,CelestialPowers.status(p,"straw"));chat(p,NaturePowers.status(p,"tree"));chat(p,NaturePowers.status(p,"petal"));chat(p,Azure.status(p));return 1;})));
            test.then(Commands.literal("azure").executes(ctx->{var p=ctx.getSource().getPlayerOrException();var l=(ServerLevel)p.level();var c=EntityTypes.CREEPER.create(l,EntitySpawnReason.COMMAND);if(c==null)return 0;c.snapTo(p.getX()+5,p.getY(),p.getZ());FruitCreepers.assignAzure(c);if(!l.noCollision(c,c.getBoundingBox())||!l.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;}));
            for(String f:java.util.List.of("ice","magma")){
                test.then(Commands.literal(f).executes(ctx->{var p=ctx.getSource().getPlayerOrException();var level=(ServerLevel)p.level();Creeper c=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);if(c==null)return 0;c.snapTo(p.getX()+5,p.getY(),p.getZ());if(f.equals("ice"))FruitCreepers.assignIce(c);else FruitCreepers.assignMagma(c);if(!level.noCollision(c,c.getBoundingBox())||!level.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;}));
                root.then(Commands.literal(f+"mastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{var p=ctx.getSource().getPlayerOrException();if(!ClimatePowers.unlocked(p,f))return 0;ClimatePowers.grant(p,f,IntegerArgument.getInteger(ctx,"tier"));chat(p,ClimatePowers.status(p,f));return 1;})));
            }
            for(String f:java.util.List.of("love","sand")){
                test.then(Commands.literal(f).executes(ctx->{var p=ctx.getSource().getPlayerOrException();var level=(ServerLevel)p.level();Creeper c=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);if(c==null)return 0;c.snapTo(p.getX()+5,p.getY(),p.getZ());if(f.equals("love"))FruitCreepers.assignLove(c);else FruitCreepers.assignSand(c);if(!level.noCollision(c,c.getBoundingBox())||!level.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;}));
                root.then(Commands.literal(f+"mastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{var p=ctx.getSource().getPlayerOrException();if(!PairPowers.unlocked(p,f))return 0;PairPowers.grant(p,f,IntegerArgument.getInteger(ctx,"tier"));chat(p,PairPowers.status(p,f));return 1;})));
            }
            test.then(Commands.literal("tremor").executes(ctx->{var p=ctx.getSource().getPlayerOrException();var level=(ServerLevel)p.level();Creeper c=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);if(c==null)return 0;c.snapTo(p.getX()+5,p.getY(),p.getZ());FruitCreepers.assignTremor(c);if(!level.noCollision(c,c.getBoundingBox())||!level.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;}));
            root.then(Commands.literal("tremormastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{var p=ctx.getSource().getPlayerOrException();if(!Tremor.unlocked(p))return 0;Tremor.grant(p,IntegerArgument.getInteger(ctx,"tier"));chat(p,Tremor.status(p));chat(p,PairPowers.status(p,"love"));chat(p,PairPowers.status(p,"sand"));chat(p,ClimatePowers.status(p,"ice"));chat(p,ClimatePowers.status(p,"magma"));return 1;})));
            test.then(Commands.literal("paw").executes(ctx->{var p=ctx.getSource().getPlayerOrException();var level=(ServerLevel)p.level();Creeper c=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);if(c==null)return 0;c.snapTo(p.getX()+5,p.getY(),p.getZ());FruitCreepers.assignPaw(c);if(!level.noCollision(c,c.getBoundingBox())||!level.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;}));
            root.then(Commands.literal("pawmastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{var p=ctx.getSource().getPlayerOrException();if(!Paw.unlocked(p))return 0;Paw.grant(p,IntegerArgument.getInteger(ctx,"tier"));chat(p,Paw.status(p));chat(p,Tremor.status(p));chat(p,PairPowers.status(p,"love"));chat(p,PairPowers.status(p,"sand"));chat(p,ClimatePowers.status(p,"ice"));chat(p,ClimatePowers.status(p,"magma"));return 1;})));
            for(String f:ZoanPowers.FRUITS){
                root.then(Commands.literal(f+"mastery").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)).then(Commands.argument("tier",IntegerArgument.integer(1,3)).executes(ctx->{var p=ctx.getSource().getPlayerOrException();if(!ZoanPowers.unlocked(p,f))return 0;ZoanPowers.grant(p,f,IntegerArgument.getInteger(ctx,"tier"));chat(p,ZoanPowers.status(p,f));return 1;})));
                test.then(Commands.literal(f).executes(ctx->{var p=ctx.getSource().getPlayerOrException();var c=EntityTypes.CREEPER.create(p.level(),EntitySpawnReason.COMMAND);if(c==null)return 0;c.snapTo(p.getX()+5,p.getY(),p.getZ());FruitCreepers.assignZoan(c,f);if(!p.level().noCollision(c,c.getBoundingBox())||!p.level().addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;}));
            }
            test.then(Commands.literal("brush").executes(ctx->{var p=ctx.getSource().getPlayerOrException();var level=(ServerLevel)p.level();var c=EntityTypes.CREEPER.create(level,EntitySpawnReason.COMMAND);if(c==null)return 0;c.snapTo(p.getX()+5,p.getY(),p.getZ());FruitCreepers.assignBrush(c);if(!level.noCollision(c,c.getBoundingBox())||!level.addFreshEntity(c)){FruitCreepers.unload(c);return 0;}return 1;}));
            root.then(test); root.then(hearts); dispatcher.register(root);
        });
    }
    private static Villager nearestOwned(Player p) {
        return p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(6)).stream()
            .filter(v -> v.isAlive() && Guardians.owns(p, v) && p.hasLineOfSight(v))
            .min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
    }
    private static void chat(Player p,String message){p.sendSystemMessage(Component.literal(message));}
    private static InteractionResult useFruit(Player player, net.minecraft.world.InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        String kind = Relics.kind(stack);
        if (!kind.startsWith("fruit:")) return InteractionResult.PASS;
        if (player.isSpectator()) return InteractionResult.FAIL;
        if (!(player.level() instanceof ServerLevel)) return InteractionResult.SUCCESS;
        if (StringFruit.locked(player)) return InteractionResult.FAIL;

        String problem = FruitClaims.claimProblem(player, stack, kind.substring(6));
        if (!problem.isEmpty()) {
            say(player, problem);
            return InteractionResult.SUCCESS;
        }

        if(kind.equals("fruit:brush")){say(player,BrushPowers.consume(player,stack)?BrushPowers.status(player):"Fruit slot full, or Brush-Brush already claimed.");
        }else if(kind.equals("fruit:wild")){say(player,WildPowers.consume(player,stack)?WildPowers.status(player):"Fruit slot full, or Wild-Wild already claimed.");
        }else if(kind.equals("fruit:gas")){say(player,GasPowers.consume(player,stack)?GasPowers.status(player):"Fruit slot full, or Gas-Gas already claimed.");
        }else if(kind.equals("fruit:time")){say(player,TimePowers.consume(player,stack)?TimePowers.status(player):"Fruit slot full, or Time-Time already claimed.");
        }else if(kind.equals("fruit:fox")||kind.equals("fruit:axolotl")){String f=kind.substring(6);say(player,ZoanPowers.consume(player,stack,f)?ZoanPowers.status(player,f):"Fruit slot full, or fruit already claimed.");
        }else if(kind.equals("fruit:glint")||kind.equals("fruit:straw")||kind.equals("fruit:flame")||kind.equals("fruit:buddha")){String f=kind.substring(6);say(player,CelestialPowers.consume(player,stack,f)?CelestialPowers.status(player,f):"Fruit slot full, or fruit already claimed.");
        }else if(kind.equals("fruit:tree")||kind.equals("fruit:petal")){String f=kind.substring(6);say(player,NaturePowers.consume(player,stack,f)?NaturePowers.status(player,f):"Fruit slot full, or fruit already claimed.");
        }else if(kind.equals("fruit:azure")){say(player,Azure.consume(player,stack)?Azure.status(player):"Fruit slot full, or Azure already claimed.");
        }else if(kind.equals("fruit:ice")||kind.equals("fruit:magma")){String f=kind.substring(6);say(player,ClimatePowers.consume(player,stack,f)?ClimatePowers.status(player,f):"Fruit slot full, or fruit already claimed.");
        }else if(kind.equals("fruit:love")||kind.equals("fruit:sand")){String f=kind.substring(6);say(player,PairPowers.consume(player,stack,f)?PairPowers.status(player,f):"Fruit slot full, or fruit already claimed.");
        }else if(kind.equals("fruit:tremor")){say(player,Tremor.consume(player,stack)?Tremor.status(player):"Fruit slot full, or Tremor already claimed.");
        }else if(kind.equals("fruit:paw")){say(player,Paw.consume(player,stack)?"Paw-Paw unlocked! G selects fruit; Z Cannon/Shock, X Step/Launch, C Guard/Pain Bubble.":"Fruit slot full, or Paw is already claimed.");
        }else if(kind.equals("fruit:string")){say(player,StringFruit.consume(player,stack)?"String unlocked! G selects fruit; Z Slash/Whip, X Glide/Parasite, C Knight/Birdcage.":"Fruit slot full, or String is already claimed.");
        }else if(kind.equals("fruit:gravity")){say(player,Gravity.consume(player,stack)?"Gravity unlocked! G selects fruit; Z Press/Wave, X Levitate/Rock Ride, C Guard/Meteor.":"Fruit slot full, or Gravity is already claimed.");
        }else if(kind.equals("fruit:op")){say(player,Op.consume(player,stack)?"Op-Op unlocked! G selects fruit; Z Gamma Knife/ROOM; X Shock/Heart; C Shambles/Takt.":"Fruit slot full, or Op-Op is already claimed.");
        }else if(kind.equals("fruit:dark")){
            say(player,Dark.consume(player,stack)?"Dark unlocked! G selects fruit; Z Vortex/Grasp; X Mantle/Liberation; C Surge/Void Collapse.":"Dark may already be claimed, or both fruit slots are full.");
        }else if(kind.equals("fruit:lightning")){
            say(player,Lightning.consume(player,stack)?"Lightning unlocked! G selects fruit; tap Z bolt, hold Z eight seconds Judgment; X electric movement, tap C Static Field, hold C Storm Form.":"Fruit slot full, or Lightning is already claimed.");
        }else if(kind.equals("fruit:phoenix")){
            say(player,Phoenix.consume(player,stack)?"Phoenix unlocked! G selects fruit; Z attacks, X wings, hold X form, tap C healing circle; hold C ally blessing.":"Fruit slot full, or Phoenix is already claimed.");
        }else if(kind.equals("fruit:door")){
            say(player,DoorFruit.consume(player,stack)?"Door-Door unlocked! G selects fruit, Z opens a passage.":"Fruit slot full, or this fruit is already claimed.");
        } else if (kind.equals("fruit:rubber")) {
            say(player, Rubber.consume(player,stack) ? LuffyPowers.status(player) : "Fruit slot full, or Rubber is already claimed.");
        }
        return InteractionResult.SUCCESS;
    }

    public static void say(Player p, String message) { SelectionInfo.toast(p,message); }
}




