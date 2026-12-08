package com.sibcraft.creeperborn;

import com.mojang.math.Transformation;
import com.sibcraft.creeperborn.BrushDrawing.Kind;
import com.sibcraft.creeperborn.mixin.PunchDisplayAccessor;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class BrushPowers {
    public static final int SELECTION = 30;
    public static final String ART_PREFIX = "cb_brush_art|";
    public static final String BOAT_NAME = "cb_brush_board";
    private static final String FLIGHT = "cb_brush_flight_";
    private static final String DISGUISE = "cb_brush_disguise_";
    private static final String LANDING = "cb_brush_landing_";
    private static final Map<UUID, Press> presses = new HashMap<>();
    private static final Map<UUID, Creation> creations = new HashMap<>();

    private static final class Press {
        final int key;
        final long time;
        long expires;
        Press(int key, long time) { this.key = key; this.time = time; expires = time + 15; }
    }

    private record Creation(Player player, ServerLevel level, BrushDrawing drawing, Kind kind, int slot,
                            Display.BlockDisplay art, AbstractBoat board, PaintedCreation body, long expires) {}
    private BrushPowers() {}

    public static boolean unlocked(Player player) {
        return player.entityTags().contains("cb_fruit_brush") && player.getUUID().equals(FruitClaims.owner("brush"));
    }

    public static boolean selected(Player player) {
        return unlocked(player) && player.entityTags().contains("cb_mode_fruit") && Dark.matches(player, "brush");
    }

    static boolean canEdit(Player player) {
        return player.level() instanceof ServerLevel && selected(player) && player.isAlive() && !player.isSpectator()
            && !Dark.suppressed(player) && !WaterRules.suppressed(player) && !StringFruit.controlled(player)
            && !NaturePowers.rooted(player) && !CelestialPowers.rooted(player) && !ClimatePowers.rooted(player)
            && !PairPowers.rooted(player) && !LuffyPowers.rooted(player) && !Shackles.rooted(player);
    }

    public static int tier(Player player) {
        return unlocked(player) ? Rubber.progressTier(Mastery.get(player, "cb_brush_uses_"), Mastery.get(player, "cb_brush_time_")) : 0;
    }

    public static void grant(Player player, int tier) {
        Mastery.set(player, "cb_brush_uses_", tier >= 3 ? 40 : tier == 2 ? 10 : 0);
        Mastery.set(player, "cb_brush_time_", tier >= 3 ? 3600 : tier == 2 ? 300 : 0);
    }

    public static boolean consume(Player player, ItemStack item) {
        if (item.isEmpty() || !Relics.kind(item).equals("fruit:brush") || !FruitClaims.claimItem(player, item, "brush")) return false;
        player.addTag("cb_fruit_brush");
        grant(player, Relics.captureTier(item));
        player.addTag("cb_mode_fruit");
        if (Dark.unlocked(player)) Dark.selectConsumed(player, "brush");
        item.shrink(1);
        return true;
    }

    public static String status(Player player) {
        return "Brush-Brush T" + tier(player) + "\nZ Paint / hold Sketchbook\nX / hold X and C / hold C summon your four equipped drawings.";
    }

    static void press(Player player, int key) {
        if (canEdit(player)) presses.putIfAbsent(player.getUUID(), new Press(key, now(player)));
    }

    static void heartbeat(Player player) {
        Press press = presses.get(player.getUUID());
        if (press != null) press.expires = now(player) + 15;
    }

    static void cancelInput(Player player) { presses.remove(player.getUUID()); }

    static void release(Player player, int key) {
        Press press = presses.get(player.getUUID());
        if (press == null || press.key != key) return;
        cancelInput(player);
        if (!canEdit(player) || now(player) > press.expires) return;
        boolean hold = now(player) - press.time >= 10;
        if (key == 0) BrushNetwork.send(player, hold ? 2 : 1, "");
        else Creeperborn.say(player, summon(player, (key - 1) * 2 + (hold ? 1 : 0)));
    }

    static String summon(Player player, int slot) {
        if (!canEdit(player) || slot < 0 || slot >= 4) return "Brush powers unavailable.";
        Creation existing = creations.get(player.getUUID());
        if (existing != null && existing.slot == slot) {
            finish(existing);
            return "Painting put away.";
        }
        BrushBook book = BrushBook.get(player);
        int index = book.slots().get(slot), tier = tier(player);
        if (index < 0 || index >= book.drawings().size() || index >= BrushDrawing.capacity(tier))
            return "Hold Z to equip a drawing on " + BrushBook.KEYS.get(slot) + ".";
        if (player.getFoodData().getFoodLevel() <= 6) return "Eat before bringing a painting to life.";
        if (now(player) < savedTime(player, "cb_brush_ready_")) return "Your brush is recovering.";
        BrushDrawing drawing = book.drawings().get(index);
        if (!drawing.valid(tier)) return "That drawing needs more Brush mastery.";
        ServerLevel level = (ServerLevel) player.level();
        Kind kind = drawing.kind();
        boolean water = kind == Kind.BOARD || kind == Kind.BOOST_BOARD;
        boolean climb = kind == Kind.LADDER || kind == Kind.STAIRS;
        if (player.isPassenger() && (existing == null || player.getVehicle() != existing.board))
            return "Get off your current ride first.";
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 at = player.position().add(forward.scale(1.6));
        float yaw = player.getYRot();
        int height = 0;
        if (water) {
            BlockHitResult hit = ray(player, 7, ClipContext.Fluid.ANY);
            BlockPos pos = hit.getBlockPos();
            if (hit.getType() == HitResult.Type.MISS || !level.getFluidState(pos).is(FluidTags.WATER))
                return "Aim at nearby open water for the surfboard.";
            var fluid = level.getFluidState(pos);
            at = new Vec3(hit.getLocation().x, pos.getY() + fluid.getHeight(level, pos), hit.getLocation().z);
        } else if (climb) {
            BlockHitResult hit = ray(player, 6, ClipContext.Fluid.NONE);
            Direction face = hit.getDirection();
            if (hit.getType() == HitResult.Type.MISS || face.getAxis().isVertical())
                return "Aim at the side of a wall or cliff.";
            BlockPos base = hit.getBlockPos();
            Direction outward = hit.getDirection();
            for (int i = 0; i < 5 && base.getY() > player.blockPosition().getY(); i++) {
                if (!climbCell(level, base.below(), outward)) break;
                base = base.below();
            }
            int desired = drawing.climbHeight(tier);
            while (height < desired && climbCell(level, base.above(height), outward)) height++;
            if (height == 0) return "Find a clear wall for climbing.";
            at = Vec3.atBottomCenterOf(base.relative(outward)).subtract(new Vec3(outward.getStepX(), 0, outward.getStepZ()).scale(.42));
            yaw = outward.toYRot();
        } else if (kind == Kind.FLIGHT || kind == Kind.DISGUISE || kind == Kind.SHIELD) {
            at = player.position();
        } else {
            var ground = level.clip(new ClipContext(at.add(0, .75, 0), at.add(0, -2, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (ground.getType() == HitResult.Type.MISS) return "Aim over nearby ground for this drawing.";
            at = ground.getLocation();
        }
        if (!safe(level, at)) return "Choose a clear space nearby.";

        AbstractBoat board = null;
        if (water) {
            board = EntityTypes.OAK_BOAT.create(level, EntitySpawnReason.TRIGGERED);
            if (board == null) return "The surfboard could not launch.";
            board.snapTo(at, yaw, 0);
            if (!level.noCollision(board, board.getBoundingBox())) return "Aim farther out into open water.";
            board.setCustomName(Component.literal(BOAT_NAME + (kind == Kind.BOOST_BOARD ? "_boost" : "")));
            board.setCustomNameVisible(false);
            board.setSilent(true);
            board.addTag("cb_temporary_rock");
            if (!level.addFreshEntity(board)) return "The surfboard could not launch.";
        }
        Display.BlockDisplay art = createArt(level, drawing, kind, at, yaw, height);
        if (art == null) { if (board != null) board.discard(); return "The painting could not take shape."; }

        PaintedCreation body = PaintedCreation.TYPE.create(level, EntitySpawnReason.TRIGGERED);
        if (body == null) {
            if (board != null) board.discard();
            art.discard();
            return "The painting could not take shape.";
        }
        int health = health(drawing, tier);
        body.configure(player, width(kind), bodyHeight(kind, height), health);
        placeBody(body, kind, art.position());
        if (!level.addFreshEntity(body)) {
            if (board != null) board.discard();
            art.discard();
            return "The painting could not take shape.";
        }

        if (existing != null) finish(existing);
        if (board != null && !player.startRiding(board, true, true)) {
            board.discard();
            art.discard();
            body.discard();
            return "The surfboard could not be mounted.";
        }
        if (kind == Kind.FLIGHT) startFlight(player, drawing.detail());
        if (kind == Kind.DISGUISE) {
            player.addTag(DISGUISE + player.isInvisible());
            player.setInvisible(true);
        }
        long duration = switch (kind) {
            case BOARD, BOOST_BOARD, FLIGHT -> 20 * (20 + 15 * tier + drawing.detail() * 4);
            case LADDER, STAIRS, SCULPTURE -> 20 * (25 + 10 * tier);
            default -> 20 * (10 + 5 * tier + drawing.detail());
        };
        creations.put(player.getUUID(), new Creation(player, level, drawing, kind, slot, art, board, body, now(player) + duration));
        player.causeFoodExhaustion(1);
        storeTime(player, "cb_brush_ready_", now(player) + 30);
        Mastery.set(player, "cb_brush_uses_", Mastery.get(player, "cb_brush_uses_") + 1);
        Mastery.set(player, "cb_brush_time_", Mastery.get(player, "cb_brush_time_") + 45 + 5 * drawing.detail());
        return drawing.name() + " — " + kind.label + (climb ? " (" + height + " blocks)" : "")
            + " • " + health + " HP" + (kind == Kind.FLIGHT ? ". Space rises, Shift descends." : "!");
    }

    static int health(BrushDrawing drawing, int tier) {
        int base = switch (drawing.kind()) {
            case TANK, SHIELD -> 20;
            case BOARD, BOOST_BOARD, FLIGHT, LADDER, STAIRS -> 16;
            default -> 12;
        };
        return base + 4 * (tier - 1) + 2 * drawing.detail();
    }

    private static float width(Kind kind) {
        return switch (kind) {
            case BOARD, BOOST_BOARD, FLIGHT, TANK -> 1.65f;
            case LADDER, STAIRS, SHIELD -> .95f;
            default -> 1.15f;
        };
    }

    private static float bodyHeight(Kind kind, int height) {
        return switch (kind) {
            case BOARD, BOOST_BOARD, FLIGHT -> .38f;
            case LADDER, STAIRS -> height;
            case TANK -> 1.1f;
            case SHIELD -> 1.4f;
            default -> 1.6f;
        };
    }

    private static void placeBody(PaintedCreation body, Kind kind, Vec3 at) {
        double y = kind == Kind.FLIGHT ? at.y - .16 : at.y;
        body.setPos(at.x, y, at.z);
        body.setDeltaMovement(Vec3.ZERO);
    }

    public static boolean damageBoard(AbstractBoat boat, DamageSource source, float amount) {
        if (!(boat.getFirstPassenger() instanceof Player rider)) return false;
        Creation c = creations.get(rider.getUUID());
        return c != null && c.board == boat && c.body.hurtServer(c.level, source, amount);
    }

    private static Display.BlockDisplay createArt(ServerLevel level, BrushDrawing painting, Kind kind, Vec3 at, float yaw, int height) {
        var art = EntityTypes.BLOCK_DISPLAY.create(level, EntitySpawnReason.TRIGGERED);
        if (art == null) return null;
        art.setBlockState(Blocks.STONE.defaultBlockState());
        art.setCustomName(Component.literal(ART_PREFIX + kind.name() + "|" + height + "|" +
            Base64.getUrlEncoder().withoutPadding().encodeToString(painting.pixels())));
        art.setCustomNameVisible(false);
        art.addTag("cb_temporary_rock");
        var access = (PunchDisplayAccessor) art;
        access.creeperborn$positionDuration(2);
        access.creeperborn$view(4);
        access.creeperborn$width(4);
        access.creeperborn$height(Math.max(3, height + 1));
        pose(art, at, yaw, kind, height);
        return level.addFreshEntity(art) ? art : null;
    }

    private static void pose(Display.BlockDisplay art, Vec3 at, float yaw, Kind kind, int height) {
        art.setPos(at);
        float x, y, z;
        switch (kind) {
            case LADDER, STAIRS -> { x = 1.0f; y = height; z = .055f; }
            case BOARD, BOOST_BOARD, FLIGHT -> { x = 1.8f; y = .10f; z = 2.7f; }
            case TANK -> { x = 1.7f; y = 1.1f; z = .75f; }
            case SHIELD -> { x = 1.15f; y = 1.4f; z = .12f; }
            default -> { x = 1.25f; y = 1.7f; z = .25f; }
        }
        art.setTransformation(new Transformation(new Vector3f(),
            new Quaternionf().rotationY((float)Math.toRadians(-yaw)), new Vector3f(x, y, z), new Quaternionf()));
    }

    public static boolean climbing(Player player) {
        if (player.isSpectator() || player.isPassenger()) return false;
        for (var marker : player.level().getEntitiesOfClass(Display.BlockDisplay.class, player.getBoundingBox().inflate(.9, 14, .9))) {
            if (marker.getCustomName() == null) continue;
            String name = marker.getCustomName().getString();
            int offset;
            if (name.startsWith(ART_PREFIX + "LADDER|")) offset = (ART_PREFIX + "LADDER|").length();
            else if (name.startsWith(ART_PREFIX + "STAIRS|")) offset = (ART_PREFIX + "STAIRS|").length();
            else continue;
            int delimiter = name.indexOf('|', offset);
            if (delimiter < 0 || delimiter - offset > 2) continue;
            int height;
            try { height = Integer.parseInt(name.substring(offset, delimiter)); }
            catch (NumberFormatException ignored) { continue; }
            if (player.getY() >= marker.getY() - .15 && player.getY() < marker.getY() + height + .25
                    && Math.abs(player.getX() - marker.getX()) < .62 && Math.abs(player.getZ() - marker.getZ()) < .62) return true;
        }
        return false;
    }

    public static boolean hidesBoard(net.minecraft.world.entity.Entity entity) {
        return entity instanceof AbstractBoat && entity.getCustomName() != null
            && entity.getCustomName().getString().startsWith(BOAT_NAME);
    }

    private static boolean climbCell(ServerLevel level, BlockPos wall, Direction outward) {
        return safe(level, Vec3.atCenterOf(wall)) && level.getBlockState(wall).isFaceSturdy(level, wall, outward)
            && level.getBlockState(wall.relative(outward)).getCollisionShape(level, wall.relative(outward)).isEmpty();
    }

    private static long now(Player player) { return player.level().getGameTime(); }

    private static boolean safe(ServerLevel level, Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        return at.y >= level.getMinY() && at.y < level.getMaxY() && level.getWorldBorder().isWithinBounds(pos) && level.hasChunkAt(pos);
    }

    private static BlockHitResult ray(Player player, double distance, ClipContext.Fluid fluids) {
        Vec3 eye = player.getEyePosition();
        return player.level().clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(distance)), ClipContext.Block.COLLIDER, fluids, player));
    }

    private static long savedTime(Player player, String prefix) {
        String value = recoveryTag(player, prefix);
        if (value == null) return 0;
        try { return Long.parseLong(value); }
        catch (NumberFormatException ignored) { return 0; }
    }

    private static String recoveryTag(Player player, String prefix) {
        for (String tag : player.entityTags()) if (tag.startsWith(prefix)) return tag.substring(prefix.length());
        return null;
    }

    private static void storeTime(Player player, String prefix, long value) {
        String old = recoveryTag(player, prefix);
        if (old != null) player.removeTag(prefix + old);
        player.addTag(prefix + value);
    }

    private static void startFlight(Player player, int detail) {
        var abilities = player.getAbilities();
        player.addTag(FLIGHT + abilities.mayfly + "|" + abilities.flying + "|" + abilities.getFlyingSpeed());
        abilities.mayfly = true;
        abilities.flying = true;
        abilities.setFlyingSpeed(.05f + .005f * detail);
        player.onUpdateAbilities();
        player.resetFallDistance();
    }

    static void recover(Player player) {
        String flight = recoveryTag(player, FLIGHT);
        if (flight != null) {
            String[] data = flight.split("\\|");
            var abilities = player.getAbilities();
            if (data.length == 3 && !player.isSpectator()) {
                abilities.mayfly = player.isCreative() || Boolean.parseBoolean(data[0]);
                abilities.flying = abilities.mayfly && Boolean.parseBoolean(data[1]);
                try { abilities.setFlyingSpeed(Float.parseFloat(data[2])); }
                catch (NumberFormatException ignored) { abilities.setFlyingSpeed(.05f); }
                player.onUpdateAbilities();
            }
            player.removeTag(FLIGHT + flight);
            player.resetFallDistance();
            storeTime(player, LANDING, now(player) + 80);
        }
        String disguise = recoveryTag(player, DISGUISE);
        if (disguise != null) {
            player.setInvisible(Boolean.parseBoolean(disguise));
            player.removeTag(DISGUISE + disguise);
        }
    }

    public static float damage(Player player, DamageSource damage, float amount) {
        if (damage.is(net.minecraft.tags.DamageTypeTags.IS_FALL) && savedTime(player, LANDING) > now(player)
                && !Phoenix.bypass(damage)) return 0;
        Creation creation = creations.get(player.getUUID());
        if (creation == null || creation.kind != Kind.SHIELD || !canEdit(player) || Phoenix.bypass(damage)) return amount;
        Vec3 source = damage.getSourcePosition();
        if (damage.getEntity() == null || source == null) return amount;
        Vec3 direction = source.subtract(player.position()).multiply(1, 0, 1).normalize();
        if (direction.dot(Vec3.directionFromRotation(0, player.getYRot())) <= .35) return amount;
        float through = amount * (0.68f - creation.drawing.detail() * .045f);
        creation.body.hurtServer(creation.level, damage, amount - through);
        return through;
    }

    static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) tickPlayer(player);
    }

    static void tickPlayer(Player player) {
        long time = now(player);
        Press press = presses.get(player.getUUID());
        if (press != null && (time > press.expires || !canEdit(player))) cancelInput(player);
        Creation c = creations.get(player.getUUID());
        if (c == null) return;
        if (c.player != player || player.level() != c.level || !canEdit(player) || time >= c.expires
                || c.art.isRemoved() || !c.body.isAlive() || c.board != null && (c.board.isRemoved() || player.getVehicle() != c.board)) {
            finish(c);
            return;
        }
        if (c.board != null) {
            pose(c.art, c.board.position().add(0, .14, 0), c.board.getYRot(), c.kind, 0);
        } else if (c.kind == Kind.FLIGHT) {
            pose(c.art, player.position().add(0, -.13, 0), player.getYRot(), c.kind, 0);
            player.resetFallDistance();
        } else if (c.kind == Kind.DISGUISE || c.kind == Kind.SHIELD) {
            Vec3 at = c.kind == Kind.SHIELD
                ? player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(.72)).add(0, .25, 0)
                : player.position();
            pose(c.art, at, player.getYRot(), c.kind, 0);
        } else if (c.kind == Kind.FIGHTER || c.kind == Kind.TANK) {
            fight(c, time);
        }
        placeBody(c.body, c.kind, c.art.position());
        if (time % 10 == 0) {
            for (Mob enemy : c.level.getEntitiesOfClass(Mob.class, c.body.getBoundingBox().inflate(3))) {
                if (enemy instanceof Enemy && enemy.isAlive() && enemy.getTarget() == null
                        && !player.isAlliedTo(enemy) && enemy.hasLineOfSight(c.body)) {
                    enemy.setTarget(c.body);
                }
            }
        }
    }

    private static void fight(Creation c, long time) {
        boolean tank = c.kind == Kind.TANK;
        Vec3 from = c.art.position();
        Player player = c.player;
        LivingEntity target = null;
        double distance = 12 * 12;
        for (LivingEntity e : c.level.getEntitiesOfClass(LivingEntity.class, c.art.getBoundingBox().inflate(12, 3, 12))) {
            double range = e.distanceToSqr(from);
            if (e instanceof Enemy && e.isAlive() && !player.isAlliedTo(e) && range < distance && player.hasLineOfSight(e)) {
                target = e;
                distance = range;
            }
        }
        Vec3 goal = target == null ? player.position() : target.position();
        Vec3 flat = goal.subtract(from).multiply(1, 0, 1).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-flat.x, flat.z));
        double range = tank ? 6 : 1.65;
        if (target != null && distance < range * range && time % (tank ? 25 : 16) == 0
                && c.level.clip(new ClipContext(from.add(0, .7, 0), target.getEyePosition(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) {
            float damage = (tank ? 4 : 3) + tier(player) + c.drawing.detail() * .65f;
            boolean hit = ZoanPowers.poweredHit(player, target, "brush", player.damageSources().playerAttack(player), damage);
            if (hit && target instanceof Mob enemy && enemy.isAlive()) {
                enemy.setLastHurtByMob(c.body);
                enemy.setTarget(c.body);
            }
            c.level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xB479C5, 1), goal.x, goal.y + .7, goal.z, 8, .24, .22, .24, .04);
        }
        if (goal.distanceToSqr(from) > (target == null ? 3.5 * 3.5 : range * range)) {
            Vec3 next = from.add(flat.scale(tank ? .15 : .22));
            var ground = c.level.clip(new ClipContext(next.add(0, .55, 0), next.add(0, -1, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (ground.getType() != HitResult.Type.MISS && safe(c.level, next) &&
                    c.level.getBlockState(BlockPos.containing(ground.getLocation().add(0, .65, 0))).isAir()) {
                pose(c.art, ground.getLocation(), yaw, c.kind, 0);
                return;
            }
        }
        pose(c.art, from, yaw, c.kind, 0);
    }

    static void shatter(PaintedCreation body) {
        Player painter = body.painter();
        Creation c = painter == null ? null : creations.get(painter.getUUID());
        if (c == null || c.body != body) {
            body.discard();
            return;
        }
        Vec3 center = body.getBoundingBox().getCenter();
        int[] counts = new int[BrushDrawing.COLORS.length];
        for (byte pixel : c.drawing.pixels()) if (pixel > 0) counts[pixel]++;
        int colors = 0;
        for (int count : counts) if (count > 0) colors++;
        for (int ink = 1; ink < counts.length; ink++) {
            if (counts[ink] == 0) continue;
            int count = Math.max(4, 40 / colors);
            c.level.sendParticles(new DustParticleOptions(BrushDrawing.COLORS[ink], 1.4f),
                center.x, center.y, center.z, count, .45, Math.min(1.25, body.getBbHeight() * .3), .45, .15);
        }
        c.level.sendParticles(net.minecraft.core.particles.ParticleTypes.SQUID_INK,
            center.x, center.y, center.z, 12, .3, .25, .3, .12);
        finish(c);
    }

    private static void finish(Creation creation) {
        creations.remove(creation.player.getUUID(), creation);
        if (creation.board != null) {
            if (creation.player.getVehicle() == creation.board) creation.player.stopRiding();
            creation.board.discard();
        }
        creation.art.discard();
        creation.body.discard();
        recover(creation.player);
    }

    static void forget(Player player) {
        cancelInput(player);
        Creation creation = creations.get(player.getUUID());
        if (creation != null) finish(creation);
        else recover(player);
    }

    static void clear() {
        for (Creation c : List.copyOf(creations.values())) finish(c);
        presses.clear();
    }
}
