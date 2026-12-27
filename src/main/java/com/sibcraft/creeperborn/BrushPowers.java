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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.SpectralArrow;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.particles.ParticleTypes;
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
    private static final String BOUNCE = "cb_brush_bounce_";
    private static final String LANDING = "cb_brush_landing_";
    private static final Map<UUID, Press> presses = new HashMap<>();
    private static final Map<UUID, Map<PaintingGroup, Creation>> creations = new HashMap<>();
    private static final ThreadLocal<Boolean> reflecting = new ThreadLocal<>();
    private static final List<Pellet> pellets = new java.util.ArrayList<>();
    private record Pellet(Creation creation, Vec3 at, Vec3 direction, double left) {}
    private record Impact(Vec3 point, LivingEntity target, boolean stopped) {}

    private static final class Press {
        final int key;
        final long time;
        long expires;
        Press(int key, long time) { this.key = key; this.time = time; expires = time + 15; }
    }

    private enum PaintingGroup {
        WEAPON, FIGHTER, BARRIER, FLIGHT, OTHER, SIGIL;

        static PaintingGroup of(Kind kind) {
            if (kind == Kind.SIGIL) return SIGIL;
            if (kind.held()) return WEAPON;
            if (kind == Kind.FIGHTER) return FIGHTER;
            if (kind.barrier()) return BARRIER;
            if (kind.flight()) return FLIGHT;
            return OTHER;
        }

        boolean conflicts(PaintingGroup other) {
            if (this == SIGIL || other == SIGIL) return this == other;
            return this == other || this == OTHER || other == OTHER;
        }

        String readyTag() {
            return this == OTHER ? "cb_brush_ready_" : "cb_brush_summon_" + name().toLowerCase(java.util.Locale.ROOT) + "_ready_";
        }
    }

    private static Map<PaintingGroup, Creation> activePaintings(Player player) {
        return creations.getOrDefault(player.getUUID(), Map.of());
    }

    private static Creation active(Player player, PaintingGroup group) {
        return activePaintings(player).get(group);
    }

    private static void replaceConflicts(Player player, Kind kind) {
        PaintingGroup group = PaintingGroup.of(kind);
        for (Creation creation : List.copyOf(activePaintings(player).values()))
            if (group.conflicts(PaintingGroup.of(creation.kind))) finish(creation);
    }

    private record Part(BrushDrawing drawing, Display.BlockDisplay art, PaintedCreation body) {
        void discard() { art.discard(); body.discard(); }
    }

    private record Creation(Player player, ServerLevel level, BrushDrawing drawing, Kind kind, BrushDrawing.Effect effect, boolean automatic, boolean guarding, int slot,
                            List<Part> parts, AbstractBoat board, long expires, long armedAt, BrushSigilInk ink) {
        Part firstPart() { return parts.getFirst(); }
        Display.BlockDisplay art() { return parts.getFirst().art; }
        PaintedCreation body() { return parts.getFirst().body; }
    }
    private BrushPowers() {}

    public static boolean unlocked(Player player) {
        return player.entityTags().contains("cb_fruit_brush") && FruitClaims.owns(player, "brush");
    }

    public static boolean selected(Player player) {
        return unlocked(player) && player.entityTags().contains("cb_mode_fruit") && Dark.matches(player, "brush");
    }

    static boolean scuba(Player player) {
        Creation c = active(player, PaintingGroup.OTHER);
        return c != null && c.kind == Kind.SCUBA && c.player == player && c.level == player.level()
            && selected(player) && player.isAlive() && !player.isSpectator() && !Dark.suppressed(player)
            && now(player) < c.expires && c.body().isAlive();
    }

    static boolean canEdit(Player player) {
        return selected(player) && available(player);
    }

    private static boolean available(Player player) {
        return player.level() instanceof ServerLevel && player.isAlive() && !player.isSpectator()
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
        for (Creation existing : activePaintings(player).values()) {
            if (existing.slot != slot) continue;
            finish(existing);
            return "Painting put away.";
        }
        BrushBook book = BrushBook.get(player);
        int index = book.slots().get(slot), tier = tier(player);
        if (index < 0 || index >= book.drawings().size() || index >= BrushDrawing.capacity(tier))
            return "Hold Z to equip a drawing on " + BrushBook.KEYS.get(slot) + ".";
        if (player.getFoodData().getFoodLevel() <= 6) return "Eat before bringing a painting to life.";
        BrushDrawing drawing = book.drawings().get(index);
        if (!drawing.valid(tier)) return "That drawing needs more Brush mastery.";
        ServerLevel level = (ServerLevel) player.level();
        Kind kind = drawing.kind();
        if (kind == Kind.MIRROR_PORTAL) {
            BlockHitResult ground = ray(player, 8, ClipContext.Fluid.NONE);
            if (ground.getType() == HitResult.Type.MISS || ground.getDirection() != Direction.UP
                    || !level.getFluidState(ground.getBlockPos().above()).isEmpty())
                return "Aim at dry ground to place a mirror portal.";
            return MirrorPortals.place(player, level, drawing, ground.getLocation(), player.getYRot());
        }
        if (now(player) < savedTime(player, PaintingGroup.of(kind).readyTag())) return "Your brush is recovering.";
        ServerPlayer skinTarget = kind == Kind.DISGUISE ? skinTarget(level, drawing) : null;
        if (kind == Kind.DISGUISE && drawing.requestsPlayerSkin() && skinTarget == null)
            return "Use Hide as player <username> with a player who is online.";
        boolean water = kind.waterRide();
        boolean climb = kind == Kind.LADDER;
        Creation ride = active(player, PaintingGroup.OTHER);
        if (player.isPassenger() && (ride == null || player.getVehicle() != ride.board))
            return "Get off your current ride first.";
        BrushSigilInk ink = kind == Kind.SIGIL ? BrushSigilInk.read(drawing, tier) : null;
        if (ink != null && ink.effects().isEmpty()) return "Paint a visible patch of red, blue, green, gold, or violet ink.";
        if (kind.structure()) return summonStructure(player, drawing, slot, tier);
        if (kind.footwear()) return summonShoes(player, drawing, slot, tier);
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 at = player.position().add(forward.scale(kind.barrier() ? 2.6 : 1.6));
        float yaw = player.getYRot();
        var pieces = drawing.fighterPieces();
        if (pieces.size() > 1) return summonGroup(player, drawing, pieces, slot, tier, at, yaw);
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
        } else if (followsOwner(kind)) {
            at = attachedPosition(kind, player, 1);
        } else if (kind == Kind.SIGIL) {
            BlockHitResult hit = ray(player, 8 + 2 * tier, ClipContext.Fluid.NONE);
            if (hit.getType() == HitResult.Type.MISS || hit.getDirection() != Direction.UP
                    || !level.getFluidState(hit.getBlockPos().above()).isEmpty())
                return "Aim at dry ground to place your sigil.";
            at = hit.getLocation().add(0, .025, 0);
        } else {
            BlockHitResult ground = kind == Kind.TRAMPOLINE
                ? ray(player, 8 + 8 * tier, ClipContext.Fluid.NONE) : null;
            if (ground == null || ground.getType() == HitResult.Type.MISS || ground.getDirection() != Direction.UP) {
                ground = level.clip(new ClipContext(at.add(0, .75, 0), at.add(0, -2, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            }
            if (ground.getType() == HitResult.Type.MISS) return kind == Kind.TRAMPOLINE
                ? "Aim at the ground where you want the trampoline." : "Aim over nearby ground for this drawing.";
            at = ground.getLocation();
            if (kind == Kind.TRAMPOLINE) {
                if (!level.getFluidState(BlockPos.containing(at.add(0, .15, 0))).isEmpty())
                    return "Aim at dry ground for the trampoline.";
                yaw = 0;
            }
        }
        if (kind.barrier()) yaw = Direction.fromYRot(yaw).toYRot();
        if (!safe(level, at)) return "Choose a clear space nearby.";

        AbstractBoat board = null;
        if (water) {
            board = EntityTypes.OAK_BOAT.create(level, EntitySpawnReason.TRIGGERED);
            if (board == null) return "The surfboard could not launch.";
            board.snapTo(at, yaw, 0);
            if (!level.noCollision(board, board.getBoundingBox())) return "Aim farther out into open water.";
            board.setCustomName(Component.literal(BOAT_NAME + (kind == Kind.BOOST_BOARD ? (drawing.accentInLowerHalf() ? "_boost_tail" : "_boost") : "")));
            board.setCustomNameVisible(false);
            board.setSilent(true);
            board.addTag("cb_temporary_rock");
            if (!level.addFreshEntity(board)) return "The surfboard could not launch.";
        }
        Display.BlockDisplay art = createArt(level, player, drawing, kind, at, yaw, height);
        if (art == null) { if (board != null) board.discard(); return "The painting could not take shape."; }

        PaintedCreation body = PaintedCreation.TYPE.create(level, EntitySpawnReason.TRIGGERED);
        if (body == null) {
            if (board != null) board.discard();
            art.discard();
            return "The painting could not take shape.";
        }
        int health = health(drawing, tier);
        float hitHeight = bodyHeight(kind, height);
        if (kind == Kind.FIGHTER || kind == Kind.SCULPTURE) {
            var bounds = drawing.bounds();
            hitHeight = Math.max(.40f, 1.6f * bounds.height() / Math.max(bounds.width(), bounds.height()));
        }
        body.configure(player, width(kind), hitHeight, health);
        Creation oldBarrier = active(player, PaintingGroup.BARRIER);
        if (kind.barrier()) body.enableBarrier(Math.abs(yaw % 180) < 1);
        placeBody(body, kind, art.position());
        if (kind.barrier() && (!level.noBlockCollision(body, body.getBoundingBox())
                || !level.getEntitiesOfClass(LivingEntity.class, body.getBoundingBox(), candidate ->
                    candidate.isAlive() && !candidate.isSpectator() && (oldBarrier == null || candidate != oldBarrier.body())).isEmpty())) {
            art.discard();
            body.discard();
            return "Give the barrier clear space.";
        }
        if (kind == Kind.FIGHTER || kind == Kind.TANK) body.enableGroundPursuit();
        if (!level.addFreshEntity(body)) {
            if (board != null) board.discard();
            art.discard();
            return "The painting could not take shape.";
        }

        replaceConflicts(player, kind);
        if (board != null && !player.startRiding(board, true, true)) {
            board.discard();
            art.discard();
            body.discard();
            return "The surfboard could not be mounted.";
        }
        if (kind.flight()) startFlight(player, drawing.detail());
        if (skinTarget != null) {
            ((BrushDisguiseData)player).creeperborn$brushSkin(skinTarget.getUUID().toString());
            art.setCustomName(Component.literal(art.getCustomName().getString() + "|skin"));
        } else if (kind == Kind.DISGUISE) {
            player.addTag(DISGUISE + player.isInvisible());
            player.setInvisible(true);
        }
        activate(player, drawing, slot, List.of(new Part(drawing, art, body)), board, tier);
        if (ink != null) return drawing.name() + " — " + ink.label() + " • " + ink.description() + " • " + health + " HP";
        if (kind.barrier()) {
            for (Mob mob : level.getEntitiesOfClass(Mob.class, body.getBoundingBox().inflate(12))) {
                if (mob instanceof Enemy) mob.getNavigation().stop();
            }
        }
        return drawing.name() + " — " + kind.label + (climb ? " (" + height + " blocks)" : "")
            + " • " + health + " HP" + (skinTarget == null ? "" : " • Skin of " + skinTarget.getGameProfile().name()) + (kind == Kind.SCUBA ? ". Water breathing while the ink lasts." : kind.flight() ? ". Space rises, Shift descends." : kind.held() ? kind.ranged() && drawing.automatic() ? ". Hold left-click to fire." : ". Left-click to attack." : kind == Kind.TRAMPOLINE ? ". Step or land on it to bounce." : "!");
    }

    private static ServerPlayer skinTarget(ServerLevel level, BrushDrawing drawing) {
        String name = drawing.playerSkinName();
        if (name.isEmpty()) return null;
        for (ServerPlayer other : level.getServer().getPlayerList().getPlayers()) {
            if (other.getGameProfile().name().equalsIgnoreCase(name)) return other;
        }
        return null;
    }

    private static void activate(Player player, BrushDrawing drawing, int slot, List<Part> parts, AbstractBoat board, int tier) {
        Kind kind = drawing.kind();
        BrushSigilInk ink = kind == Kind.SIGIL ? BrushSigilInk.read(drawing, tier) : null;
        long seconds = switch (kind) {
            case SIGIL -> ink.rainbow() ? 45 : 30 + 10 * tier;
            case BOARD, BOOST_BOARD, FLIGHT, JETPACK, SCUBA, FLYING_HAT, FLYING_SHOES -> 20 + 15 * tier + drawing.detail() * 4;
            case LADDER, STAIRS, BRIDGE, SCULPTURE, TRAMPOLINE, WALL, FENCE, HAT, MASK, SHOES -> 25 + 10 * tier;
            default -> 10 + 5 * tier + drawing.detail();
        };
        PaintingGroup group = PaintingGroup.of(kind);
        creations.computeIfAbsent(player.getUUID(), ignored -> new java.util.EnumMap<>(PaintingGroup.class))
            .put(group, new Creation(player, (ServerLevel)player.level(), drawing, kind, drawing.effect(),
            kind.ranged() && drawing.automatic(), kind == Kind.FIGHTER && drawing.guarding(), slot, new java.util.ArrayList<>(parts), board, now(player) + 20 * seconds, now(player) + 10, ink));
        player.causeFoodExhaustion(ink != null && ink.rainbow() ? 4 : 1);
        storeTime(player, group.readyTag(), now(player) + (ink != null && ink.rainbow() ? 100 : 30));
        Mastery.set(player, "cb_brush_uses_", Mastery.get(player, "cb_brush_uses_") + 1);
        Mastery.set(player, "cb_brush_time_", Mastery.get(player, "cb_brush_time_") + 45 + 5 * drawing.detail());
    }

    private static String summonGroup(Player player, BrushDrawing drawing, List<BrushDrawing> figures,
                                      int slot, int tier, Vec3 center, float yaw) {
        ServerLevel level = (ServerLevel)player.level();
        Vec3 right = Vec3.directionFromRotation(0, yaw + 90);
        Vec3 forward = Vec3.directionFromRotation(0, yaw);
        var canvas = drawing.bounds();
        double lastRow = figures.stream().mapToDouble(figure -> figure.bounds().centerY()).max().orElseThrow();
        var parts = new java.util.ArrayList<Part>();
        for (var figure : figures) {
            var shape = figure.bounds();
            Vec3 desired = center.add(right.scale((shape.centerX() - canvas.centerX()) * .30))
                .add(forward.scale((lastRow - shape.centerY()) * .37));
            Part part = placeFighter(level, player, figure, tier, yaw, desired, right, forward, parts);
            if (part == null) {
                parts.forEach(Part::discard);
                return "Face an open area with room for " + figures.size() + " fighters.";
            }
            parts.add(part);
        }
        replaceConflicts(player, drawing.kind());
        activate(player, drawing, slot, parts, null, tier);
        return drawing.name() + " — " + parts.size() + " paint fighters!";
    }

    private static Part placeFighter(ServerLevel level, Player player, BrushDrawing figure, int tier, float yaw,
                                     Vec3 desired, Vec3 right, Vec3 forward, List<Part> pack) {
        var spots = List.of(desired, desired.add(right.scale(1.25)), desired.subtract(right.scale(1.25)),
            desired.add(forward.scale(1.25)), desired.subtract(forward.scale(1.25)),
            desired.add(forward.scale(2.5)), desired.add(right.scale(2.5)), desired.subtract(right.scale(2.5)));
        for (Vec3 spot : spots) {
            if (!level.hasChunkAt(BlockPos.containing(spot))) continue;
            var ground = level.clip(new ClipContext(spot.add(0, 1.5, 0), spot.add(0, -3, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (ground.getType() == HitResult.Type.MISS || ground.getDirection() != Direction.UP) continue;
            Vec3 at = ground.getLocation();
            if (at.distanceToSqr(player.position()) < 1.1 || pack.stream().anyMatch(p ->
                    p.body.position().subtract(at).horizontalDistanceSqr() < 1.25 * 1.25)) continue;
            Part part = createPart(level, player, figure, at, yaw, tier, null);
            if (part != null) return part;
        }
        return null;
    }

    private static String summonShoes(Player player, BrushDrawing drawing, int slot, int tier) {
        ServerLevel level = (ServerLevel)player.level();
        Kind kind = drawing.kind();
        var parts = new java.util.ArrayList<Part>();
        var shoes = drawing.shoePieces();
        for (int side : new int[]{-1, 1}) {
            BrushDrawing shoe = shoes.get(side < 0 ? 0 : 1);
            Vec3 at = footPosition(player, 1, side);
            PaintedCreation body = PaintedCreation.TYPE.create(level, EntitySpawnReason.TRIGGERED);
            if (body == null) { parts.forEach(Part::discard); return "The shoes could not take shape."; }
            body.configure(player, .36f, .22f, health(drawing, tier));
            placeBody(body, kind, at);
            Display.BlockDisplay art = createArt(level, player, shoe, kind, at, player.getPreciseBodyRotation(1), 0);
            if (art == null || !level.addFreshEntity(body)) {
                if (art != null) art.discard();
                parts.forEach(Part::discard);
                return "The shoes could not take shape.";
            }
            art.setCustomName(Component.literal(art.getCustomName().getString() + (side < 0 ? "|left" : "|right")));
            parts.add(new Part(shoe, art, body));
        }
        replaceConflicts(player, drawing.kind());
        if (kind.flight()) startFlight(player, drawing.detail());
        activate(player, drawing, slot, parts, null, tier);
        ((BrushFootwearData)player).creeperborn$shoes(parts.getFirst().art.getCustomName().getString(),
            parts.getLast().art.getCustomName().getString());
        return drawing.name() + " — " + kind.label + (kind.flight() ? ". Space rises, Shift descends." : "!");
    }

    private static String summonStructure(Player player, BrushDrawing drawing, int slot, int tier) {
        ServerLevel level = (ServerLevel)player.level();
        var plan = BrushStructures.plan(level, player, drawing.kind(), tier);
        String hint = drawing.kind() == Kind.BRIDGE ? "Face a gap with a clear landing at the same height."
            : "Face a higher landing from clear ground with room for half-block steps.";
        if (plan.isEmpty()) return hint;
        var parts = new java.util.ArrayList<Part>();
        for (var platform : plan) {
            Part part = createPart(level, player, drawing, platform.top(), platform.direction().toYRot(), tier, platform);
            if (part == null) {
                parts.forEach(Part::discard);
                return hint;
            }
            parts.add(part);
        }
        replaceConflicts(player, drawing.kind());
        activate(player, drawing, slot, parts, null, tier);
        return drawing.name() + " — " + drawing.kind().label + "!";
    }

    private static Part createPart(ServerLevel level, Player player, BrushDrawing drawing, Vec3 at,
                                   float yaw, int tier, BrushStructures.Platform platform) {
        if (!safe(level, at)) return null;
        Kind kind = drawing.kind();
        PaintedCreation body = PaintedCreation.TYPE.create(level, EntitySpawnReason.TRIGGERED);
        if (body == null) return null;
        if (platform == null) {
            var bounds = drawing.bounds();
            float height = Math.max(.4f, 1.6f * bounds.height() / Math.max(bounds.width(), bounds.height()));
            body.configure(player, width(kind), height, health(drawing, tier));
            body.enableGroundPursuit();
            placeBody(body, kind, at);
            if (!level.noBlockCollision(body, body.getBoundingBox())) return null;
        } else {
            body.configure(player, platform.width(), BrushStructures.THICKNESS, health(drawing, tier));
            body.enablePlatform(platform.direction().getAxis() == Direction.Axis.Z, platform.depth());
            body.setPos(at.add(0, -BrushStructures.THICKNESS, 0));
        }
        Display.BlockDisplay art = createArt(level, player, drawing, kind, body.position(), yaw, 0);
        if (art == null) return null;
        if (platform != null) {
            ((PunchDisplayAccessor)art).creeperborn$width(2 + Math.max(platform.width(), platform.depth()));
            art.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotationY((float)Math.toRadians(-yaw)),
                new Vector3f(platform.width(), BrushStructures.THICKNESS, platform.depth()), new Quaternionf()));
        }
        if (!level.addFreshEntity(body)) { art.discard(); return null; }
        return new Part(drawing, art, body);
    }

    static int health(BrushDrawing drawing, int tier) {
        int base = switch (drawing.kind()) {
            case TANK, SHIELD, MIRROR -> 20;
            case WALL, FENCE -> 28;
            case BOARD, BOOST_BOARD, FLIGHT, JETPACK, LADDER, STAIRS, BRIDGE -> 16;
            default -> 12;
        };
        return base + 4 * (tier - 1) + 2 * drawing.detail();
    }

    private static float width(Kind kind) {
        return switch (kind) {
            case BOARD, BOOST_BOARD, FLIGHT -> 1.65f;
            case FIGHTER, TANK -> .95f;
            case TRAMPOLINE -> 2.4f;
            case SIGIL -> (float)(2 * BrushSigils.RADIUS);
            case WALL, FENCE -> 3.6f;
            case BLASTER, GUN, SHOTGUN, ASSAULT, SNIPER, LAUNCHER, SWORD, KNIFE, SPEAR, HAT, FLYING_HAT, MASK, SCUBA -> .58f;
            case LADDER, STAIRS, SHIELD, MIRROR -> .95f;
            default -> 1.15f;
        };
    }

    private static float bodyHeight(Kind kind, int height) {
        return switch (kind) {
            case BOARD, BOOST_BOARD, FLIGHT, TRAMPOLINE -> .38f;
            case BLASTER, GUN, SHOTGUN, ASSAULT, SNIPER, LAUNCHER, SWORD, KNIFE, SPEAR -> .75f;
            case HAT, FLYING_HAT, MASK, SCUBA -> .48f;
            case LADDER, STAIRS -> height;
            case TANK -> 1.1f;
            case SIGIL -> .23f;
            case SHIELD, MIRROR -> 1.4f;
            case WALL -> 2.4f;
            case FENCE -> 1.5f;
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
        Creation c = active(rider, PaintingGroup.OTHER);
        return c != null && c.board == boat && c.body().hurtServer(c.level, source, amount);
    }

    static Display.BlockDisplay createArt(ServerLevel level, Player owner, BrushDrawing painting, Kind kind, Vec3 at, float yaw, int height) {
        var art = EntityTypes.BLOCK_DISPLAY.create(level, EntitySpawnReason.TRIGGERED);
        if (art == null) return null;
        art.setBlockState(Blocks.STONE.defaultBlockState());
        art.setCustomName(Component.literal(ART_PREFIX + kind.name() + "|" + height + "|" +
            Base64.getUrlEncoder().withoutPadding().encodeToString(painting.pixels()) + "|" + (owner == null ? "" : owner.getUUID())
            + (kind.ranged() ? "|" + (painting.automatic() ? "auto" : "semi")
                + (painting.muzzleLeft() ? "-left" : "") + "|" + painting.scopeLength() : "")));
        art.setCustomNameVisible(false);
        art.addTag("cb_temporary_rock");
        var access = (PunchDisplayAccessor) art;
        access.creeperborn$positionDuration(1);
        access.creeperborn$view(4);
        access.creeperborn$width(kind.footwear() ? 0 : 4);
        access.creeperborn$height(Math.max(3, height + 1));
        float heading = kind == Kind.FIGHTER && painting.snakeProfile() ? yaw - 90 : yaw;
        pose(art, at, heading, kind, height);
        return level.addFreshEntity(art) ? art : null;
    }

    private static void pose(Display.BlockDisplay art, Vec3 at, float yaw, Kind kind, int height) {
        art.setPos(at);
        art.setTransformation(artTransform(kind, yaw, 0, height));
    }

    public static Transformation artTransform(Kind kind, float yaw, float pitch, int height) {
        return artTransform(kind, yaw, pitch, height, false, 1);
    }

    public static Transformation artTransform(Kind kind, float yaw, float pitch, int height, boolean muzzleLeft, float scale) {
        float x, y, z;
        switch (kind) {
            case LADDER, STAIRS -> { x = 1.0f; y = height; z = .055f; }
            case BOARD, BOOST_BOARD -> { x = 1.8f; y = .10f; z = 2.7f; }
            case FLIGHT -> { x = 2.35f; y = .10f; z = 2.35f; }
            case JETPACK -> { x = .8f; y = .8f; z = .18f; }
            case HAT, FLYING_HAT -> { x = .68f; y = .55f; z = .46f; }
            case MASK, SCUBA -> { x = .55f; y = .47f; z = .13f; }
            case SHOES, FLYING_SHOES -> { x = .33f; y = .34f; z = .45f; }
            case TRAMPOLINE -> { x = 2.4f; y = .16f; z = 2.4f; }
            case MIRROR_PORTAL -> { x = MirrorPortals.WIDTH; y = MirrorPortals.HEIGHT; z = .09f; }
            case SIGIL -> { x = width(kind); y = .035f; z = x; }
            case WALL, FENCE -> { x = width(kind); y = bodyHeight(kind, 0); z = .36f; }
            case BLASTER, GUN -> { x = .55f; y = .49f; z = .08f; }
            case SHOTGUN -> { x = .92f; y = .61f; z = .15f; }
            case ASSAULT -> { x = .96f; y = .65f; z = .12f; }
            case SNIPER -> { x = 1.25f; y = .70f; z = .13f; }
            case LAUNCHER -> { x = 1.07f; y = .76f; z = .21f; }
            case KNIFE -> { x = .60f; y = .60f; z = .10f; }
            case SWORD -> { x = .95f; y = .95f; z = .10f; }
            case SPEAR -> { x = 1.5f; y = 1.5f; z = .11f; }
            case FIGHTER, SCULPTURE, DISGUISE -> { x = 1.6f; y = 1.6f; z = .21f; }
            case TANK -> { x = 1.7f; y = 1.1f; z = .75f; }
            case SHIELD, MIRROR -> { x = 1.15f; y = 1.4f; z = .12f; }
            default -> { x = 1.25f; y = 1.7f; z = .25f; }
        }
        var rotation = new Quaternionf().rotationYXZ((float)Math.toRadians(-yaw), (float)Math.toRadians(pitch), 0);
        if (kind.ranged()) rotation.rotateY((float)((muzzleLeft ? 1 : -1) * Math.PI / 2));
        return new Transformation(new Vector3f(), rotation, new Vector3f(x * scale, y * scale, z * scale), new Quaternionf());
    }

    public static boolean climbing(Player player) {
        if (player.isSpectator() || player.isPassenger()) return false;
        for (var marker : player.level().getEntitiesOfClass(Display.BlockDisplay.class, player.getBoundingBox().inflate(.9, 14, .9))) {
            if (marker.getCustomName() == null) continue;
            String name = marker.getCustomName().getString();
            int offset;
            if (name.startsWith(ART_PREFIX + "LADDER|")) offset = (ART_PREFIX + "LADDER|").length();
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
        restoreDisguise(player);
        ((BrushFootwearData)player).creeperborn$shoes("", "");
        restoreFlight(player);
    }

    private static void restoreFlight(Player player) {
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
    }

    private static void restoreDisguise(Player player) {
        ((BrushDisguiseData)player).creeperborn$brushSkin("");
        String disguise = recoveryTag(player, DISGUISE);
        if (disguise != null) {
            player.setInvisible(Boolean.parseBoolean(disguise));
            player.removeTag(DISGUISE + disguise);
        }
    }

    public static float damage(Player player, DamageSource damage, float amount) {
        if (damage.is(net.minecraft.tags.DamageTypeTags.IS_FALL) && savedTime(player, LANDING) > now(player)
                && !Phoenix.bypass(damage)) return 0;
        if (damage.is(net.minecraft.tags.DamageTypeTags.IS_FALL) && !player.isCrouching() && !Phoenix.bypass(damage)) {
            for (Map<PaintingGroup, Creation> group : creations.values()) {
                Creation pad = group.get(PaintingGroup.OTHER);
                if (pad != null && pad.kind == Kind.TRAMPOLINE && pad.level == player.level() && pad.body().isAlive()
                        && now(player) < pad.expires && onBouncePad(pad, player)) return 0;
            }
        }
        Creation creation = activeShield(player);
        if (creation == null || Phoenix.bypass(damage)) return amount;
        Vec3 source = damage.getSourcePosition();
        if (damage.getEntity() == null || source == null || !inFront(player, source.subtract(player.position()))) return amount;
        float blocked = amount * (.32f + creation.drawing.detail() * .045f);
        if (creation.kind == Kind.MIRROR && damage.getDirectEntity() == damage.getEntity()
                && damage.getEntity() instanceof LivingEntity attacker && canReflect(player, attacker)
                && attacker.distanceToSqr(player) <= 16 && reflecting.get() == null) {
            reflecting.set(true);
            try {
                ZoanPowers.poweredHit(player, attacker, "brush", player.damageSources().playerAttack(player), Math.min(6, blocked));
                mirrorSparks(creation);
            } finally {
                reflecting.remove();
            }
        }
        creation.body().hurtServer(creation.level, damage, blocked);
        return amount - blocked;
    }

    private static Creation activeShield(Player player) {
        Creation c = active(player, PaintingGroup.OTHER);
        return c != null && c.kind.shield() && c.player == player && c.level == player.level()
            && c.body().isAlive() && now(player) < c.expires && canEdit(player) ? c : null;
    }

    private static boolean inFront(Player player, Vec3 direction) {
        return direction.multiply(1, 0, 1).normalize().dot(Vec3.directionFromRotation(0, player.getYRot())) > .35;
    }

    private static boolean canReflect(Player player, LivingEntity attacker) {
        return PowerTargets.allowed(player, attacker);
    }

    public static Player reflectArrow(Projectile projectile, net.minecraft.world.entity.Entity hit) {
        if (projectile.level().isClientSide()
                || !(projectile instanceof Arrow || projectile instanceof SpectralArrow)) return null;
        Player wearer = hit instanceof Player player ? player : hit instanceof PaintedCreation body ? body.painter() : null;
        if (wearer == null) return null;
        Creation c = activeShield(wearer);
        if (c == null || c.kind != Kind.MIRROR || hit != wearer && hit != c.body()
                || !inFront(wearer, projectile.getDeltaMovement().reverse())) return null;
        if (!(projectile.getOwner() instanceof LivingEntity attacker) || !canReflect(wearer, attacker)) return null;
        c.body().hurtServer(c.level, attacker.damageSources().arrow((net.minecraft.world.entity.projectile.arrow.AbstractArrow)projectile, attacker), 4);
        mirrorSparks(c);
        return wearer;
    }

    private static void mirrorSparks(Creation c) {
        Vec3 at = c.body().getBoundingBox().getCenter();
        c.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 10, .24, .35, .24, .07);
    }

    static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) tickPlayer(player);
        tickPellets();
        BrushSigils.tick();
    }

    static void tickPlayer(Player player) {
        long time = now(player);
        Press press = presses.get(player.getUUID());
        if (press != null && (time > press.expires || !canEdit(player))) cancelInput(player);
        for (Creation creation : List.copyOf(activePaintings(player).values())) tickCreation(player, creation, time);
    }

    private static void tickCreation(Player player, Creation c, long time) {
        boolean withElement = (c.kind == Kind.FIGHTER || c.kind == Kind.SIGIL) && !player.entityTags().contains("cb_mode_fruit")
            && Progress.selected(player) != null && unlocked(player) && Dark.matches(player, "brush");
        if (c.player != player || player.level() != c.level || !available(player)
                || !(selected(player) || withElement) || time >= c.expires
                || c.parts.stream().anyMatch(part -> part.art.isRemoved() || !part.body.isAlive()) || c.board != null && (c.board.isRemoved() || player.getVehicle() != c.board)) {
            finish(c);
            return;
        }
        if (c.kind == Kind.SIGIL) {
            if (time < c.armedAt) return;
            Vec3 origin = c.art().position();
            LivingEntity target = BrushSigils.steppedOn(player, c.level, origin);
            if (target != null) {
                finish(c);
                BrushSigils.cast(player, target, c.level, origin, c.ink);
            }
            return;
        }
        if (c.kind.footwear()) {
            for (int i = 0; i < c.parts.size(); i++) {
                Part shoe = c.parts.get(i);
                Vec3 at = footPosition(player, 1, i == 0 ? -1 : 1);
                shoe.art.setPos(at);
                shoe.art.setTransformation(artTransform(c.kind, player.getPreciseBodyRotation(1),
                    footPitch(player, 1, i == 0 ? -1 : 1), 0));
                placeBody(shoe.body, c.kind, at);
            }
        } else if (followsOwner(c.kind)) {
            float yaw = c.board == null ? player.getYRot() : c.board.getYRot();
            c.art().setPos(attachedPosition(c.kind, player, 1));
            c.art().setTransformation(artTransform(c.kind, yaw, c.kind.held() || c.kind.headwear() || c.kind.shield() ? player.getXRot() : 0,
                0, c.kind.ranged() && c.drawing.muzzleLeft(), 1));
        } else if (c.kind == Kind.TRAMPOLINE) {
            bounce(c);
        } else if (c.kind == Kind.FIGHTER || c.kind == Kind.TANK) {
            for (Part part : c.parts) fight(c, part, time);
        }
        if (c.kind.flight()) player.resetFallDistance();
        if (!c.kind.structure() && !c.kind.footwear() && c.kind != Kind.FIGHTER && c.kind != Kind.TANK)
            placeBody(c.body(), c.kind, c.art().position());
        if (time % 10 == 0) {
            for (Mob enemy : c.level.getEntitiesOfClass(Mob.class, c.body().getBoundingBox().inflate(3))) {
                if (enemy instanceof Enemy && enemy.isAlive() && enemy.getTarget() == null
                        && !player.isAlliedTo(enemy) && enemy.hasLineOfSight(c.body())) {
                    enemy.setTarget(c.body());
                }
            }
        }
    }

    public static boolean followsOwner(Kind kind) {
        return kind.flight() || kind.waterRide() || kind.headwear() || kind.footwear() || kind.shield() || kind == Kind.DISGUISE || kind.held();
    }

    public static Vec3 attachedPosition(Kind kind, Player owner, float partial) {
        Vec3 feet = owner.getPosition(partial);
        float yaw = owner.getViewYRot(partial);
        if (kind == Kind.FLIGHT || kind.waterRide()) return feet.add(0, -.10, 0);
        if (kind == Kind.JETPACK) return feet.add(0, .77, 0).subtract(Vec3.directionFromRotation(0, yaw).scale(.32));
        if (kind.hat()) return owner.getEyePosition(partial).add(0, .19, 0);
        if (kind == Kind.MASK || kind == Kind.SCUBA)
            return owner.getEyePosition(partial).add(owner.getViewVector(partial).scale(.28)).add(0, -.22, 0);
        if (kind.shield()) return feet.add(0, .23, 0).add(owner.getViewVector(partial).scale(.72));
        if (kind.ranged()) return gunPosition(kind, owner, partial);
        if (kind.held()) {
            double side = owner.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT ? -1 : 1;
            double angle = Math.toRadians(yaw);
            return owner.getEyePosition(partial).add(-Math.cos(angle) * side * .38, -.55, -Math.sin(angle) * side * .38)
                .add(owner.getViewVector(partial).scale(.55));
        }
        return feet;
    }

    public static Vec3 gunPosition(Kind kind, Player owner, float partial) {
        float yaw = owner.getViewYRot(partial);
        int hand = owner.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT ? -1 : 1;
        return owner.getEyePosition(partial).add(Vec3.directionFromRotation(0, yaw + 90).scale(.42 * hand))
            .add(owner.getViewVector(partial).scale(kind == Kind.GUN || kind == Kind.BLASTER ? .50 : .54))
            .add(0, -.41, 0);
    }

    public static float footPitch(Player owner, float partial, int side) {
        if (owner.getAbilities().flying || owner.isPassenger()) return 0;
        float phase = owner.walkAnimation.position(partial) * .6662f;
        float strength = Math.clamp(owner.walkAnimation.speed(partial), 0, 1);
        return (float)Math.toDegrees(Math.cos(phase) * strength * side * 1.4);
    }

    public static Vec3 footPosition(Player owner, float partial, int side) {
        float yaw = owner.getPreciseBodyRotation(partial);
        double stride = Math.toRadians(footPitch(owner, partial, side));
        return owner.getPosition(partial).add(Vec3.directionFromRotation(0, yaw + 90).scale(.13 * side))
            .add(Vec3.directionFromRotation(0, yaw).scale(.02 - .72 * Math.sin(stride)))
            .add(0, .72 * (1 - Math.cos(stride)) - .015, 0);
    }

    private static Vec3 muzzle(Player player, Kind kind) {
        double barrel = switch (kind) {
            case SHOTGUN, ASSAULT, LAUNCHER -> .45;
            case SNIPER -> .58;
            default -> .25;
        };
        return attachedPosition(kind, player, 1).add(player.getLookAngle().scale(barrel)).add(0, .26, 0);
    }

    private static boolean onBouncePad(Creation c, Player p) {
        Vec3 at = c.art().position();
        return Math.abs(p.getX() - at.x) <= 1.2 && Math.abs(p.getZ() - at.z) <= 1.2
            && p.getY() >= at.y - .12 && p.getY() <= at.y + .45;
    }

    private static void bounce(Creation c) {
        bouncePlayer(c, c.player);
        for (Player player : c.level.players()) if (player != c.player) bouncePlayer(c, player);
    }

    private static void bouncePlayer(Creation c, Player p) {
        if (!p.isAlive() || p.isSpectator() || p.isPassenger() || p.isCrouching() || !onBouncePad(c, p)
                || !(p.onGround() || p.getDeltaMovement().y < -.12) || now(p) < savedTime(p, BOUNCE)) return;
        storeTime(p, BOUNCE, now(p) + 12);
        storeTime(p, LANDING, now(p) + 100);
        Vec3 motion = p.getDeltaMovement();
        Rubber.impulse(p, new Vec3(motion.x, .9 + .14 * tier(c.player) + .035 * c.drawing.detail(), motion.z));
        c.level.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + .1, p.getZ(), 12, .35, .08, .35, .05);
    }

    static void useWeapon(Player player, boolean repeat) {
        Creation c = active(player, PaintingGroup.WEAPON);
        if (c == null || !canEdit(player) || !c.kind.held() || !player.getMainHandItem().isEmpty()
                || repeat && !c.automatic) return;
        String ready = "cb_brush_weapon_ready_";
        if (now(player) < savedTime(player, ready) || player.getFoodData().getFoodLevel() <= 6) return;
        boolean ranged = c.kind.ranged();
        int recovery = switch (c.kind) {
            case KNIFE -> 6;
            case SPEAR -> 13;
            case SWORD -> 9;
            case SHOTGUN -> c.automatic ? 10 : 18;
            case ASSAULT -> c.automatic ? 4 : 10;
            case SNIPER -> 24;
            case LAUNCHER -> 38;
            default -> c.automatic ? 6 : 12;
        };
        storeTime(player, ready, now(player) + recovery);
        Vec3 from = player.getEyePosition();
        Vec3 aim = player.getLookAngle();
        double range = ranged ? c.kind.shotRange(tier(player)) : c.drawing.meleeReach();
        if (ranged && !c.drawing.laserShot()) {
            pellets.add(new Pellet(c, from, aim, range));
            if (c.kind == Kind.SHOTGUN) {
                Vec3 right = Vec3.directionFromRotation(0, player.getYRot() + 90);
                Vec3 up = aim.cross(right);
                double spread = .18;
                for (int pellet = 0; pellet < 6; pellet++) {
                    double angle = Math.PI * pellet / 3;
                    Vec3 direction = aim.add(right.scale(spread * Math.cos(angle)))
                        .add(up.scale(spread * Math.sin(angle))).normalize();
                    pellets.add(new Pellet(c, from, direction, range));
                }
            }
            Vec3 muzzle = muzzle(player, c.kind);
            c.level.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 4, .06, .06, .06, .03);
        } else {
            Impact impact = trace(c, from, aim, range);
            if (ranged) {
                Vec3 muzzle = muzzle(player, c.kind);
                int steps = Math.clamp((int)(muzzle.distanceTo(impact.point) * 2), 3, 60);
                var beam = new DustParticleOptions(c.effect.beamColor, .7f);
                for (int i = 0; i <= steps; i++) {
                    Vec3 point = muzzle.lerp(impact.point, (double)i / steps);
                    c.level.sendParticles(beam, point.x, point.y, point.z, 1, 0, 0, 0, 0);
                }
            } else {
                player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                if (c.kind == Kind.SWORD)
                    c.level.sendParticles(ParticleTypes.SWEEP_ATTACK, from.x + aim.x, from.y - .35, from.z + aim.z,
                        1, 0, 0, 0, 0);
            }
            if (impact.target != null) weaponImpact(c, impact);
        }
        player.causeFoodExhaustion(.25f);
    }

    static boolean headshot(LivingEntity target, Vec3 point) {
        if (target instanceof PaintedCreation) return false;
        double head = target.getEyeY();
        double halfHeight = Math.clamp(target.getBbHeight() * .16, .09, .28);
        return Math.abs(point.y - head) <= halfHeight;
    }

    private static void weaponImpact(Creation c, Impact impact) {
        boolean head = c.kind.ranged() && headshot(impact.target, impact.point);
        if (strike(c, c.firstPart(), impact.target, weaponDamage(c) * (head ? 1.5f : 1)) && head)
            headshotParticles(c, impact.point);
    }

    private static void headshotParticles(Creation c, Vec3 point) {
        c.level.sendParticles(ParticleTypes.CRIT, point.x, point.y, point.z, 10, .14, .14, .14, .12);
    }

    private static float weaponDamage(Creation c) {
        int base = switch (c.kind) {
            case KNIFE, GUN, BLASTER -> 3;
            case ASSAULT -> 4;
            case SNIPER, LAUNCHER -> 8;
            default -> 5;
        };
        return base + tier(c.player) + .6f * c.drawing.detail();
    }

    private static Impact trace(Creation c, Vec3 from, Vec3 aim, double range) {
        Player player = c.player;
        Vec3 end = from.add(aim.scale(range));
        var wall = c.level.clip(new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        LivingEntity target = null;
        Vec3 point = end;
        double nearest = from.distanceToSqr(end) + .0001;
        for (var candidate : c.level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(.6))) {
            if (!weaponTarget(player, candidate)) continue;
            var box = candidate.getBoundingBox().inflate(.18);
            var impact = box.contains(from) ? java.util.Optional.of(from) : box.clip(from, end);
            if (impact.isPresent() && from.distanceToSqr(impact.get()) < nearest) {
                point = impact.get();
                nearest = from.distanceToSqr(point);
                target = candidate;
            }
        }
        return new Impact(point, target, wall.getType() != HitResult.Type.MISS);
    }

    private static boolean weaponTarget(Player owner, LivingEntity target) {
        return PowerTargets.allowed(owner, target)
            && (!(target instanceof PaintedCreation painted) || painted.painter() != owner);
    }

    static void tickPellets() {
        var active = List.copyOf(pellets);
        pellets.clear();
        for (Pellet pellet : active) {
            Creation c = pellet.creation;
            if (!canEdit(c.player) || active(c.player, PaintingGroup.WEAPON) != c) continue;
            double step = Math.min(c.kind.shotSpeed(), pellet.left);
            Impact impact = trace(c, pellet.at, pellet.direction, step);
            Vec3 at = impact.point;
            if (!c.level.hasChunkAt(BlockPos.containing(at))) continue;
            boolean rocket = c.kind == Kind.LAUNCHER;
            if (c.kind == Kind.SHOTGUN) {
                c.level.sendParticles(new DustParticleOptions(c.effect.beamColor, .7f),
                    at.x, at.y, at.z, 2, .04, .04, .04, .01);
            } else {
                c.level.sendParticles(rocket ? ParticleTypes.FLAME : ParticleTypes.SMOKE, at.x, at.y, at.z,
                    rocket ? 5 : 2, .08, .08, .08, .02);
            }
            if (rocket && (impact.target != null || impact.stopped || pellet.left <= step)) {
                rocketBlast(c, impact, pellet.direction);
            } else if (impact.target != null) {
                weaponImpact(c, impact);
            } else if (!impact.stopped && pellet.left > step) {
                pellets.add(new Pellet(c, at, pellet.direction, pellet.left - step));
            }
        }
    }

    private static void rocketBlast(Creation c, Impact impact, Vec3 direction) {
        // Start just outside the struck face so nearby targets still need a clear path from the blast.
        Vec3 center = impact.point.subtract(direction.scale(.08));
        double radius = 2.25 + .5 * tier(c.player);
        c.level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y, center.z, 4, .55, .4, .55, .04);
        c.level.playSound(null, center.x, center.y, center.z, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),
            net.minecraft.sounds.SoundSource.PLAYERS, 1, .9f);
        var victims = c.level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
            target -> weaponTarget(c.player, target));
        for (var target : victims) {
            Vec3 point = target.getBoundingBox().getCenter();
            double distance = point.distanceTo(center);
            if (target != impact.target && (distance > radius || c.level.clip(new ClipContext(center, point,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.player)).getType() != HitResult.Type.MISS)) continue;
            float fraction = target == impact.target ? 1 : (float)(.85 - .60 * distance / radius);
            boolean head = target == impact.target && headshot(target, impact.point);
            if (strike(c, c.firstPart(), target, fraction * weaponDamage(c) * (head ? 1.5f : 1))) {
                if (head) headshotParticles(c, impact.point);
                Vec3 away = center.subtract(point);
                target.knockback(fraction * .75, away.x, away.z, c.player.damageSources().playerAttack(c.player), 0, true);
            }
        }
    }

    private static boolean strike(Creation c, Part part, LivingEntity target, float damage) {
        Player player = c.player;
        boolean electric = c.effect == BrushDrawing.Effect.LIGHTNING;
        var source = electric ? new DamageSource(player.damageSources().lightningBolt().typeHolder(), player)
            : player.damageSources().playerAttack(player);
        float bonus = electric ? 2 : 0;
        if (!ZoanPowers.poweredHit(player, target, "brush", source, damage + bonus)) return false;
        switch (c.effect) {
            case FIRE -> {
                target.igniteForSeconds(3);
                impactParticles(c, target, ParticleTypes.FLAME, 10, .03);
            }
            case LIGHTNING -> impactParticles(c, target, ParticleTypes.ELECTRIC_SPARK, 14, .12);
            case POISON -> {
                target.addEffect(new MobEffectInstance(MobEffects.POISON, 100), player);
                impactParticles(c, target, new DustParticleOptions(c.effect.beamColor, .85f), 12, .06);
            }
            case FROST -> {
                target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1), player);
                impactParticles(c, target, ParticleTypes.SNOWFLAKE, 13, .08);
            }
            case KNOCKBACK -> {
                Vec3 origin = c.kind.held() ? player.position() : part.body.position();
                Vec3 towardOrigin = origin.subtract(target.position());
                target.knockback(.65 + .14 * tier(player), towardOrigin.x, towardOrigin.z, source, damage, true);
                impactParticles(c, target, ParticleTypes.CLOUD, 10, .1);
            }
            case NONE -> {}
        }
        return true;
    }

    private static void impactParticles(Creation c, LivingEntity target,
                                        net.minecraft.core.particles.ParticleOptions particle, int count, double speed) {
        c.level.sendParticles(particle, target.getX(), target.getY() + .6, target.getZ(), count, .35, .4, .35, speed);
    }

    private static void fight(Creation c, Part part, long time) {
        boolean tank = c.kind == Kind.TANK;
        PaintedCreation body = part.body;
        Vec3 from = body.position();
        int tier = tier(c.player);
        double search = 20 + 4 * tier;
        double leash = c.guarding ? 6 + 2 * tier : search + 12;
        LivingEntity target = body.getTarget();
        if (!canPursue(c, target, leash) || c.guarding && c.player.distanceToSqr(body) > leash * leash) {
            target = null;
            body.setTarget(null);
        }
        // Stagger searches across owners and keep the current enemy between searches.
        boolean refresh = Math.floorMod(time + body.getId(), 10) == 0;
        if (refresh && (target == null || c.guarding) && c.player.distanceToSqr(body) <= leash * leash) {
            target = nearestEnemy(c, body, search, leash);
            body.setTarget(target);
        }

        double attackRange = tank ? 6 : 1.85;
        boolean canAttack = target != null && from.distanceToSqr(target.position()) <= attackRange * attackRange
            && body.hasLineOfSight(target);
        Vec3 goal = target == null ? c.player.position() : target.position();
        boolean nextToOwner = target == null && from.distanceToSqr(goal) <= 3.5 * 3.5;
        if (canAttack || nextToOwner) {
            body.getNavigation().stop();
        } else if (refresh) {
            double speed = target == null ? 1.05 : tank ? 1.22 : 1.5;
            body.getNavigation().moveTo(goal.x, goal.y, goal.z, target == null ? 2 : 0, speed);
        }

        if (canAttack && Math.floorMod(time + body.getId(), tank ? 25 : 16) == 0) {
            float damage = (tank ? 4 : 3) + tier + part.drawing.detail() * .65f;
            if (strike(c, part, target, damage) && target instanceof Mob enemy && enemy.isAlive()) {
                enemy.setLastHurtByMob(body);
                enemy.setTarget(body);
            }
            c.level.sendParticles(new DustParticleOptions(0xB479C5, 1), goal.x, goal.y + .7, goal.z, 8, .24, .22, .24, .04);
        }

        Vec3 facing = canAttack ? goal.subtract(from) : body.getDeltaMovement();
        float yaw = facing.horizontalDistanceSqr() > .0001
            ? (float)Math.toDegrees(Math.atan2(-facing.x, facing.z)) : body.getYRot();
        if (c.kind == Kind.FIGHTER && c.drawing.snakeProfile()) yaw -= 90;
        pose(part.art, from, yaw, c.kind, 0);
    }

    private static boolean canPursue(Creation c, LivingEntity enemy, double leash) {
        if (!PowerTargets.hostile(c.player, enemy) || c.player.distanceToSqr(enemy) > leash * leash) return false;
        return !c.guarding || !(enemy instanceof Player)
            || (c.player.getLastHurtByMob() == enemy && c.player.tickCount - c.player.getLastHurtByMobTimestamp() <= 200);
    }

    private static LivingEntity nearestEnemy(Creation c, PaintedCreation body, double radius, double leash) {
        var order = java.util.Comparator.<LivingEntity, Boolean>comparing(e ->
            c.guarding && e != c.player.getLastHurtByMob() && (!(e instanceof Mob mob) || mob.getTarget() != c.player)).thenComparing(e -> c.parts.stream()
            .anyMatch(part -> part.body != body && part.body.getTarget() == e)).thenComparingDouble(body::distanceToSqr);
        return c.level.getEntitiesOfClass(LivingEntity.class, body.getBoundingBox().inflate(radius, 8, radius))
            .stream().filter(e -> canPursue(c, e, leash) && body.distanceToSqr(e) <= radius * radius)
            .sorted(order).limit(4)
            .filter(e -> body.hasLineOfSight(e) || body.getNavigation().createPath(e, 1) != null)
            .findFirst().orElse(null);
    }

    public static List<AABB> barrierBounds(ServerLevel level) {
        if (creations.isEmpty()) return List.of();
        return creations.values().stream().map(paintings -> paintings.get(PaintingGroup.BARRIER))
            .filter(c -> c != null && c.level == level && c.body().isAlive())
            .map(c -> c.body().getBoundingBox()).toList();
    }

    static void shatter(PaintedCreation body) {
        Player painter = body.painter();
        Creation c = painter == null ? null : activePaintings(painter).values().stream()
            .filter(creation -> creation.parts.stream().anyMatch(part -> part.body == body)).findFirst().orElse(null);
        Part hit = c == null ? null : c.parts.stream().filter(part -> part.body == body).findFirst().orElse(null);
        if (hit == null) {
            body.discard();
            return;
        }
        Vec3 center = body.getBoundingBox().getCenter();
        int[] counts = new int[BrushDrawing.COLORS.length];
        for (byte pixel : hit.drawing.pixels()) if (pixel > 0) counts[pixel]++;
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
        if (c.kind == Kind.FIGHTER && c.parts.size() > 1) {
            c.parts.remove(hit);
            hit.discard();
        } else finish(c);
    }

    private static void finish(Creation creation) {
        Map<PaintingGroup, Creation> paintings = creations.get(creation.player.getUUID());
        if (paintings == null || !paintings.remove(PaintingGroup.of(creation.kind), creation)) return;
        if (paintings.isEmpty()) creations.remove(creation.player.getUUID());
        if (creation.board != null) {
            if (creation.player.getVehicle() == creation.board) creation.player.stopRiding();
            creation.board.discard();
        }
        creation.parts.forEach(Part::discard);
        if (creation.kind.footwear()) ((BrushFootwearData)creation.player).creeperborn$shoes("", "");
        if (creation.kind.flight()) restoreFlight(creation.player);
        if (creation.kind == Kind.DISGUISE) restoreDisguise(creation.player);
    }

    static void dismissDrawing(Player player, BrushDrawing drawing) {
        for (Creation current : List.copyOf(activePaintings(player).values()))
            if (current.drawing == drawing) finish(current);
    }

    static void forget(Player player) {
        cancelInput(player);
        for (Creation creation : List.copyOf(activePaintings(player).values())) finish(creation);
        recover(player);
    }

    static void clear() {
        BrushSigils.clear();
        for (Map<PaintingGroup, Creation> paintings : List.copyOf(creations.values()))
            for (Creation c : List.copyOf(paintings.values())) finish(c);
        presses.clear();
        pellets.clear();
    }
}
