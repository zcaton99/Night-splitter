package com.sibcraft.creeperborn;

import com.google.gson.Gson;
import java.nio.file.*;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.entity.player.Player;

/** World fruit claims, including offline owners and additional claims made during shared fruit testing. */
public final class FruitClaims {
    private record Data(String rubberOwner,String doorOwner,String phoenixOwner,String lightningOwner,String darkOwner,String opOwner,String gravityOwner,String stringOwner,String pawOwner,String tremorOwner,String loveOwner,String sandOwner,String iceOwner,String magmaOwner,String azureOwner,String treeOwner,String petalOwner,String glintOwner,String strawOwner,String flameOwner,String buddhaOwner,String foxOwner,String axolotlOwner,String timeOwner,String gasOwner,String wildOwner,String brushOwner,boolean sharedFruitTesting,Map<String,Set<UUID>> sharedOwners){}
    private static UUID rubberOwner,doorOwner,phoenixOwner,lightningOwner,darkOwner,opOwner,gravityOwner,stringOwner,pawOwner,tremorOwner,loveOwner,sandOwner,iceOwner,magmaOwner,azureOwner,treeOwner,petalOwner,glintOwner,strawOwner,flameOwner,buddhaOwner,foxOwner,axolotlOwner,timeOwner,gasOwner,wildOwner,brushOwner;
    private static Path path;
    private static boolean sharedFruitTesting;
    private static Map<String, Set<UUID>> sharedOwners = Map.of();
    private FruitClaims(){}
    public static void load(MinecraftServer server){
        clear();
        path=server.getWorldPath(LevelResource.ROOT).resolve("creeperborn-fruits.json");
        try {
            if(Files.exists(path)){
                Data data=new Gson().fromJson(Files.readString(path),Data.class);
                if (data == null) return;
                sharedFruitTesting = data.sharedFruitTesting();
                if (data.sharedOwners() != null) sharedOwners = data.sharedOwners();
                if(data.rubberOwner()!=null)rubberOwner=UUID.fromString(data.rubberOwner());
                if(data!=null&&data.doorOwner()!=null)doorOwner=UUID.fromString(data.doorOwner());
                if(data!=null&&data.phoenixOwner()!=null)phoenixOwner=UUID.fromString(data.phoenixOwner());
                if(data!=null&&data.lightningOwner()!=null)lightningOwner=UUID.fromString(data.lightningOwner());
                if(data!=null&&data.darkOwner()!=null)darkOwner=UUID.fromString(data.darkOwner());
                if(data!=null&&data.opOwner()!=null)opOwner=UUID.fromString(data.opOwner());
                if(data!=null&&data.iceOwner()!=null)iceOwner=UUID.fromString(data.iceOwner());
                if(data!=null&&data.azureOwner()!=null)azureOwner=UUID.fromString(data.azureOwner());
                if(data!=null&&data.flameOwner()!=null)flameOwner=UUID.fromString(data.flameOwner());if(data!=null&&data.buddhaOwner()!=null)buddhaOwner=UUID.fromString(data.buddhaOwner());
                if(data!=null&&data.brushOwner()!=null)brushOwner=UUID.fromString(data.brushOwner());
                if(data!=null&&data.wildOwner()!=null)wildOwner=UUID.fromString(data.wildOwner());
                if(data!=null&&data.gasOwner()!=null)gasOwner=UUID.fromString(data.gasOwner());
                if(data!=null&&data.timeOwner()!=null)timeOwner=UUID.fromString(data.timeOwner());
                if(data!=null&&data.foxOwner()!=null)foxOwner=UUID.fromString(data.foxOwner());if(data!=null&&data.axolotlOwner()!=null)axolotlOwner=UUID.fromString(data.axolotlOwner());
                if(data!=null&&data.glintOwner()!=null)glintOwner=UUID.fromString(data.glintOwner());if(data!=null&&data.strawOwner()!=null)strawOwner=UUID.fromString(data.strawOwner());
                if(data!=null&&data.treeOwner()!=null)treeOwner=UUID.fromString(data.treeOwner());if(data!=null&&data.petalOwner()!=null)petalOwner=UUID.fromString(data.petalOwner());
                if(data!=null&&data.magmaOwner()!=null)magmaOwner=UUID.fromString(data.magmaOwner());
                if(data!=null&&data.loveOwner()!=null)loveOwner=UUID.fromString(data.loveOwner());
                if(data!=null&&data.sandOwner()!=null)sandOwner=UUID.fromString(data.sandOwner());
                if(data!=null&&data.tremorOwner()!=null)tremorOwner=UUID.fromString(data.tremorOwner());
                if(data!=null&&data.pawOwner()!=null)pawOwner=UUID.fromString(data.pawOwner());
                if(data!=null&&data.stringOwner()!=null)stringOwner=UUID.fromString(data.stringOwner());
                if(data!=null&&data.gravityOwner()!=null)gravityOwner=UUID.fromString(data.gravityOwner());
            }
        }catch(Exception error){throw new IllegalStateException("Cannot read Creeperborn fruit ownership",error);}
    }
    private static void save(UUID next){save(next,doorOwner);}
    private static void save(UUID next,UUID nextDoor){save(next,nextDoor,phoenixOwner);}
    private static void save(UUID next,UUID nextDoor,UUID nextPhoenix){save(next,nextDoor,nextPhoenix,lightningOwner);}
    private static void save(UUID next,UUID nextDoor,UUID nextPhoenix,UUID nextLightning){save(next,nextDoor,nextPhoenix,nextLightning,darkOwner);}
    private static void save(UUID next,UUID nextDoor,UUID nextPhoenix,UUID nextLightning,UUID nextDark){save(next,nextDoor,nextPhoenix,nextLightning,nextDark,opOwner);}
    private static void save(UUID next,UUID nextDoor,UUID nextPhoenix,UUID nextLightning,UUID nextDark,UUID nextOp){save(next,nextDoor,nextPhoenix,nextLightning,nextDark,nextOp,gravityOwner);}
    private static void save(UUID next,UUID nextDoor,UUID nextPhoenix,UUID nextLightning,UUID nextDark,UUID nextOp,UUID nextGravity){save(next,nextDoor,nextPhoenix,nextLightning,nextDark,nextOp,nextGravity,stringOwner);}
    private static void save(UUID next,UUID nextDoor,UUID nextPhoenix,UUID nextLightning,UUID nextDark,UUID nextOp,UUID nextGravity,UUID nextString){save(next,nextDoor,nextPhoenix,nextLightning,nextDark,nextOp,nextGravity,nextString,pawOwner);}
    private static void save(UUID next,UUID nextDoor,UUID nextPhoenix,UUID nextLightning,UUID nextDark,UUID nextOp,UUID nextGravity,UUID nextString,UUID nextPaw){save(next,nextDoor,nextPhoenix,nextLightning,nextDark,nextOp,nextGravity,nextString,nextPaw,tremorOwner);}
    private static void save(UUID next,UUID nextDoor,UUID nextPhoenix,UUID nextLightning,UUID nextDark,UUID nextOp,UUID nextGravity,UUID nextString,UUID nextPaw,UUID nextTremor){save(next,nextDoor,nextPhoenix,nextLightning,nextDark,nextOp,nextGravity,nextString,nextPaw,nextTremor,loveOwner,sandOwner);}
    private static void save(UUID next,UUID nextDoor,UUID nextPhoenix,UUID nextLightning,UUID nextDark,UUID nextOp,UUID nextGravity,UUID nextString,UUID nextPaw,UUID nextTremor,UUID nextLove,UUID nextSand){save(next,nextDoor,nextPhoenix,nextLightning,nextDark,nextOp,nextGravity,nextString,nextPaw,nextTremor,nextLove,nextSand,iceOwner,magmaOwner);}
    private static void save(UUID next,UUID nextDoor,UUID nextPhoenix,UUID nextLightning,UUID nextDark,UUID nextOp,UUID nextGravity,UUID nextString,UUID nextPaw,UUID nextTremor,UUID nextLove,UUID nextSand,UUID nextIce,UUID nextMagma){save(next,nextDoor,nextPhoenix,nextLightning,nextDark,nextOp,nextGravity,nextString,nextPaw,nextTremor,nextLove,nextSand,nextIce,nextMagma,azureOwner);}
    private static void save(UUID next,UUID nextDoor,UUID nextPhoenix,UUID nextLightning,UUID nextDark,UUID nextOp,UUID nextGravity,UUID nextString,UUID nextPaw,UUID nextTremor,UUID nextLove,UUID nextSand,UUID nextIce,UUID nextMagma,UUID nextAzure){
        if(path==null)throw new IllegalStateException("Fruit ownership world has not loaded");
        try {
            Files.createDirectories(path.getParent());
            Path temporary=path.resolveSibling(path.getFileName()+".tmp");
            Files.writeString(temporary,new Gson().toJson(new Data(next==null?null:next.toString(),nextDoor==null?null:nextDoor.toString(),nextPhoenix==null?null:nextPhoenix.toString(),nextLightning==null?null:nextLightning.toString(),nextDark==null?null:nextDark.toString(),nextOp==null?null:nextOp.toString(),nextGravity==null?null:nextGravity.toString(),nextString==null?null:nextString.toString(),nextPaw==null?null:nextPaw.toString(),nextTremor==null?null:nextTremor.toString(),nextLove==null?null:nextLove.toString(),nextSand==null?null:nextSand.toString(),nextIce==null?null:nextIce.toString(),nextMagma==null?null:nextMagma.toString(),nextAzure==null?null:nextAzure.toString(),treeOwner==null?null:treeOwner.toString(),petalOwner==null?null:petalOwner.toString(),glintOwner==null?null:glintOwner.toString(),strawOwner==null?null:strawOwner.toString(),flameOwner==null?null:flameOwner.toString(),buddhaOwner==null?null:buddhaOwner.toString(),foxOwner==null?null:foxOwner.toString(),axolotlOwner==null?null:axolotlOwner.toString(),timeOwner==null?null:timeOwner.toString(),gasOwner==null?null:gasOwner.toString(),wildOwner==null?null:wildOwner.toString(),brushOwner==null?null:brushOwner.toString(), sharedFruitTesting, sharedOwners))+"\n");
            try{Files.move(temporary,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException ignored){Files.move(temporary,path,StandardCopyOption.REPLACE_EXISTING);}
            rubberOwner=next;doorOwner=nextDoor;phoenixOwner=nextPhoenix;lightningOwner=nextLightning;darkOwner=nextDark;opOwner=nextOp;gravityOwner=nextGravity;stringOwner=nextString;pawOwner=nextPaw;tremorOwner=nextTremor;loveOwner=nextLove;sandOwner=nextSand;iceOwner=nextIce;magmaOwner=nextMagma;azureOwner=nextAzure;
        }catch(Exception error){throw new IllegalStateException("Cannot save Creeperborn fruit ownership",error);}
    }
    public static boolean darkAvailable(){return !claimed("dark");}
    public static boolean ownsDark(Player p){return owns(p, "dark");}
    public static boolean claimDark(Player p){
        if(!(p.level() instanceof ServerLevel)||!p.isAlive()||p.isSpectator()||!darkAvailable()||hasFruit(p))return false;
        setOwner("dark",p.getUUID());return true;
    }
    public static UUID owner(String fruit){
        return switch(fruit){case "brush"->brushOwner;case "wild"->wildOwner;case "gas"->gasOwner;case "time"->timeOwner;case "fox"->foxOwner;case "axolotl"->axolotlOwner;case "flame"->flameOwner;case "buddha"->buddhaOwner;case "glint"->glintOwner;case "straw"->strawOwner;case "tree"->treeOwner;case "petal"->petalOwner;case "rubber"->rubberOwner;case "door"->doorOwner;case "phoenix"->phoenixOwner;case "lightning"->lightningOwner;case "dark"->darkOwner;case "op"->opOwner;case "azure"->azureOwner;case "ice"->iceOwner;case "magma"->magmaOwner;case "love"->loveOwner;case "sand"->sandOwner;case "tremor"->tremorOwner;case "paw"->pawOwner;case "string"->stringOwner;case "gravity"->gravityOwner;default->null;};
    }
    public static void setOwner(String fruit,UUID id){
        switch(fruit){
            case "brush"->{UUID old=brushOwner;brushOwner=id;try{save(rubberOwner);}catch(RuntimeException error){brushOwner=old;throw error;}}
            case "wild"->{UUID old=wildOwner;wildOwner=id;try{save(rubberOwner);}catch(RuntimeException error){wildOwner=old;throw error;}}
            case "gas"->{UUID old=gasOwner;gasOwner=id;try{save(rubberOwner);}catch(RuntimeException error){gasOwner=old;throw error;}}
            case "time"->{UUID old=timeOwner;timeOwner=id;try{save(rubberOwner);}catch(RuntimeException error){timeOwner=old;throw error;}}
            case "fox","axolotl"->{UUID old=fruit.equals("fox")?foxOwner:axolotlOwner;if(fruit.equals("fox"))foxOwner=id;else axolotlOwner=id;try{save(rubberOwner);}catch(RuntimeException error){if(fruit.equals("fox"))foxOwner=old;else axolotlOwner=old;throw error;}}
            case "flame","buddha"->{UUID old=fruit.equals("flame")?flameOwner:buddhaOwner;if(fruit.equals("flame"))flameOwner=id;else buddhaOwner=id;try{save(rubberOwner);}catch(RuntimeException error){if(fruit.equals("flame"))flameOwner=old;else buddhaOwner=old;throw error;}}
            case "glint","straw"->{UUID old=fruit.equals("glint")?glintOwner:strawOwner;if(fruit.equals("glint"))glintOwner=id;else strawOwner=id;try{save(rubberOwner);}catch(RuntimeException error){if(fruit.equals("glint"))glintOwner=old;else strawOwner=old;throw error;}}
            case "tree","petal"->{UUID old=fruit.equals("tree")?treeOwner:petalOwner;if(fruit.equals("tree"))treeOwner=id;else petalOwner=id;try{save(rubberOwner);}catch(RuntimeException error){if(fruit.equals("tree"))treeOwner=old;else petalOwner=old;throw error;}}
            case "rubber"->save(id,doorOwner,phoenixOwner,lightningOwner,darkOwner);
            case "door"->save(rubberOwner,id,phoenixOwner,lightningOwner,darkOwner);
            case "phoenix"->save(rubberOwner,doorOwner,id,lightningOwner,darkOwner);
            case "lightning"->save(rubberOwner,doorOwner,phoenixOwner,id,darkOwner);
            case "dark"->save(rubberOwner,doorOwner,phoenixOwner,lightningOwner,id);
            case "op"->save(rubberOwner,doorOwner,phoenixOwner,lightningOwner,darkOwner,id);
            case "azure"->save(rubberOwner,doorOwner,phoenixOwner,lightningOwner,darkOwner,opOwner,gravityOwner,stringOwner,pawOwner,tremorOwner,loveOwner,sandOwner,iceOwner,magmaOwner,id);
            case "ice"->save(rubberOwner,doorOwner,phoenixOwner,lightningOwner,darkOwner,opOwner,gravityOwner,stringOwner,pawOwner,tremorOwner,loveOwner,sandOwner,id,magmaOwner);
            case "magma"->save(rubberOwner,doorOwner,phoenixOwner,lightningOwner,darkOwner,opOwner,gravityOwner,stringOwner,pawOwner,tremorOwner,loveOwner,sandOwner,iceOwner,id);
            case "love"->save(rubberOwner,doorOwner,phoenixOwner,lightningOwner,darkOwner,opOwner,gravityOwner,stringOwner,pawOwner,tremorOwner,id,sandOwner);
            case "sand"->save(rubberOwner,doorOwner,phoenixOwner,lightningOwner,darkOwner,opOwner,gravityOwner,stringOwner,pawOwner,tremorOwner,loveOwner,id);
            case "tremor"->save(rubberOwner,doorOwner,phoenixOwner,lightningOwner,darkOwner,opOwner,gravityOwner,stringOwner,pawOwner,id);
            case "paw"->save(rubberOwner,doorOwner,phoenixOwner,lightningOwner,darkOwner,opOwner,gravityOwner,stringOwner,id);
            case "string"->save(rubberOwner,doorOwner,phoenixOwner,lightningOwner,darkOwner,opOwner,gravityOwner,id);
            case "gravity"->save(rubberOwner,doorOwner,phoenixOwner,lightningOwner,darkOwner,opOwner,id);
            default->throw new IllegalArgumentException("Unknown fruit");
        }
    }
    public static boolean sharedFruitTesting() {
        return sharedFruitTesting;
    }

    public static void setSharedFruitTesting(boolean enabled) {
        if (enabled == sharedFruitTesting) return;
        sharedFruitTesting = enabled;
        try {
            save(rubberOwner);
        } catch (RuntimeException error) {
            sharedFruitTesting = !enabled;
            throw error;
        }
    }

    public static boolean owns(Player player, String fruit) {
        UUID id = player.getUUID();
        return id.equals(owner(fruit)) || sharedOwners.getOrDefault(fruit, Set.of()).contains(id);
    }

    private static boolean claimed(String fruit) {
        return owner(fruit) != null || sharedOwners.containsKey(fruit);
    }

    public static boolean canOffer(String fruit) {
        return sharedFruitTesting || !claimed(fruit);
    }

    private static void saveSharedOwners(Map<String, Set<UUID>> updated) {
        var previous = sharedOwners;
        sharedOwners = updated;
        try {
            save(rubberOwner);
        } catch (RuntimeException error) {
            sharedOwners = previous;
            throw error;
        }
    }

    private static void addSharedClaim(Player player, String fruit) {
        var updated = new HashMap<>(sharedOwners);
        var owners = new HashSet<>(updated.getOrDefault(fruit, Set.of()));
        owners.add(player.getUUID());
        updated.put(fruit, owners);
        saveSharedOwners(updated);
    }

    static void releaseSharedClaims(Player player) {
        UUID id = player.getUUID();
        var updated = new HashMap<>(sharedOwners);
        for (var entry : sharedOwners.entrySet()) {
            if (!entry.getValue().contains(id)) continue;
            var owners = new HashSet<>(entry.getValue());
            owners.remove(id);
            if (owners.isEmpty()) updated.remove(entry.getKey());
            else updated.put(entry.getKey(), owners);
        }
        if (!updated.equals(sharedOwners)) saveSharedOwners(updated);
    }

    private static long ownedCount(Player p){return Dark.FRUITS.stream().filter(f->owns(p, f)).count();}
    private static boolean room(Player p,String fruit){
        if(HolyBag.unlocked(p))return true;
        long count=ownedCount(p);
        return count==0||count==1&&(fruit.equals("dark")&&!ownsDark(p)||Dark.unlocked(p)&&!fruit.equals("dark"));
    }
    static String claimProblem(Player p, net.minecraft.world.item.ItemStack item, String fruit) {
        if (!(p.level() instanceof ServerLevel level) || !p.isAlive() || p.isSpectator())
            return "You can eat a Creeper Fruit while alive and outside Spectator mode.";
        if (!Dark.FRUITS.contains(fruit)) return "This item is not a recognized Creeper Fruit.";
        UUID currentOwner = owner(fruit);
        if (owns(p, fruit)) return "You already own this Creeper Fruit. Press G to select it.";
        String token = Relics.captureToken(item);
        if (!token.isEmpty()) {
            if (currentOwner == null || !currentOwner.toString().equalsIgnoreCase(token))
                return "This captured fruit is no longer reserved. Use a fresh copy.";
        } else if (!canOffer(fruit)) {
            var ownerPlayer = currentOwner == null ? null : level.getServer().getPlayerList().getPlayer(currentOwner);
            return ownerPlayer == null ? "This Creeper Fruit is already claimed in this world."
                : "This Creeper Fruit is already claimed by " + ownerPlayer.getGameProfile().name() + ".";
        }
        if (!room(p, fruit)) return "You already have a fruit power. Your Holy Bag can hold additional fruits.";
        return "";
    }

    public static boolean claimItem(Player p, net.minecraft.world.item.ItemStack item, String fruit) {
        if (!claimProblem(p, item, fruit).isEmpty()) return false;
        HolyBag.beforeConsume(p);
        for (String other : Dark.FRUITS) {
            if (!owns(p, other)) HolyBag.removeTags(p, other);
        }
        if (owner(fruit) != null && Relics.captureToken(item).isEmpty()) addSharedClaim(p, fruit);
        else setOwner(fruit, p.getUUID());
        return true;
    }
    public static boolean eatCapture(Player p,String fruit,UUID token){
        if(owns(p,fruit)||!Dark.unlocked(p)||ownedCount(p)!=1||fruit.equals("dark")||!token.equals(owner(fruit))||!p.isAlive()||p.isSpectator())return false;
        setOwner(fruit,p.getUUID());return true;
    }
    public static void releaseItem(net.minecraft.world.item.ItemStack item){
        String token=Relics.captureToken(item),kind=Relics.kind(item);
        if(token.isEmpty()||!kind.startsWith("fruit:"))return;
        try{String fruit=kind.substring(6);if(UUID.fromString(token).equals(owner(fruit)))setOwner(fruit,null);}catch(IllegalArgumentException ignored){}
    }
    public static boolean available(){return !claimed("rubber");}
    public static boolean owns(Player p){return owns(p, "rubber");}
    public static boolean doorAvailable(){return !claimed("door");}
    public static boolean ownsDoor(Player p){return owns(p, "door");}
    public static boolean phoenixAvailable(){return !claimed("phoenix");}
    public static boolean ownsPhoenix(Player p){return owns(p, "phoenix");}
    public static boolean lightningAvailable(){return !claimed("lightning");}
    public static boolean ownsLightning(Player p){return owns(p, "lightning");}
    public static boolean claimLightning(Player p){
        if(!(p.level() instanceof ServerLevel)||!p.isAlive()||p.isSpectator()||!lightningAvailable()||hasFruit(p))return false;
        save(rubberOwner,doorOwner,phoenixOwner,p.getUUID());return true;
    }
    public static boolean claimPhoenix(Player p){
        if(!(p.level() instanceof ServerLevel)||!p.isAlive()||p.isSpectator()||!phoenixAvailable()||hasFruit(p))return false;
        save(rubberOwner,doorOwner,p.getUUID());return true;
    }
    public static boolean hasFruit(Player p) {
        return ownedCount(p) > 0;
    }
    public static boolean claimDoor(Player p){
        if(!(p.level() instanceof ServerLevel)||!p.isAlive()||p.isSpectator()||!doorAvailable()||hasFruit(p))return false;
        save(rubberOwner,p.getUUID());return true;
    }
    public static boolean claim(Player p){
        if(!(p.level() instanceof ServerLevel)||!p.isAlive()||p.isSpectator()||!available()||hasFruit(p))return false;
        save(p.getUUID());return true;
    }
    /** Upgrade old alpha saves on join. Disconnects and dimension changes never release a claim. */
    public static void reconcile(Player p){
        if (HolyBag.unlocked(p)) return;
        // Shared claims already use the current ledger and never need legacy tag migration.
        if (sharedOwners.values().stream().anyMatch(owners -> owners.contains(p.getUUID()))) return;
        if (ownedCount(p) == 1) {
            for (String fruit : Dark.FRUITS) {
                if (p.getUUID().equals(owner(fruit))) p.addTag("cb_fruit_" + fruit);
            }
        }
        for(String f:java.util.List.of("tree","petal","glint","straw","flame","buddha","fox","axolotl","time","gas","wild","brush"))if(p.entityTags().contains("cb_fruit_"+f)){if(!claimed(f))setOwner(f,p.getUUID());else if(!p.getUUID().equals(owner(f)))for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_"+f)||t.startsWith(f.equals("time")?"cb_chrono_":"cb_"+f+"_"))p.removeTag(t);}

        if(p.entityTags().contains("cb_fruit_azure")){if(!claimed("azure"))setOwner("azure",p.getUUID());else if(!p.getUUID().equals(azureOwner))for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_azure")||t.startsWith("cb_azure_"))p.removeTag(t);}

        for(String f:java.util.List.of("ice","magma"))if(p.entityTags().contains("cb_fruit_"+f)){if(!claimed(f))setOwner(f,p.getUUID());else if(!p.getUUID().equals(owner(f)))for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_"+f)||t.startsWith(f.equals("time")?"cb_chrono_":"cb_"+f+"_"))p.removeTag(t);}

        for(String f:java.util.List.of("love","sand"))if(p.entityTags().contains("cb_fruit_"+f)){if(!claimed(f))setOwner(f,p.getUUID());else if(!p.getUUID().equals(owner(f)))for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_"+f)||t.startsWith(f.equals("time")?"cb_chrono_":"cb_"+f+"_"))p.removeTag(t);}

        if(p.entityTags().contains("cb_fruit_tremor")){if(!claimed("tremor"))setOwner("tremor",p.getUUID());else if(!p.getUUID().equals(tremorOwner))for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_tremor")||t.startsWith("cb_tremor_"))p.removeTag(t);}

        if(p.entityTags().contains("cb_fruit_paw")){if(!claimed("paw"))setOwner("paw",p.getUUID());else if(!p.getUUID().equals(pawOwner))for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_paw")||t.startsWith("cb_paw_"))p.removeTag(t);}

        if(p.entityTags().contains("cb_fruit_string")){if(!claimed("string"))setOwner("string",p.getUUID());else if(!p.getUUID().equals(stringOwner))for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_string")||t.startsWith("cb_string_"))p.removeTag(t);}

        if(p.entityTags().contains("cb_fruit_gravity")){
            if(!claimed("gravity"))setOwner("gravity",p.getUUID());
            else if(!p.getUUID().equals(gravityOwner))for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_gravity")||t.startsWith("cb_gravity_"))p.removeTag(t);
        }
        if(p.entityTags().contains("cb_fruit_op")){
            if(!claimed("op"))setOwner("op",p.getUUID());
            else if(!p.getUUID().equals(opOwner))for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_op")||t.startsWith("cb_op_"))p.removeTag(t);
        }
        if(p.entityTags().contains("cb_fruit_dark")){
            if(darkAvailable())setOwner("dark",p.getUUID());
            else if(!ownsDark(p))for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_dark")||t.startsWith("cb_dark_"))p.removeTag(t);
        }
        if(p.entityTags().contains("cb_fruit_door")){
            if(owns(p)||p.entityTags().contains("cb_fruit_rubber")){
                if(ownsDoor(p))save(rubberOwner,null);
                resetDoorProgress(p);
            }else if(doorAvailable())save(rubberOwner,p.getUUID());
            else if(!ownsDoor(p))resetDoorProgress(p);
        }
        if(p.entityTags().contains("cb_fruit_phoenix")){
            if(owns(p)||ownsDoor(p)||p.entityTags().contains("cb_fruit_rubber")||p.entityTags().contains("cb_fruit_door")){
                if(ownsPhoenix(p))save(rubberOwner,doorOwner,null);
                resetPhoenix(p);
            }else if(phoenixAvailable())save(rubberOwner,doorOwner,p.getUUID());
            else if(!ownsPhoenix(p))resetPhoenix(p);
        }
        if(p.entityTags().contains("cb_fruit_lightning")){
            if(owns(p)||ownsDoor(p)||ownsPhoenix(p)||p.entityTags().contains("cb_fruit_rubber")||p.entityTags().contains("cb_fruit_door")||p.entityTags().contains("cb_fruit_phoenix")){
                if(ownsLightning(p))save(rubberOwner,doorOwner,phoenixOwner,null);resetLightning(p);
            }else if(lightningAvailable())save(rubberOwner,doorOwner,phoenixOwner,p.getUUID());
            else if(!ownsLightning(p))resetLightning(p);
        }
        if(!p.entityTags().contains("cb_fruit_rubber"))return;
        if(available())save(p.getUUID());
        else if(!owns(p)){
            resetFruitProgress(p);
            Creeperborn.say(p,"Rubber is already claimed by another living player in this world.");
        }
    }
    private static void resetFruitProgress(Player p){
        for(String tag:Set.copyOf(p.entityTags()))if(tag.equals("cb_fruit_rubber")||tag.equals("cb_mode_fruit")||tag.startsWith("cb_rubber_"))p.removeTag(tag);
    }
    private static void resetDoorProgress(Player p){
        for(String tag:Set.copyOf(p.entityTags()))if(tag.equals("cb_fruit_door")||tag.startsWith("cb_door_")||tag.equals("cb_mode_fruit"))p.removeTag(tag);
    }
    private static void resetPhoenix(Player p){
        for(String tag:Set.copyOf(p.entityTags()))if(tag.equals("cb_fruit_phoenix")||tag.startsWith("cb_phoenix_"))p.removeTag(tag);
    }
    private static void resetLightning(Player p){
        for(String tag:Set.copyOf(p.entityTags()))if(tag.equals("cb_fruit_lightning")||tag.startsWith("cb_lightning_"))p.removeTag(tag);
    }
    public static void releaseOnDeath(Player p){
        BrushPowers.forget(p);
        if(HolyBag.unlocked(p)){HolyBag.died(p);return;}
        releaseSharedClaims(p);
        WildPowers.forget(p);GasPowers.forget(p);TimePowers.forget(p);
        ZoanPowers.forget(p);
        CelestialPowers.forget(p);NaturePowers.forget(p);for(String f:java.util.List.of("tree","petal","glint","straw","flame","buddha","fox","axolotl","time","gas","wild","brush")){if(p.getUUID().equals(owner(f)))setOwner(f,null);for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_"+f)||t.startsWith(f.equals("time")?"cb_chrono_":"cb_"+f+"_"))p.removeTag(t);}

        Azure.forget(p);if(p.getUUID().equals(azureOwner))setOwner("azure",null);for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_azure")||t.startsWith("cb_azure_"))p.removeTag(t);
        ClimatePowers.forget(p);for(String f:java.util.List.of("ice","magma")){if(p.getUUID().equals(owner(f)))setOwner(f,null);for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_"+f)||t.startsWith(f.equals("time")?"cb_chrono_":"cb_"+f+"_"))p.removeTag(t);}

        PairPowers.forget(p);for(String f:java.util.List.of("love","sand")){if(p.getUUID().equals(owner(f)))setOwner(f,null);for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_"+f)||t.startsWith(f.equals("time")?"cb_chrono_":"cb_"+f+"_"))p.removeTag(t);}

        Tremor.forget(p);if(p.getUUID().equals(tremorOwner))setOwner("tremor",null);for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_tremor")||t.startsWith("cb_tremor_"))p.removeTag(t);
        Paw.forget(p);if(p.getUUID().equals(pawOwner))setOwner("paw",null);for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_paw")||t.startsWith("cb_paw_"))p.removeTag(t);
        StringFruit.forget(p);if(p.getUUID().equals(stringOwner))setOwner("string",null);
        for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_string")||t.startsWith("cb_string_"))p.removeTag(t);
        Gravity.forget(p);if(p.getUUID().equals(gravityOwner))setOwner("gravity",null);
        for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_gravity")||t.startsWith("cb_gravity_"))p.removeTag(t);
        Op.forget(p);if(p.getUUID().equals(opOwner))setOwner("op",null);
        for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_op")||t.startsWith("cb_op_"))p.removeTag(t);
        for(String t:Set.copyOf(p.entityTags()))if(t.startsWith("cb_fruit_suppressed_"))p.removeTag(t);
        Dark.ownerDied(p);Dark.forget(p);if(ownsDark(p))setOwner("dark",null);
        for(String t:Set.copyOf(p.entityTags()))if(t.equals("cb_fruit_dark")||t.startsWith("cb_dark_")&&!t.startsWith("cb_dark_capture|"))p.removeTag(t);
        Lightning.forget(p);if(ownsLightning(p))save(rubberOwner,doorOwner,phoenixOwner,null);resetLightning(p);
        Phoenix.forget(p);if(ownsPhoenix(p))save(rubberOwner,doorOwner,null);resetPhoenix(p);
        DoorSpace.forget(p);DoorFruit.forget(p);
        if(ownsDoor(p))save(rubberOwner,null);
        resetDoorProgress(p);
        Rubber.forget(p);
        if(owns(p))save(null);
        resetFruitProgress(p);
        WaterRules.forget(p);
    }
    public static void clear(){rubberOwner=null;doorOwner=null;phoenixOwner=null;lightningOwner=null;darkOwner=null;opOwner=null;gravityOwner=null;stringOwner=null;pawOwner=null;tremorOwner=null;loveOwner=null;sandOwner=null;iceOwner=null;magmaOwner=null;azureOwner=null;treeOwner=null;petalOwner=null;glintOwner=null;strawOwner=null;flameOwner=null;buddhaOwner=null;foxOwner=null;axolotlOwner=null;timeOwner=null;gasOwner=null;wildOwner=null;brushOwner=null;sharedFruitTesting=false;sharedOwners=Map.of();path=null;}
}

