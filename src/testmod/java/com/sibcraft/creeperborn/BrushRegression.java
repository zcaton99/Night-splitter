package com.sibcraft.creeperborn;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ServerLevelData;

final class BrushRegression {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        System.out.println("BRUSH_CHECK " + message);
    }

    private static Player player(ServerLevel level) {
        return new Player(level, new GameProfile(UUID.randomUUID(), "BrushTest")) {
            @Override public GameType gameMode() { return GameType.SURVIVAL; }
        };
    }

    static BrushDrawing ladder() {
        byte[] pixels = new byte[BrushDrawing.PIXELS];
        for (int y = 3; y < 21; y++) for (int x = 8; x <= 15; x++) {
            if (x == 8 || x == 15 || y % 4 == 3) pixels[y * BrushDrawing.SIZE + x] = 4;
        }
        return new BrushDrawing("Gold ladder", pixels);
    }

    static BrushDrawing board(String name, boolean propulsion) {
        byte[] pixels = new byte[BrushDrawing.PIXELS];
        for (int y = 3; y < 19; y++) for (int x = 9; x < 15; x++) pixels[y * BrushDrawing.SIZE + x] = 5;
        if (propulsion) for (int y = 16; y < 20; y++) for (int x = 10; x < 14; x++) pixels[y * BrushDrawing.SIZE + x] = 4;
        return new BrushDrawing(name, pixels);
    }

    private static void save(Player p, BrushDrawing drawing) {
        check(BrushBook.save(p, BrushBook.get(p).revision(), -1, drawing).isEmpty(), "Saves " + drawing.name());
    }

    private static void clock(ServerLevel level, int ticks) {
        ((ServerLevelData)level.getLevelData()).setGameTime(level.getGameTime() + ticks);
    }

    static void run(ServerLevel level) {
        Player owner = player(level), sibling = player(level);
        int x = 6, y = 141, z = 6;
        for (int dx = -3; dx <= 3; dx++) for (int dz = -2; dz <= 11; dz++) {
            level.setBlockAndUpdate(new BlockPos(x + dx, y - 1, z + dz), Blocks.STONE.defaultBlockState());
            for (int h = 0; h <= 10; h++) level.setBlockAndUpdate(new BlockPos(x + dx, y + h, z + dz), Blocks.AIR.defaultBlockState());
        }
        for (int h = 0; h < 9; h++) level.setBlockAndUpdate(new BlockPos(x, y + h, z + 3), Blocks.STONE.defaultBlockState());
        owner.snapTo(x + .5, y, z + .5, 0, 0);
        sibling.snapTo(x + 1.5, y, z + .5, 0, 0);
        check(BrushPowers.consume(owner, Relics.brushFruit()) && !BrushPowers.consume(sibling, Relics.brushFruit()), "Brush is the 27th unique world fruit");
        check(CombatNetwork.selection(owner) == BrushPowers.SELECTION && !BrushPowers.canEdit(sibling), "Brush selection owns its input and editing route");
        check(BrushDrawing.capacity(1) == 2 && BrushDrawing.capacity(2) == 4 && BrushDrawing.capacity(3) == 8, "Mastery allows 2, 4 and 8 saved creations");
        check(BrushDrawing.colors(1) < BrushDrawing.colors(2) && BrushDrawing.colors(2) < BrushDrawing.colors(3), "Palette expands at each tier");
        check(board("surfboard", false).kind() == BrushDrawing.Kind.BOARD
            && board("rocket boat", false).kind() == BrushDrawing.Kind.BOOST_BOARD
            && board("fast fan surfboard", true).kind() == BrushDrawing.Kind.BOOST_BOARD
            && board("flying rocket surfboard", true).kind() == BrushDrawing.Kind.FLIGHT,
            "Ride descriptions distinguish plain water, rocket boost and explicit flight");
        check(new BrushDrawing("laser gun", ladder().pixels()).kind() == BrushDrawing.Kind.BLASTER
                && new BrushDrawing("fighting lightning sword", ladder().pixels()).kind() == BrushDrawing.Kind.SWORD,
            "Weapons take precedence over fighter words and use held controls");
        var pistol = new BrushDrawing("Pistol", ladder().pixels());
        var assault = new BrushDrawing("Assault rifle", ladder().pixels());
        var sniper = new BrushDrawing("Laser sniper", ladder().pixels());
        var launcher = new BrushDrawing("Rocket launcher", ladder().pixels());
        check(pistol.kind() == BrushDrawing.Kind.GUN && assault.kind() == BrushDrawing.Kind.ASSAULT
                && sniper.kind() == BrushDrawing.Kind.SNIPER && launcher.kind() == BrushDrawing.Kind.LAUNCHER
                && new BrushDrawing("Bazooka", ladder().pixels()).kind() == BrushDrawing.Kind.LAUNCHER,
            "Gun descriptions recognize pistols, assault rifles, snipers and launchers");
        var laserAr = new BrushDrawing("Laser AR", ladder().pixels());
        var semiAr = new BrushDrawing("Semi auto ar", ladder().pixels());
        check(new BrushDrawing("AR", ladder().pixels()).kind() == BrushDrawing.Kind.ASSAULT
                && new BrushDrawing("ar", ladder().pixels()).kind() == BrushDrawing.Kind.ASSAULT
                && laserAr.kind() == BrushDrawing.Kind.ASSAULT && laserAr.laserShot() && laserAr.automatic()
                && semiAr.kind() == BrushDrawing.Kind.ASSAULT && !semiAr.automatic()
                && new BrushDrawing("Armor", ladder().pixels()).kind() == BrushDrawing.Kind.SCULPTURE,
            "AR is a case-insensitive assault rifle cue that works with modifiers and matches whole words");
        check(assault.automatic() && !new BrushDrawing("Semi auto assault rifle", ladder().pixels()).automatic()
                && sniper.laserShot() && !sniper.automatic() && !launcher.automatic()
                && sniper.kind().shotRange(3) > assault.kind().shotRange(3)
                && assault.kind().shotRange(3) > pistol.kind().shotRange(3),
            "Rifles differ in range and automatic fire while laser remains a modifier");
        var shotgun = new BrushDrawing("Frost auto shotgun", ladder().pixels());
        check(shotgun.kind() == BrushDrawing.Kind.SHOTGUN && shotgun.automatic() && !shotgun.laserShot()
                && new BrushDrawing("Shot gun", ladder().pixels()).kind() == BrushDrawing.Kind.SHOTGUN
                && !new BrushDrawing("Shotgun", ladder().pixels()).automatic()
                && !new BrushDrawing("Semi auto shotgun", ladder().pixels()).automatic()
                && shotgun.kind().shotRange(3) < pistol.kind().shotRange(3),
            "Shotgun recognizes its aliases and modifiers and stays shorter-ranged than a pistol");
        byte[] scope = new byte[BrushDrawing.PIXELS];
        for (int col = 3; col <= 16; col++) scope[4 * BrushDrawing.SIZE + col] = (byte)(col == 3 || col == 16 ? 2 : 9);
        for (int col = 3; col <= 17; col++) scope[8 * BrushDrawing.SIZE + col] = 1;
        check(new BrushDrawing("Sniper", scope).scopeLength() == 9
                && new BrushDrawing("AR", scope).scopeLength() == 9
                && new BrushDrawing("Pistol", scope).scopeLength() == 0,
            "Marked scope length caps at nine pixels and applies only to rifles");
        scope[4 * BrushDrawing.SIZE + 16] = 0;
        scope[4 * BrushDrawing.SIZE + 8] = 2;
        check(new BrushDrawing("Sniper", scope).scopeLength() == 6,
            "A shorter marked scope reads its full span including the caps");
        scope[4 * BrushDrawing.SIZE + 3] = 0;
        check(new BrushDrawing("Sniper", scope).scopeLength() == 0, "A missing scope cap leaves the rifle unscoped");
        var knife = new BrushDrawing("Poison dagger", ladder().pixels());
        var sword = new BrushDrawing("Frost sword", ladder().pixels());
        var spear = new BrushDrawing("Knockback spear", ladder().pixels());
        check(knife.kind() == BrushDrawing.Kind.KNIFE && sword.kind() == BrushDrawing.Kind.SWORD
            && spear.kind() == BrushDrawing.Kind.SPEAR && knife.kind().held() && spear.kind().held()
            && knife.meleeReach() < sword.meleeReach() && sword.meleeReach() < spear.meleeReach(),
            "Daggers, swords and spears use the held attack with distinct ranges");
        byte[] shortBlade = new byte[BrushDrawing.PIXELS];
        shortBlade[0] = 4;
        shortBlade[1] = 4;
        check(new BrushDrawing("Spear", shortBlade).meleeReach() < spear.meleeReach(),
            "Longer weapon drawings increase reach within their weapon class");
        var bush = new BrushDrawing("Hide as oak bush", ladder().pixels());
        var person = new BrushDrawing("Hide as player BrushTest", ladder().pixels());
        check(bush.kind() == BrushDrawing.Kind.DISGUISE && !bush.requestsPlayerSkin()
            && person.requestsPlayerSkin() && person.playerSkinName().equals("BrushTest"),
            "Hide recognizes both nature disguises and an explicit player skin");
        for (String name : List.of("Hide tree", "Hide stone", "Hide water", "Hide leaves")) {
            var nature = new BrushDrawing(name, ladder().pixels());
            check(nature.kind() == BrushDrawing.Kind.DISGUISE && nature.playerSkinName().isEmpty(),
                name + " always uses the painted silhouette");
        }
        check(new BrushDrawing("Hide LanBeta", ladder().pixels()).playerSkinName().equals("LanBeta")
            && new BrushDrawing("Hide as player Stone", ladder().pixels()).playerSkinName().equals("Stone")
            && new BrushDrawing("Hide as player", ladder().pixels()).playerSkinName().isEmpty(),
            "Short form copies named players and explicit form can use a nature word as a username");
        var wolves = new BrushDrawing("Guarding frost wolves", ladder().pixels());
        check(wolves.kind() == BrushDrawing.Kind.FIGHTER && wolves.guarding()
            && wolves.effect() == BrushDrawing.Effect.FROST
            && !new BrushDrawing("Attack wolves", ladder().pixels()).guarding(),
            "Guarding animals can carry effects and differ from hunting animals");
        var fireSnake = new BrushDrawing("attacking fire snake", ladder().pixels());
        check(fireSnake.kind() == BrushDrawing.Kind.FIGHTER && fireSnake.effect() == BrushDrawing.Effect.FIRE,
            "Attack behavior and fire effect can be combined");
        for (String name : List.of("Flying rug", "Fly Rug", "Magic carpet", "Hover mat")) {
            check(new BrushDrawing(name, ladder().pixels()).kind() == BrushDrawing.Kind.FLIGHT,
                name + " is recognized as a flying ride");
        }
        for (String name : List.of("Fighting snake", "Attack snake", "Fight snake")) {
            check(new BrushDrawing(name, ladder().pixels()).kind() == BrushDrawing.Kind.FIGHTER,
                name + " is recognized as an active fighter");
        }
        check(new BrushDrawing("Automatic laser gun", ladder().pixels()).automatic()
                && new BrushDrawing("Auto laser", ladder().pixels()).automatic()
                && !new BrushDrawing("Semi-automatic laser gun", ladder().pixels()).automatic()
                && !new BrushDrawing("Semi auto laser", ladder().pixels()).automatic(),
            "Automatic names repeat, and semi-auto takes precedence over auto");
        check(ladder().detail() > new BrushDrawing("Ladder", new byte[BrushDrawing.PIXELS]).detail(), "Functional strokes earn detail");
        save(owner, ladder());
        save(owner, board("Surfboard", false));
        check(!BrushBook.save(owner, 0, 0, ladder()).isEmpty() &&
              BrushBook.save(owner, BrushBook.get(owner).revision(), -1, ladder()).contains("full"), "Old edits and a third drawing at tier one are rejected");
        check(BrushPowers.summon(owner, 0).contains("Climbable ladder"), "Saved ladder takes shape against a real wall");
        sibling.snapTo(x + .5, y + 2, z + 2.66, 0, 0);
        check(sibling.onClimbable(), "A sibling can use the same painted ladder");
        check(level.getBlockState(new BlockPos(x, y + 2, z + 2)).isAir(), "The ladder never edits the wall or adjacent air");
        check(BrushPowers.summon(owner, 0).contains("put away") && !sibling.onClimbable(), "Reusing the summon binding removes the ladder");

        clock(level, 40);
        check(BrushPowers.summon(owner, 0).contains("Climbable ladder"), "Resummon the ladder to test damage");
        PaintedCreation body = level.getEntitiesOfClass(PaintedCreation.class, owner.getBoundingBox().inflate(10))
            .stream().findFirst().orElseThrow();
        var zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
        zombie.setNoAi(true);
        zombie.snapTo(x + 1.5, y, z + 1.5, 0, 0);
        level.addFreshEntity(zombie);
        while (level.getGameTime() % 10 != 0) clock(level, 1);
        BrushPowers.tickPlayer(owner);
        check(zombie.getTarget() == body && body.isPickable(), "An idle hostile mob targets the physical painting");
        float originalHealth = body.getHealth();
        check(body.hurtServer(level, zombie.damageSources().mobAttack(zombie), 3)
                && body.getHealth() < originalHealth && !body.isRemoved(), "A hostile hit drains the painting's own health");
        check(!body.hurtServer(level, owner.damageSources().playerAttack(owner), 4),
            "The painter's own hits leave the creation intact");
        body.damageCooldownTime = 0;
        check(body.hurtServer(level, sibling.damageSources().playerAttack(sibling), 100)
                && body.isRemoved() && !sibling.onClimbable(), "A different player can destroy the painting and remove the ladder");
        check(BrushBook.get(owner).drawings().size() == 2, "Destroying an active painting keeps the saved sketches");
        byte[] smallPixels = new byte[BrushDrawing.PIXELS];
        smallPixels[0] = 1;
        BrushDrawing smallLadder = new BrushDrawing("Simple ladder", smallPixels);
        check(BrushPowers.health(ladder(), 1) > BrushPowers.health(smallLadder, 1)
                && BrushPowers.health(ladder(), 3) > BrushPowers.health(ladder(), 1),
            "Drawing detail and mastery each raise painting health");
        zombie.discard();

        BrushPowers.grant(owner, 2);
        save(owner, board("Fast fan surfboard", true));
        save(owner, board("Flying rocket surfboard", true));
        check(BrushBook.get(owner).slots().equals(List.of(0, 1, 2, 3)), "All four summon bindings can be equipped");
        int revision = BrushBook.get(owner).revision();
        check(BrushBook.equip(owner, revision, 2, 0).isEmpty(), "Wheel changes any binding without deleting its earlier drawing");
        check(BrushBook.save(owner, revision + 1, 0, ladder()).isEmpty(), "Overwriting a saved drawing preserves its bindings");
        BrushPowers.grant(owner, 3);
        for (String name : List.of("Painted tank", "Paint fighter", "Coral shield", "Sheep disguise")) {
            save(owner, new BrushDrawing(name, ladder().pixels()));
        }
        check(BrushBook.get(owner).drawings().size() == 8, "Full mastery persists eight drawings");
        FruitClaims.load(level.getServer());
        BrushBook.load(level.getServer());
        check(BrushPowers.unlocked(owner) && BrushBook.get(owner).slots().equals(List.of(0, 1, 0, 3))
              && BrushBook.get(owner).drawings().get(3).kind() == BrushDrawing.Kind.FLIGHT, "Palette art, key bindings and ownership survive a world-ledger reload");

        for (int xx = 10; xx <= 15; xx++) for (int zz = 2; zz <= 8; zz++) {
            level.setBlockAndUpdate(new BlockPos(xx, y - 2, zz), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(xx, y - 1, zz), Blocks.WATER.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(xx, y, zz), Blocks.AIR.defaultBlockState());
        }
        clock(level, 35);
        owner.snapTo(12.5, y, .5, 0, 35);
        String water = BrushPowers.summon(owner, 1);
        check(water.contains("Water ride") && BrushPowers.hidesBoard(owner.getVehicle()) && !owner.getAbilities().mayfly,
            "Painted water board seats its rider on the surface: " + water);
        BrushPowers.summon(owner, 1);
        check(owner.getVehicle() == null, "Put away a surfboard to dismount");
        owner.snapTo(x + .5, y, z + .5, 0, 0);

        clock(level, 35);
        check(BrushPowers.summon(owner, 3).contains("Flying ride") && owner.getAbilities().flying, "Rocket board grants usable flight");
        owner.removeTag("cb_mode_fruit");
        BrushPowers.tickPlayer(owner);
        check(!owner.getAbilities().mayfly && !owner.getAbilities().flying, "Switching powers removes Brush flight");
        check(level.getEntitiesOfClass(Display.BlockDisplay.class, owner.getBoundingBox().inflate(12)).stream()
                 .noneMatch(e -> e.getCustomName() != null && e.getCustomName().getString().startsWith(BrushPowers.ART_PREFIX)),
            "Finished creations leave no display entities");
        owner.addTag("cb_mode_fruit");
        int beforeDelete = BrushBook.get(owner).revision();
        check(!BrushBook.delete(owner, beforeDelete - 1, 0).isEmpty()
                && BrushBook.delete(owner, beforeDelete, 0).isEmpty()
                && BrushBook.get(owner).slots().equals(List.of(-1, 0, -1, 2)),
            "Deleting uses the current revision, clears that drawing's bindings and remaps the rest");
        save(owner, new BrushDrawing("Trampoline", ladder().pixels()));
        clock(level, 35);
        owner.snapTo(x + 2.5, y + 7, z + .5, 0, 60);
        check(BrushPowers.summon(owner, 0).contains("trampoline"), "Can place a trampoline by aiming down from a ledge");
        owner.snapTo(x + 2.5, y, z + 5.5, 0, 0);
        owner.setOnGround(true);
        check(BrushPowers.damage(owner, owner.damageSources().fall(), 8) == 0,
            "A drop onto the trampoline catches the fall before taking damage");
        BrushPowers.tickPlayer(owner);
        check(owner.getDeltaMovement().y > 1, "Landing on the trampoline launches the rider");

        int paintRevision = BrushBook.get(owner).revision();
        check(BrushBook.save(owner, paintRevision, 7, new BrushDrawing("Fire laser gun", ladder().pixels())).isEmpty(),
            "A trampoline sketch can be edited into an equipped laser gun");
        clock(level, 35);
        owner.snapTo(x + .5, y, z + .5, 0, 0);
        // Use a different binding so this summon replaces the active trampoline.
        check(BrushBook.equip(owner, BrushBook.get(owner).revision(), 2, 7).isEmpty()
                && BrushPowers.summon(owner, 2).contains("Held laser"), "Laser gun summons as a held painting");
        var target = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
        target.setNoAi(true);
        target.snapTo(x + .5, y, z + 2.8, 0, 0);
        level.addFreshEntity(target);
        BrushPowers.useWeapon(owner, false);
        check(target.getHealth() < target.getMaxHealth() && target.isOnFire(), "Aimed fire laser hits and ignites the target");
        target.discard();
        String[] effects = {"Venom laser gun", "Frost sword", "Shockwave blaster"};
        for (int i = 0; i < effects.length; i++) {
            BrushPowers.summon(owner, 2);
            int revisionForWeapon = BrushBook.get(owner).revision();
            check(BrushBook.save(owner, revisionForWeapon, 7, new BrushDrawing(effects[i], ladder().pixels())).isEmpty(),
                "Save the new effect on an equipped weapon");
            clock(level, 35);
            check(BrushPowers.summon(owner, 2).contains("Held"), "Summon " + effects[i]);
            var victim = EntityTypes.CREEPER.create(level, EntitySpawnReason.TRIGGERED);
            victim.setNoAi(true);
            victim.snapTo(x + .5, y, z + 2.8, 0, 0);
            level.addFreshEntity(victim);
            BrushPowers.useWeapon(owner, false);
            if (effects[i].contains("blaster")) {
                check(victim.getHealth() == victim.getMaxHealth(), "Plain blaster fires a traveling shot");
                BrushPowers.tickPellets();
            }
            check(victim.getHealth() < victim.getMaxHealth(), effects[i] + " damages the target");
            boolean effectApplied = switch (i) {
                case 0 -> victim.hasEffect(MobEffects.POISON);
                case 1 -> victim.hasEffect(MobEffects.SLOWNESS);
                default -> victim.getDeltaMovement().z > .8;
            };
            check(effectApplied, effects[i] + " applies its named effect on impact");
            if (i == 1) check(owner.isSwinging(), "A painted sword starts the normal hand swing");
            if (i == 0) {
                float afterClick = victim.getHealth();
                clock(level, 13);
                victim.damageCooldownTime = 0;
                BrushPowers.useWeapon(owner, true);
                check(victim.getHealth() == afterClick, "Semi-auto ignores held-repeat requests");
            }
            victim.discard();
        }
        BrushPowers.summon(owner, 2);
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7,
                new BrushDrawing("Auto laser gun", ladder().pixels())).isEmpty(), "Store an automatic laser");
        clock(level, 35);
        check(BrushPowers.summon(owner, 2).contains("Hold left-click"), "Auto laser exposes the hold control");
        var autoTarget = EntityTypes.CREEPER.create(level, EntitySpawnReason.TRIGGERED);
        autoTarget.setNoAi(true);
        autoTarget.snapTo(x + .5, y, z + 2.8, 0, 0);
        level.addFreshEntity(autoTarget);
        BrushPowers.useWeapon(owner, false);
        float firstShot = autoTarget.getHealth();
        clock(level, 5);
        autoTarget.damageCooldownTime = 0;
        BrushPowers.useWeapon(owner, true);
        check(autoTarget.getHealth() == firstShot, "Auto laser still enforces its fire interval");
        clock(level, 1);
        BrushPowers.useWeapon(owner, true);
        check(autoTarget.getHealth() < firstShot, "Holding attack fires the automatic laser again");
        autoTarget.discard();

        BrushPowers.summon(owner, 2);
        clock(level, 35);
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7, shotgun).isEmpty()
                && BrushPowers.summon(owner, 2).contains("Hold left-click"), "Equip an automatic ink shotgun");
        // Put the spread targets beyond the earlier ladder fixture.
        owner.snapTo(x + .5, y, z + 4.5, 0, 0);
        var left = EntityTypes.CREEPER.create(level, EntitySpawnReason.TRIGGERED);
        var right = EntityTypes.CREEPER.create(level, EntitySpawnReason.TRIGGERED);
        for (var dummy : List.of(left, right)) {
            dummy.setNoAi(true);
            double side = dummy == left ? -1 : 1;
            dummy.snapTo(x + .5 + side * 1.1, y, z + 10.5, 0, 0);
            level.addFreshEntity(dummy);
        }
        BrushPowers.useWeapon(owner, false);
        for (int tick = 0; tick < 3; tick++) BrushPowers.tickPellets();
        check(left.getHealth() < left.getMaxHealth() && right.getHealth() < right.getMaxHealth()
                && left.hasEffect(MobEffects.SLOWNESS) && right.hasEffect(MobEffects.SLOWNESS),
            "One shotgun spread hits targets on both sides of the crosshair and applies Frost");
        float afterShotgun = left.getHealth();
        left.damageCooldownTime = 0;
        clock(level, 10);
        BrushPowers.useWeapon(owner, true);
        for (int tick = 0; tick < 3; tick++) BrushPowers.tickPellets();
        check(left.getHealth() < afterShotgun, "Holding attack fires the automatic shotgun again");
        left.discard();
        right.discard();
        owner.snapTo(x + .5, y, z + .5, 0, 0);

        BrushPowers.summon(owner, 2);
        clock(level, 35);
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7, pistol).isEmpty()
                && BrushPowers.summon(owner, 2).contains("Held ink pistol"), "Equip a pistol for the headshot check");
        float[] pistolHits = new float[2];
        for (int i = 0; i < pistolHits.length; i++) {
            var dummy = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
            dummy.setNoAi(true);
            dummy.snapTo(x + .5, y + (i == 0 ? 0 : .75), z + 2.8, 0, 0);
            level.addFreshEntity(dummy);
            clock(level, 15);
            BrushPowers.useWeapon(owner, false);
            BrushPowers.tickPellets();
            pistolHits[i] = dummy.getMaxHealth() - dummy.getHealth();
            dummy.discard();
        }
        check(pistolHits[1] > 0 && Math.abs(pistolHits[0] / pistolHits[1] - 1.5) < .01,
            "A pistol headshot deals 50 percent more damage than a torso shot");
        BrushPowers.summon(owner, 2);

        int arenaX = x + 14;
        for (int dx = -4; dx <= 4; dx++) for (int dz = 0; dz <= 21; dz++) {
            level.setBlockAndUpdate(new BlockPos(arenaX + dx, y - 1, z + dz), Blocks.STONE.defaultBlockState());
            for (int dy = 0; dy < 3; dy++)
                level.setBlockAndUpdate(new BlockPos(arenaX + dx, y + dy, z + dz), Blocks.AIR.defaultBlockState());
        }
        for (int dx = -1; dx <= 1; dx++) for (int dy = 0; dy <= 1; dy++)
            level.setBlockAndUpdate(new BlockPos(arenaX + dx, y + dy, z + 7), Blocks.STONE.defaultBlockState());

        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7, fireSnake).isEmpty(),
            "The equipped weapon sketch can be edited into an attacking fire snake");
        owner.snapTo(arenaX + .5, y, z + .5, 0, 0);
        clock(level, 35);
        check(BrushPowers.summon(owner, 0).contains("Paint fighter"), "Summons a mobile fighter for the pursuit test");
        var quarry = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
        quarry.setNoAi(true);
        quarry.snapTo(arenaX + .5, y, z + 17.5, 0, 0);
        level.addFreshEntity(quarry);
        PaintedCreation hunter = level.getEntitiesOfClass(PaintedCreation.class, owner.getBoundingBox().inflate(8))
            .stream().findFirst().orElseThrow();
        owner.addTag("cb_unlock_fire");
        check(Progress.cycle(owner) == Element.FIRE && !BrushPowers.canEdit(owner),
            "Select an element while a painted fighter is out");
        boolean tracked = false, reachedAroundWall = false;
        for (int step = 0; step < 160 && quarry.getHealth() == quarry.getMaxHealth(); step++) {
            clock(level, 1);
            hunter.tick();
            BrushPowers.tickPlayer(owner);
            tracked |= hunter.getTarget() == quarry;
            reachedAroundWall |= hunter.getZ() > z + 8;
        }
        check(tracked && reachedAroundWall && quarry.getHealth() < quarry.getMaxHealth() && quarry.isOnFire(),
            "The painted fighter keeps hunting and landing attacks while the owner uses an element");
        owner.addTag("cb_mode_fruit");
        BrushPowers.tickPlayer(owner);
        check(BrushPowers.selected(owner) && hunter.isAlive(), "Returning to Brush keeps the same summoned fighter");
        quarry.discard();
        check(BrushPowers.summon(owner, 0).contains("put away"), "Dismiss the hunter before the fence fixture");

        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7,
                new BrushDrawing("Ink fence", ladder().pixels())).isEmpty(), "Save a stationary fence");
        clock(level, 35);
        check(BrushPowers.summon(owner, 2).contains("Solid fence"), "Fence gets its own solid creation type");
        var fence = level.getEntitiesOfClass(PaintedCreation.class, owner.getBoundingBox().inflate(8))
            .stream().filter(bodyCandidate -> bodyCandidate.canBeCollidedWith(null)).findFirst().orElseThrow();
        var walker = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
        walker.setNoAi(true);
        walker.snapTo(fence.getX(), y, fence.getZ() - 1.8, 0, 0);
        level.addFreshEntity(walker);
        var fenceCell = fence.blockPosition();
        var pathing = new net.minecraft.world.level.pathfinder.PathfindingContext(level, walker);
        check(pathing.getPathTypeFromState(fenceCell.getX(), fenceCell.getY(), fenceCell.getZ())
                == net.minecraft.world.level.pathfinder.PathType.BLOCKED, "Mob navigation sees the painted fence as blocked");
        walker.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(0, 0, 3));
        check(walker.getZ() < fence.getZ(), "A walking mob cannot pass through the painted fence");
        walker.snapTo(fence.getX() + 2.5, y, fence.getZ() - 1.8, 0, 0);
        walker.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(0, 0, 3));
        check(walker.getZ() > fence.getZ(), "A walking mob can pass around a painted fence");
        check(fence.hurtServer(level, walker.damageSources().mobAttack(walker), 100) && fence.isRemoved(),
            "A hostile mob can break the fence into ink");
        check(level.getBlockState(fenceCell).isAir(), "The painted barrier leaves the world blocks untouched");
        walker.discard();
        byte[] cats = new byte[BrushDrawing.PIXELS];
        for (int row = 8; row <= 11; row++) for (int col = 2; col <= 6; col++) {
            cats[row * BrushDrawing.SIZE + col] = 1;
            cats[row * BrushDrawing.SIZE + col + 12] = 4;
        }
        BrushDrawing pack = new BrushDrawing("Attack cats", cats);
        check(pack.fighterPieces().size() == 2, "A blank gap separates two fighter silhouettes");
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7, pack).isEmpty(), "Save two cats in one sketch");
        clock(level, 35);
        check(BrushPowers.summon(owner, 2).contains("2 paint fighters"), "Two sketches each get their own body");
        var catsInWorld = level.getEntitiesOfClass(PaintedCreation.class, owner.getBoundingBox().inflate(8));
        check(catsInWorld.size() == 2 && catsInWorld.getFirst().distanceToSqr(catsInWorld.getLast()) > 1,
            "Cats spawn apart, side by side");
        var firstPrey = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
        var otherPrey = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
        firstPrey.snapTo(arenaX - 2.5, y, z + 5, 0, 0);
        otherPrey.snapTo(arenaX + 3.5, y, z + 5, 0, 0);
        level.addFreshEntity(firstPrey);
        level.addFreshEntity(otherPrey);
        for (int i = 0; i < 12; i++) {
            clock(level, 1);
            BrushPowers.tickPlayer(owner);
        }
        check(catsInWorld.getFirst().getTarget() != null && catsInWorld.getLast().getTarget() != null
                && catsInWorld.getFirst().getTarget() != catsInWorld.getLast().getTarget(),
            "The painted cats prefer separate hostile targets when both are available");
        firstPrey.discard();
        for (int i = 0; i < 12; i++) {
            clock(level, 1);
            BrushPowers.tickPlayer(owner);
        }
        check(catsInWorld.stream().allMatch(cat -> cat.getTarget() == otherPrey),
            "Both painted cats can focus on the last hostile target");
        check(catsInWorld.getFirst().hurtServer(level, otherPrey.damageSources().mobAttack(otherPrey), 100)
            && catsInWorld.getFirst().isRemoved() && catsInWorld.getLast().isAlive(), "A cat can shatter while its companion survives");
        otherPrey.discard();
        BrushPowers.summon(owner, 2);

        byte[] snakes = new byte[BrushDrawing.PIXELS];
        for (int i = 0; i < 11; i++) {
            int col = i < 6 ? 3 : 14;
            int row = (i < 6 ? i : i - 6) * 4;
            byte pigment = (byte)(i < 6 ? 1 : 4);
            for (int j = 0; j < 6; j++) snakes[(row + 2) * BrushDrawing.SIZE + col + j] = pigment;
            snakes[(row + 1) * BrushDrawing.SIZE + col] = pigment;
            snakes[(row + 1) * BrushDrawing.SIZE + col + 5] = pigment;
            snakes[row * BrushDrawing.SIZE + col] = pigment;
        }
        var snakePack = new BrushDrawing("Attack snakes", snakes);
        check(snakePack.fighterPieces().size() == 11, "Two columns of stacked snakes split into eleven pieces");
        owner.snapTo(arenaX + .5, y, z + 9.5, 0, 0);
        clock(level, 35);
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7, snakePack).isEmpty()
                && BrushPowers.summon(owner, 2).contains("11 paint fighters"), "Eleven snakes spawn from the saved painting");
        var swarm = level.getEntitiesOfClass(PaintedCreation.class, owner.getBoundingBox().inflate(12));
        check(swarm.size() == 11 && swarm.stream().map(PaintedCreation::getX).distinct().count() == 2
                && swarm.stream().map(PaintedCreation::getZ).distinct().count() == 6,
            "Eleven fighters keep the canvas columns and rows with distinct positions");
        BrushPowers.summon(owner, 2);
        clock(level, 35);
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7,
                new BrushDrawing("Guard snakes", snakes)).isEmpty()
                && BrushPowers.summon(owner, 2).contains("11 paint fighters"), "Spawn the guard pack");
        Progress.cycle(owner);
        BrushPowers.tickPlayer(owner);
        check(level.getEntitiesOfClass(PaintedCreation.class, owner.getBoundingBox().inflate(12)).size() == 11,
            "The guard pack stays out after switching to an element");
        clock(level, 1000);
        BrushPowers.tickPlayer(owner);
        check(level.getEntitiesOfClass(PaintedCreation.class, owner.getBoundingBox().inflate(12)).isEmpty(),
            "Guards still run out of ink while their painter is using an element");
        owner.addTag("cb_mode_fruit");

        owner.snapTo(arenaX + .5, y, z + 4.5, 0, 0);
        var blastWall = new BlockPos(arenaX, y + 1, z + 7);
        for (int dx = -1; dx <= 1; dx++) for (int dy = 0; dy <= 1; dy++)
            level.setBlockAndUpdate(new BlockPos(arenaX + dx, y + dy, z + 7), Blocks.STONE.defaultBlockState());
        var exposed = EntityTypes.CREEPER.create(level, EntitySpawnReason.TRIGGERED);
        var behindWall = EntityTypes.CREEPER.create(level, EntitySpawnReason.TRIGGERED);
        exposed.setNoAi(true);
        behindWall.setNoAi(true);
        exposed.snapTo(arenaX + 2.1, y, z + 6.0, 0, 0);
        behindWall.snapTo(arenaX + .5, y, z + 8.3, 0, 0);
        level.addFreshEntity(exposed);
        level.addFreshEntity(behindWall);
        clock(level, 40);
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7, launcher).isEmpty()
                && BrushPowers.summon(owner, 2).contains("Held rocket launcher"), "A painted rocket launcher equips");
        BrushPowers.useWeapon(owner, false);
        check(exposed.getHealth() == exposed.getMaxHealth(), "The rocket takes time to travel");
        BrushPowers.tickPellets();
        BrushPowers.tickPellets();
        check(exposed.getHealth() < exposed.getMaxHealth() && behindWall.getHealth() == behindWall.getMaxHealth()
                && level.getBlockState(blastWall).is(Blocks.STONE), "Rocket splash hits nearby enemies with a clear line and preserves blocks");
        BrushPowers.summon(owner, 2);
        exposed.discard();
        behindWall.discard();

        int buildX = arenaX + 13;
        for (int dx = -1; dx <= 1; dx++) for (int dz = 0; dz <= 12; dz++) {
            for (int dy = -1; dy <= 5; dy++) level.setBlockAndUpdate(new BlockPos(buildX + dx, y + dy, z + dz),
                dy == -1 && (dz < 2 || dz > 8) ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        owner.snapTo(buildX + .5, y, z + 1.5, 0, 0);
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7, new BrushDrawing("Bridge", ladder().pixels())).isEmpty(),
            "Save a bridge");
        clock(level, 35);
        check(BrushPowers.summon(owner, 2).contains("Walkable bridge"), "Bridge spans a gap between solid ground");
        var bridgeArt = level.getEntitiesOfClass(Display.BlockDisplay.class, owner.getBoundingBox().inflate(12),
            art -> art.getCustomName() != null && art.getCustomName().getString().startsWith(BrushPowers.ART_PREFIX + "BRIDGE|"))
            .getFirst();
        check(bridgeArt.getInterpolatedBoundingBox(1).contains(buildX + .5, y - .05, z + 8.8),
            "The bridge draw bounds cover the far end of a seven-block deck");
        var traveler = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
        traveler.snapTo(buildX + .5, y + .2, z + 3.5, 0, 0);
        level.addFreshEntity(traveler);
        traveler.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(0, -.6, 0));
        check(traveler.getY() >= y - .01 && level.getBlockState(new BlockPos(buildX, y - 1, z + 3)).isAir(),
            "Bridge supports a mob over open air without filling the gap with blocks");
        traveler.discard();
        BrushPowers.summon(owner, 2);
        for (int dz = 2; dz <= 8; dz++)
            level.setBlockAndUpdate(new BlockPos(buildX, y - 1, z + dz), Blocks.STONE.defaultBlockState());
        for (int dz = 7; dz <= 10; dz++) for (int dy = 0; dy <= 1; dy++)
            level.setBlockAndUpdate(new BlockPos(buildX, y + dy, z + dz), Blocks.STONE.defaultBlockState());
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7, new BrushDrawing("Stairs", ladder().pixels())).isEmpty(),
            "Save stairs");
        clock(level, 35);
        owner.snapTo(buildX + .5, y, z + 1.5, 0, 35);
        check(BrushPowers.summon(owner, 2).contains("Walkable stairs"),
            "Facing the ledge builds stairs even when the crosshair hits the ground");
        var stairs = level.getEntitiesOfClass(PaintedCreation.class, owner.getBoundingBox().inflate(10))
            .stream().map(PaintedCreation::getBoundingBox).sorted(java.util.Comparator.comparingDouble(box -> box.maxY)).toList();
        check(stairs.size() == 4 && Math.abs(stairs.getFirst().maxY - y - .5) < .02
                && Math.abs(stairs.getLast().maxY - y - 2) < .02 && stairs.getFirst().minZ < stairs.getLast().minZ,
            "Four walkable half-steps connect to a two-block ledge");
        var climber = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
        climber.snapTo(buildX + .5, y, z + 1.5, 0, 0);
        level.addFreshEntity(climber);
        for (int tick = 0; tick < 23; tick++) {
            climber.setOnGround(true);
            climber.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(0, -.08, .28));
        }
        check(climber.getY() >= y + 1.99 && climber.getZ() > z + 7, "Ordinary walking crosses the painted steps onto the ledge");
        climber.discard();
        BrushPowers.summon(owner, 2);
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7, new BrushDrawing("Jet pack", ladder().pixels())).isEmpty(),
            "Save a wearable jetpack");
        clock(level, 35);
        owner.snapTo(buildX + .5, y, z + 1.5, 0, 0);
        String jetpack = BrushPowers.summon(owner, 2);
        check(jetpack.contains("Worn jetpack"), "Equip a jetpack: " + jetpack);
        check(owner.getAbilities().flying, "Jetpack grants flight");
        var jetpackArt = level.getEntitiesOfClass(Display.BlockDisplay.class, owner.getBoundingBox().inflate(3),
            art -> art.getCustomName() != null && art.getCustomName().getString().startsWith(BrushPowers.ART_PREFIX + "JETPACK|"))
            .getFirst();
        var behind = jetpackArt.position().subtract(owner.getPosition(1));
        var forward = net.minecraft.world.phys.Vec3.directionFromRotation(0, owner.getViewYRot(1));
        check(behind.dot(forward) < -.30 && Math.abs(behind.y - .77) < .01,
            "Jetpack anchors behind the owner at torso height");
        BrushPowers.summon(owner, 2);
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7,
                new BrushDrawing("Flying hat", ladder().pixels())).isEmpty(), "Save a flying hat");
        clock(level, 35);
        check(BrushPowers.summon(owner, 2).contains("Flying hat") && owner.getAbilities().flying
                && BrushPowers.attachedPosition(BrushDrawing.Kind.FLYING_HAT, owner, 1).y > owner.getEyeY(),
            "Flying hat grants flight while worn above the eyes");
        BrushPowers.summon(owner, 2);
        byte[] boots = new byte[BrushDrawing.PIXELS];
        for (int row = 8; row < 14; row++) for (int col = 3; col < 8; col++) {
            boots[row * BrushDrawing.SIZE + col] = 1;
            boots[row * BrushDrawing.SIZE + col + 12] = 4;
        }
        var shoes = new BrushDrawing("Flying shoes", boots);
        check(shoes.shoePieces().getFirst().bounds().maxX() == 7
                && shoes.shoePieces().getLast().bounds().minX() == 15,
            "A two-shoe drawing assigns the distinct left and right silhouettes only once");
        byte[] joined = boots.clone();
        for (int col = 7; col <= 15; col++) joined[13 * BrushDrawing.SIZE + col] = 1;
        var joinedShoes = new BrushDrawing("Flying shoes", joined).shoePieces();
        check(joinedShoes.getFirst().bounds().maxX() < joinedShoes.getLast().bounds().minX()
                && joinedShoes.getLast().pixels()[8 * BrushDrawing.SIZE + 17] == 4,
            "Separate cuffs preserve left and right boot colors when their soles touch");
        byte[] pistolProfile = new byte[BrushDrawing.PIXELS];
        for (int col = 2; col <= 14; col++) pistolProfile[5 * BrushDrawing.SIZE + col] = 1;
        for (int row = 6; row <= 12; row++) pistolProfile[row * BrushDrawing.SIZE + 13] = 1;
        var rearGrip = new BrushDrawing("Pistol", pistolProfile);
        check(rearGrip.muzzleLeft() && rearGrip.grip().x() > 0 && rearGrip.grip().y() > 0,
            "A rear grip anchors the pistol and points its barrel forward");
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7, shoes).isEmpty(), "Save flying shoes");
        clock(level, 35);
        check(BrushPowers.summon(owner, 2).contains("Flying shoes") && owner.getAbilities().flying
                && level.getEntitiesOfClass(PaintedCreation.class, owner.getBoundingBox().inflate(2)).size() == 2
                && BrushPowers.footPosition(owner, 1, -1).distanceTo(BrushPowers.footPosition(owner, 1, 1)) > .24,
            "Flying shoes grant flight and appear on two distinct feet");
        owner.snapTo(buildX + 1.5, y + 3, z + 3.5, 0, 0);
        BrushPowers.tickPlayer(owner);
        var movingShoes = level.getEntitiesOfClass(PaintedCreation.class, owner.getBoundingBox().inflate(.5));
        check(movingShoes.size() == 2 && movingShoes.stream().allMatch(shoe ->
                shoe.distanceToSqr(owner) < .12),
            "Both shoes follow the player when flying away from the summon point");
        BrushPowers.summon(owner, 2);
        owner.walkAnimation.update(.6f, 1, 1);
        check(BrushPowers.footPitch(owner, 1, -1) == -BrushPowers.footPitch(owner, 1, 1)
                && BrushPowers.footPosition(owner, 1, -1).z != BrushPowers.footPosition(owner, 1, 1).z,
            "Shoe anchors follow opposite legs through the walking motion");
        owner.walkAnimation.stop();
        owner.snapTo(buildX + .5, y, z + 1.5, 0, 0);
        check(new BrushDrawing("Top hat", ladder().pixels()).kind() == BrushDrawing.Kind.HAT
                && new BrushDrawing("Fox mask", ladder().pixels()).kind() == BrushDrawing.Kind.MASK,
            "Hats and ordinary masks are headwear");
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7,
                new BrushDrawing("Scuba mask", ladder().pixels())).isEmpty(), "Save a painted scuba mask");
        clock(level, 35);
        check(BrushPowers.summon(owner, 2).contains("Scuba mask") && WaterRules.scuba(owner),
            "A summoned scuba mask grants temporary water protection");
        for (int dy = 0; dy < 3; dy++)
            level.setBlockAndUpdate(new BlockPos(buildX + 2, y + dy, z + 2), Blocks.WATER.defaultBlockState());
        owner.snapTo(buildX + 2.5, y, z + 2.5, 0, 0);
        owner.setAirSupply(10);
        WaterRules.apply(owner);
        BrushPowers.tickPlayer(owner);
        check(WaterRules.submerged(owner) && WaterRules.scuba(owner) && owner.canBreatheUnderwater()
                && owner.getAirSupply() == owner.getMaxAirSupply(), "Scuba remains equipped and supplies air underwater");
        clock(level, 1800);
        BrushPowers.tickPlayer(owner);
        check(!WaterRules.scuba(owner) && WaterRules.suppressed(owner), "Water protection ends when the painted ink expires");
        owner.snapTo(buildX + .5, y, z + .5, 0, 0);
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7, bush).isEmpty()
                && BrushPowers.summon(owner, 2).contains("Painted disguise") && owner.isInvisible(),
            "Nature disguise hides the player behind their painted silhouette");
        BrushPowers.summon(owner, 2);
        check(!owner.isInvisible(), "Putting away the nature disguise restores the wearer");
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7, person).isEmpty(),
            "Save a named player disguise");
        clock(level, 35);
        check(BrushPowers.summon(owner, 2).contains("online") && !owner.isInvisible(),
            "An unavailable player skin leaves the wearer's appearance intact");

        var mirror = new BrushDrawing("Mirror shield", ladder().pixels());
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 7, mirror).isEmpty()
                && BrushPowers.summon(owner, 2).contains("Reflecting mirror"), "Mirror can be worn like a shield");
        var mirrorZombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
        mirrorZombie.snapTo(owner.getX(), y, owner.getZ() + 2, 0, 0);
        float hp = mirrorZombie.getHealth();
        float through = BrushPowers.damage(owner, mirrorZombie.damageSources().mobAttack(mirrorZombie), 8);
        check(through < 8 && mirrorZombie.getHealth() < hp, "Mirror returns part of a frontal melee hit");
        var arrow = EntityTypes.ARROW.create(level, EntitySpawnReason.TRIGGERED);
        arrow.setOwner(mirrorZombie);
        arrow.setDeltaMovement(0, 0, -1);
        check(BrushPowers.reflectArrow(arrow, owner) == owner, "Mirror intercepts a frontal arrow");
        arrow.setDeltaMovement(0, 0, 1);
        check(BrushPowers.reflectArrow(arrow, owner) == null, "An arrow from behind passes the mirror");
        mirrorZombie.discard();
        arrow.discard();
        BrushPowers.summon(owner, 2);
        owner.snapTo(arenaX + .5, y, z + 9.5, 0, 0);
        var loadout = List.of(new BrushDrawing("Guard cat", ladder().pixels()), new BrushDrawing("Ink fence", ladder().pixels()),
            new BrushDrawing("Flying shoes", ladder().pixels()), pistol);
        for (int i = 0; i < loadout.size(); i++) {
            check(BrushBook.save(owner, BrushBook.get(owner).revision(), 4 + i, loadout.get(i)).isEmpty()
                    && BrushBook.equip(owner, BrushBook.get(owner).revision(), i, 4 + i).isEmpty(),
                "Equip " + loadout.get(i).name() + " on its own summon binding");
        }
        clock(level, 35);
        check(BrushPowers.summon(owner, 0).contains("Paint fighter")
                && BrushPowers.summon(owner, 1).contains("Solid fence")
                && BrushPowers.summon(owner, 2).contains("Flying shoes")
                && BrushPowers.summon(owner, 3).contains("Held ink pistol"),
            "Guard, barrier, flight gear and weapon can all be summoned in the same tick");
        BrushPowers.tickPlayer(owner);
        var equipped = level.getEntitiesOfClass(PaintedCreation.class, owner.getBoundingBox().inflate(6));
        check(equipped.size() == 5 && owner.getAbilities().flying
                && !((BrushFootwearData)owner).creeperborn$leftShoe().isEmpty()
                && BrushPowers.barrierBounds(level).size() == 1,
            "Drawing the pistol leaves the guard, fence, and both flying boots active");
        var loadoutFence = equipped.stream().filter(part -> part.canBeCollidedWith(null)).findFirst().orElseThrow();
        var attacker = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
        check(loadoutFence.hurtServer(level, attacker.damageSources().mobAttack(attacker), 100)
                && BrushPowers.barrierBounds(level).isEmpty() && owner.getAbilities().flying,
            "A broken barrier is removed independently of the player's flight gear");
        check(BrushPowers.summon(owner, 3).contains("put away") && owner.getAbilities().flying
                && !((BrushFootwearData)owner).creeperborn$leftShoe().isEmpty(),
            "Putting the weapon away keeps the flying boots equipped");
        check(BrushPowers.summon(owner, 2).contains("put away") && !owner.getAbilities().flying,
            "Putting the boots away restores flight independently");
        clock(level, 35);
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), 6, new BrushDrawing("Jetpack", ladder().pixels())).isEmpty()
                && BrushPowers.summon(owner, 2).contains("Worn jetpack")
                && BrushPowers.summon(owner, 3).contains("Held ink pistol") && owner.getAbilities().flying,
            "Drawing the pistol while wearing a jetpack preserves flight");
        attacker.setNoAi(true);
        attacker.snapTo(arenaX + .5, y, z + 12, 0, 0);
        level.addFreshEntity(attacker);
        BrushPowers.useWeapon(owner, false);
        BrushPowers.tickPellets();
        check(attacker.getHealth() < attacker.getMaxHealth(), "A gun can still fire with a guard and flight gear active");
        attacker.discard();
        PlayerReset.apply(owner);
        check(BrushBook.get(owner) == BrushBook.EMPTY && FruitClaims.owner("brush") == null
                && level.getEntitiesOfClass(PaintedCreation.class, owner.getBoundingBox().inflate(8)).isEmpty()
                && !owner.getAbilities().flying, "Testing reset releases Brush and clears its whole loadout");
        owner.discard();
        sibling.discard();
        sigils(level);
    }

    private static void sigils(ServerLevel level) {
        byte[] fire = new byte[BrushDrawing.PIXELS];
        for (int row = 6; row < 16; row++) {
            for (int col = 6; col < 16; col++) fire[row * BrushDrawing.SIZE + col] = 3;
        }
        fire[0] = 6;
        var red = new BrushDrawing("Fire sigil", fire);
        check(red.kind() == BrushDrawing.Kind.SIGIL
                && BrushSigilInk.read(red, 1).effects().equals(java.util.List.of(BrushSigilInk.Color.FIRE)),
            "A tiny blue accent does not add a spell to a fire sigil");
        byte[] trap = fire.clone();
        int[] colors = {3, 6, 8, 4, 9};
        for (int row = 6; row < 16; row++) {
            for (int col = 6; col < 16; col++) trap[row * BrushDrawing.SIZE + col] = (byte) colors[(col - 6) / 2];
        }
        var rainbow = new BrushDrawing("Rainbow hand sigil", trap);
        var advanced = BrushSigilInk.read(rainbow, 2);
        check(advanced.trap() && !advanced.rainbow() && advanced.effects().size() == 2,
            "Tier two earns a binding trap with its two dominant colors");
        var mastered = BrushSigilInk.read(rainbow, 3);
        check(mastered.rainbow() && mastered.binds() && mastered.effects().size() == 5,
            "A detailed tier-three sigil with all five spell colors earns every effect");

        Player painter = player(level);
        check(BrushPowers.consume(painter, Relics.brushFruit()), "Learn Brush for a fresh sigil test");
        BrushPowers.grant(painter, 3);
        int x = 40, y = 142, z = 8;
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 7; dz++) {
            level.setBlockAndUpdate(new BlockPos(x + dx, y - 1, z + dz), Blocks.STONE.defaultBlockState());
            for (int dy = 0; dy <= 3; dy++)
                level.setBlockAndUpdate(new BlockPos(x + dx, y + dy, z + dz), Blocks.AIR.defaultBlockState());
        }
        painter.snapTo(x + .5, y, z + .5, 0, 40);
        save(painter, rainbow);
        check(BrushBook.equip(painter, BrushBook.get(painter).revision(), 0, 0).isEmpty(), "Equip the rainbow sigil");
        String placed = BrushPowers.summon(painter, 0);
        check(placed.contains("Rainbow binding trap"), "Place the rainbow sigil on dry ground: " + placed);
        var pad = level.getEntitiesOfClass(PaintedCreation.class, painter.getBoundingBox().inflate(5)).getFirst();
        var position = pad.position();
        painter.snapTo(position, 0, 0);
        clock(level, 11);
        BrushPowers.tickPlayer(painter);
        check(pad.isAlive(), "A painter stepping on their own sigil leaves it armed");

        var target = EntityTypes.CREEPER.create(level, EntitySpawnReason.TRIGGERED);
        target.setNoAi(true);
        target.snapTo(position.add(0, 1, 0), 0, 0);
        level.addFreshEntity(target);
        BrushPowers.tickPlayer(painter);
        check(pad.isAlive(), "An enemy passing above a sigil does not step on it");
        target.snapTo(position, 0, 0);
        BrushPowers.tickPlayer(painter);
        check(pad.isRemoved() && BrushSigils.rooted(target) && target.isOnFire()
                && target.hasEffect(net.minecraft.world.effect.MobEffects.POISON) && target.getHealth() < target.getMaxHealth(),
            "The rainbow traps once and applies fire, poison and shock on contact");
        target.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(.8, 0, 0));
        check(target.position().distanceToSqr(position) < .001, "The rainbow bind holds an enemy in place");
        clock(level, 39);
        BrushSigils.tick();
        check(BrushSigils.rooted(target), "The bind lasts for its full two seconds");
        clock(level, 1);
        BrushSigils.tick();
        check(!BrushSigils.rooted(target) && target.hasEffect(net.minecraft.world.effect.MobEffects.SLOWNESS)
                && target.getDeltaMovement().horizontalDistanceSqr() > 0,
            "Release adds slowness and the delayed shock knockback");

        target.snapTo(position.add(0, 0, 5), 0, 0);
        painter.snapTo(x + .5, y, z + .5, 0, 40);
        clock(level, 100);
        check(BrushPowers.summon(painter, 0).contains("Rainbow binding trap"), "The sigil can be placed again after recharge");
        var replacement = level.getEntitiesOfClass(PaintedCreation.class, painter.getBoundingBox().inflate(5)).getFirst();
        check(replacement.hurtServer(level, target.damageSources().mobAttack(target), 100)
                && replacement.isRemoved() && !BrushSigils.rooted(target), "An enemy can break a sigil without triggering its spells");
        target.discard();
        PlayerReset.apply(painter);
        painter.discard();
    }
}
