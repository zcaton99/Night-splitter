package com.sibcraft.creeperborn;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.network.chat.Component;

public final class FruitCreepers {
    private static final Map<UUID,Creeper> loaded=new HashMap<>();
    public static boolean fruit(Entity c){return brush(c)||wild(c)||c.entityTags().contains("cb_fruitborn_gas")||zoan(c)!=null||celestial(c)!=null||nature(c)!=null||c.entityTags().contains("cb_fruitborn_rubber")||door(c)||phoenix(c)||lightning(c)||dark(c)||op(c)||gravity(c)||string(c)||paw(c)||tremor(c)||love(c)||sand(c)||ice(c)||magma(c)||azure(c);}
    public static boolean brush(Entity c){return c.entityTags().contains("cb_fruitborn_brush");}
    public static void assignBrush(Creeper c){assignPair(c,"brush","Brush-Brush");}
    public static boolean wild(Entity c){return c.entityTags().contains("cb_fruitborn_wild");}
    public static void assignWild(Creeper c){assignPair(c,"wild","Wild-Wild");}
    public static void assignGas(Creeper c){assignPair(c,"gas","Gas-Gas");}
    public static String zoan(Entity c){return c.entityTags().contains("cb_fruitborn_time")?"time":c.entityTags().contains("cb_fruitborn_fox")?"fox":c.entityTags().contains("cb_fruitborn_axolotl")?"axolotl":null;}
    public static void assignZoan(Creeper c,String f){assignPair(c,f,f.equals("time")?"Time-Time":f.equals("fox")?"Nine-Tailed Fox":"Axolotl");}
    public static String celestial(Entity c){return c.entityTags().contains("cb_fruitborn_flame")?"flame":c.entityTags().contains("cb_fruitborn_buddha")?"buddha":c.entityTags().contains("cb_fruitborn_glint")?"glint":c.entityTags().contains("cb_fruitborn_straw")?"straw":null;}
    public static void assignCelestial(Creeper c,String f){assignPair(c,f,f.equals("flame")?"Flame-Flame":f.equals("buddha")?"Golden Buddha":f.equals("glint")?"Glint-Glint":"Straw-Straw");}
    public static String nature(Entity c){return c.entityTags().contains("cb_fruitborn_tree")?"tree":c.entityTags().contains("cb_fruitborn_petal")?"petal":null;}
    public static void assignNature(Creeper c,String f){assignPair(c,f,f.equals("tree")?"Tree-Tree":"Petal-Petal");}
    public static boolean azure(Entity c){return c.entityTags().contains("cb_fruitborn_azure");}
    public static void assignAzure(Creeper c){assignPair(c,"azure","Azure Dragon");}
    public static boolean ice(Entity c){return c.entityTags().contains("cb_fruitborn_ice");}
    public static boolean magma(Entity c){return c.entityTags().contains("cb_fruitborn_magma");}
    public static void assignIce(Creeper c){assignPair(c,"ice","Ice-Ice");}
    public static void assignMagma(Creeper c){assignPair(c,"magma","Magma-Magma");}
    public static boolean love(Entity c){return c.entityTags().contains("cb_fruitborn_love");}
    public static boolean sand(Entity c){return c.entityTags().contains("cb_fruitborn_sand");}
    public static void assignLove(Creeper c){assignPair(c,"love","Love-Love");}
    public static void assignSand(Creeper c){assignPair(c,"sand","Sand-Sand");}
    private static void assignPair(Creeper c,String fruit,String label){c.addTag("cb_fruitborn_"+fruit);c.addTag("cb_checked");c.addTag("cb_fruit_checked");c.setCustomName(Component.literal(label+" Fruitborn Creeper"));c.setCustomNameVisible(true);loaded.put(c.getUUID(),c);}
    public static boolean tremor(Entity c){return c.entityTags().contains("cb_fruitborn_tremor");}
    public static void assignTremor(Creeper c){c.addTag("cb_fruitborn_tremor");c.addTag("cb_checked");c.addTag("cb_fruit_checked");c.setCustomName(Component.literal("Tremor-Tremor Fruitborn Creeper"));c.setCustomNameVisible(true);loaded.put(c.getUUID(),c);}
    public static boolean paw(Entity c){return c.entityTags().contains("cb_fruitborn_paw");}
    public static void assignPaw(Creeper c){c.addTag("cb_fruitborn_paw");c.addTag("cb_checked");c.addTag("cb_fruit_checked");c.setCustomName(Component.literal("Paw-Paw Fruitborn Creeper"));c.setCustomNameVisible(true);loaded.put(c.getUUID(),c);}
    public static boolean string(Entity c){return c.entityTags().contains("cb_fruitborn_string");}
    public static void assignString(Creeper c){c.addTag("cb_fruitborn_string");c.addTag("cb_checked");c.addTag("cb_fruit_checked");c.setCustomName(Component.literal("String Fruitborn Creeper"));c.setCustomNameVisible(true);loaded.put(c.getUUID(),c);}
    public static boolean gravity(Entity c){return c.entityTags().contains("cb_fruitborn_gravity");}
    public static void assignGravity(Creeper c){c.addTag("cb_fruitborn_gravity");c.addTag("cb_checked");c.addTag("cb_fruit_checked");c.setCustomName(Component.literal("Gravity Fruitborn Creeper"));c.setCustomNameVisible(true);loaded.put(c.getUUID(),c);}
    public static boolean op(Entity c){return c.entityTags().contains("cb_fruitborn_op");}
    public static void assignOp(Creeper c){c.addTag("cb_fruitborn_op");c.addTag("cb_checked");c.addTag("cb_fruit_checked");c.setCustomName(Component.literal("Op-Op Fruitborn Creeper"));c.setCustomNameVisible(true);loaded.put(c.getUUID(),c);}
    public static boolean dark(Entity c){return c.entityTags().contains("cb_fruitborn_dark");}
    public static void assignDark(Creeper c){c.addTag("cb_fruitborn_dark");c.addTag("cb_checked");c.addTag("cb_fruit_checked");c.setCustomName(Component.literal("Dark Fruitborn Creeper"));c.setCustomNameVisible(true);loaded.put(c.getUUID(),c);}
    public static boolean lightning(Entity c){return c.entityTags().contains("cb_fruitborn_lightning");}
    public static void assignLightning(Creeper c){c.addTag("cb_fruitborn_lightning");c.addTag("cb_checked");c.addTag("cb_fruit_checked");c.setCustomName(Component.literal("Lightning Fruitborn Creeper"));c.setCustomNameVisible(true);loaded.put(c.getUUID(),c);}
    public static boolean phoenix(Entity c){return c.entityTags().contains("cb_fruitborn_phoenix");}
    public static void assignPhoenix(Creeper c){c.addTag("cb_fruitborn_phoenix");c.addTag("cb_checked");c.addTag("cb_fruit_checked");c.setCustomName(Component.literal("Phoenix Fruitborn Creeper"));c.setCustomNameVisible(true);loaded.put(c.getUUID(),c);}
    public static boolean door(Entity c){return c.entityTags().contains("cb_fruitborn_door");}
    public static void assignDoor(Creeper c){c.addTag("cb_fruitborn_door");c.addTag("cb_checked");c.addTag("cb_fruit_checked");c.setCustomName(Component.literal("Door Fruitborn Creeper"));c.setCustomNameVisible(true);loaded.put(c.getUUID(),c);}
    public static boolean nearby(Creeper c){return loaded.values().stream().anyMatch(other->other!=c&&other.isAlive()&&!other.isRemoved()&&other.level()==c.level()&&other.distanceToSqr(c)<128*128);}
    public static void assign(Creeper c){c.addTag("cb_fruitborn_rubber");c.addTag("cb_checked");c.addTag("cb_fruit_checked");c.setCustomName(Component.literal("Rubber Fruitborn Creeper"));c.setCustomNameVisible(true);loaded.put(c.getUUID(),c);}
    public static void track(Entity entity){
        if(!(entity instanceof Creeper c)||!(c.level() instanceof ServerLevel level))return;
        if(fruit(c)){loaded.put(c.getUUID(),c);return;}
        if(c.entityTags().contains("cb_fruit_checked")||c.entityTags().contains("ns_creeper"))return;
        c.addTag("cb_fruit_checked");
        if(ElementalCreepers.element(c)!=null||c.entityTags().contains("cb_checked"))return;
        if((FruitClaims.canOffer("brush")||FruitClaims.canOffer("wild")||FruitClaims.canOffer("gas")||FruitClaims.canOffer("fox")||FruitClaims.canOffer("axolotl")||FruitClaims.canOffer("flame")||FruitClaims.canOffer("buddha")||FruitClaims.canOffer("glint")||FruitClaims.canOffer("straw")||FruitClaims.canOffer("tree")||FruitClaims.canOffer("petal")||FruitClaims.canOffer("rubber")||FruitClaims.canOffer("door")||FruitClaims.canOffer("phoenix")||FruitClaims.canOffer("lightning")||FruitClaims.canOffer("dark")||FruitClaims.canOffer("op")||FruitClaims.canOffer("gravity")||FruitClaims.canOffer("string")||FruitClaims.canOffer("paw")||FruitClaims.canOffer("tremor")||FruitClaims.canOffer("love")||FruitClaims.canOffer("sand")||FruitClaims.canOffer("ice")||FruitClaims.canOffer("magma")||FruitClaims.canOffer("azure"))&&Creeperborn.config().naturalCreepers&&level.getDifficulty()!=net.minecraft.world.Difficulty.PEACEFUL
            &&level.getRandom().nextDouble()<Creeperborn.config().fruitChance&&!nearby(c)){
            List<String> choices=new ArrayList<>();if(FruitClaims.canOffer("brush"))choices.add("brush");if(FruitClaims.canOffer("wild")&&level.getRandom().nextInt(3)==0)choices.add("wild");if(FruitClaims.canOffer("gas"))choices.add("gas");if(FruitClaims.canOffer("time")&&level.getRandom().nextInt(3)==0)choices.add("time");if(FruitClaims.canOffer("fox")&&level.getRandom().nextInt(4)==0)choices.add("fox");if(FruitClaims.canOffer("axolotl"))choices.add("axolotl");if(FruitClaims.canOffer("flame")&&level.getRandom().nextInt(3)==0)choices.add("flame");if(FruitClaims.canOffer("buddha")&&level.getRandom().nextInt(4)==0)choices.add("buddha");if(FruitClaims.canOffer("glint")&&level.getRandom().nextInt(4)==0)choices.add("glint");if(FruitClaims.canOffer("straw"))choices.add("straw");if(FruitClaims.canOffer("tree"))choices.add("tree");if(FruitClaims.canOffer("petal"))choices.add("petal");if(FruitClaims.canOffer("rubber"))choices.add("rubber");if(FruitClaims.canOffer("door"))choices.add("door");if(FruitClaims.canOffer("phoenix"))choices.add("phoenix");if(FruitClaims.canOffer("lightning"))choices.add("lightning");if(FruitClaims.canOffer("dark"))choices.add("dark");if(FruitClaims.canOffer("op"))choices.add("op");if(FruitClaims.canOffer("gravity"))choices.add("gravity");if(FruitClaims.canOffer("string"))choices.add("string");if(FruitClaims.canOffer("paw"))choices.add("paw");if(FruitClaims.canOffer("tremor"))choices.add("tremor");if(FruitClaims.canOffer("love"))choices.add("love");if(FruitClaims.canOffer("sand"))choices.add("sand");if(FruitClaims.canOffer("ice"))choices.add("ice");if(FruitClaims.canOffer("magma"))choices.add("magma");if(FruitClaims.canOffer("azure")&&level.getRandom().nextInt(4)==0)choices.add("azure");
            if(choices.isEmpty()||!SpawnBudget.allow(c,true))return;switch(choices.get(level.getRandom().nextInt(choices.size()))){case "brush"->assignBrush(c);case "wild"->assignWild(c);case "gas"->assignGas(c);case "time"->assignZoan(c,"time");case "fox"->assignZoan(c,"fox");case "axolotl"->assignZoan(c,"axolotl");case "flame"->assignCelestial(c,"flame");case "buddha"->assignCelestial(c,"buddha");case "glint"->assignCelestial(c,"glint");case "straw"->assignCelestial(c,"straw");case "tree"->assignNature(c,"tree");case "petal"->assignNature(c,"petal");case "azure"->assignAzure(c);case "ice"->assignIce(c);case "magma"->assignMagma(c);case "love"->assignLove(c);case "sand"->assignSand(c);case "tremor"->assignTremor(c);case "paw"->assignPaw(c);case "string"->assignString(c);case "gravity"->assignGravity(c);case "op"->assignOp(c);case "dark"->assignDark(c);case "lightning"->assignLightning(c);case "door"->assignDoor(c);case "phoenix"->assignPhoenix(c);default->assign(c);}
        }
    }
    public static void unload(Entity c){loaded.remove(c.getUUID());}
    public static void clear(){loaded.clear();}
    public static void died(LivingEntity entity,DamageSource source){
        if((brush(entity)?!FruitClaims.canOffer("brush"):wild(entity)?!FruitClaims.canOffer("wild"):entity.entityTags().contains("cb_fruitborn_gas")?!FruitClaims.canOffer("gas"):zoan(entity)!=null?!FruitClaims.canOffer(zoan(entity)):celestial(entity)!=null?!FruitClaims.canOffer(celestial(entity)):nature(entity)!=null?!FruitClaims.canOffer(nature(entity)):azure(entity)?!FruitClaims.canOffer("azure"):ice(entity)?!FruitClaims.canOffer("ice"):magma(entity)?!FruitClaims.canOffer("magma"):love(entity)?!FruitClaims.canOffer("love"):sand(entity)?!FruitClaims.canOffer("sand"):tremor(entity)?!FruitClaims.canOffer("tremor"):paw(entity)?!FruitClaims.canOffer("paw"):string(entity)?!FruitClaims.canOffer("string"):gravity(entity)?!FruitClaims.canOffer("gravity"):op(entity)?!FruitClaims.canOffer("op"):dark(entity)?!FruitClaims.canOffer("dark"):lightning(entity)?!FruitClaims.canOffer("lightning"):phoenix(entity)?!FruitClaims.canOffer("phoenix"):door(entity)?!FruitClaims.canOffer("door"):!FruitClaims.canOffer("rubber"))||!fruit(entity)||!(entity instanceof Creeper c)||!(c.level() instanceof ServerLevel level)||!(source.getEntity() instanceof Player)||c.entityTags().contains("cb_fruit_dropped"))return;
        c.addTag("cb_fruit_dropped");c.spawnAtLocation(level,brush(c)?Relics.brushFruit():wild(c)?Relics.wildFruit():c.entityTags().contains("cb_fruitborn_gas")?Relics.gasFruit():zoan(c)!=null?Relics.fruit(zoan(c)):celestial(c)!=null?Relics.celestialFruit(celestial(c)):nature(c)!=null?Relics.natureFruit(nature(c)):azure(c)?Relics.azureFruit():ice(c)?Relics.iceFruit():magma(c)?Relics.magmaFruit():love(c)?Relics.loveFruit():sand(c)?Relics.sandFruit():tremor(c)?Relics.tremorFruit():paw(c)?Relics.pawFruit():string(c)?Relics.stringFruit():gravity(c)?Relics.gravityFruit():op(c)?Relics.opFruit():dark(c)?Relics.darkFruit():lightning(c)?Relics.lightningFruit():phoenix(c)?Relics.phoenixFruit():door(c)?Relics.doorFruit():Relics.fruit());unload(c);
    }
}


