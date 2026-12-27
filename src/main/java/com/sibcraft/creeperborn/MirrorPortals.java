package com.sibcraft.creeperborn;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

public final class MirrorPortals {
    static final float WIDTH = 1.5f;
    static final float HEIGHT = 2.45f;
    private static final int REENTRY_TICKS = 30;

    record Portal(UUID id, UUID owner, String ownerName, String dimension, double x, double y, double z,
                  float yaw, String name, byte[] pixels, boolean teammates) {
        Vec3 position() { return new Vec3(x, y, z); }
        Vec3 normal() { return Vec3.directionFromRotation(0, yaw); }
        Portal edit(String label, boolean team) {
            return new Portal(id, owner, ownerName, dimension, x, y, z, yaw, label, pixels, team);
        }
    }

    private record Ledger(List<Portal> portals) {}
    private record View(Display.BlockDisplay art, PaintedCreation hitbox) {
        boolean alive() { return !art.isRemoved() && !hitbox.isRemoved(); }
        void discard() { art.discard(); hitbox.discard(); }
    }
    private record Position(ServerLevel level, Vec3 feet) {}
    private record Pending(UUID source, boolean edit, long expires) {}

    private static Path path;
    private static List<Portal> portals = List.of();
    private static final Map<UUID, View> visuals = new HashMap<>();
    private static final Map<UUID, UUID> hitboxes = new HashMap<>();
    private static final Map<UUID, Position> previous = new HashMap<>();
    private static final Map<UUID, Pending> pending = new HashMap<>();
    private static final Map<UUID, Long> cooldown = new HashMap<>();

    private MirrorPortals() {}

    public static int capacity(int tier) { return tier >= 3 ? 8 : tier == 2 ? 4 : 2; }

    static void load(MinecraftServer server) {
        clear();
        path = server.getWorldPath(LevelResource.ROOT).resolve("creeperborn-mirror-portals.json");
        portals = List.copyOf(WorldJson.read(path, Ledger.class, new Ledger(List.of())).portals);
    }

    private static void save(List<Portal> updated) {
        WorldJson.write(path, new Ledger(updated));
        portals = List.copyOf(updated);
    }

    static List<Portal> owned(Player player) {
        return portals.stream().filter(portal -> portal.owner.equals(player.getUUID())).toList();
    }

    static String place(Player owner, ServerLevel level, BrushDrawing drawing, Vec3 position, float yaw) {
        String dimension = level.dimension().identifier().toString();
        Vec3 center = new Vec3(Math.floor(position.x) + .5, position.y, Math.floor(position.z) + .5);
        var area = net.minecraft.world.phys.AABB.ofSize(center.add(0, HEIGHT / 2, 0), WIDTH, HEIGHT, WIDTH);
        if (area.minY < level.getMinY() || area.maxY >= level.getMaxY() || !level.getWorldBorder().isWithinBounds(area)
                || !level.noBlockCollision(owner, area))
            return "Give the mirror portal open space above dry ground.";
        if (portals.stream().anyMatch(entry -> entry.dimension.equals(dimension) && center.distanceToSqr(entry.position()) < 2.25))
            return "Place this mirror farther from the existing portal.";

        int maximum = capacity(BrushPowers.tier(owner));
        List<Portal> originals = owned(owner);
        List<Portal> removed = originals.subList(0, Math.max(0, originals.size() - maximum + 1));
        var next = new ArrayList<>(portals);
        next.removeAll(removed);
        String label = drawing.name().replaceFirst("(?i)^\\s*(?:mirror\\s+portal|portal\\s+mirror)\\b[\\s:–—-]*", "").strip();
        if (label.isBlank()) label = "Mirror " + (originals.size() - removed.size() + 1);
        var portal = new Portal(UUID.randomUUID(), owner.getUUID(), owner.getScoreboardName(), dimension,
            center.x, center.y, center.z, Direction.fromYRot(yaw).toYRot(), label, drawing.pixels().clone(), false);
        next.add(portal);
        save(next);
        removed.forEach(old -> drop(old.id));
        spawn(level, portal);
        owner.causeFoodExhaustion(1);
        return "Placed " + label + " • " + (originals.size() - removed.size() + 1) + "/" + maximum + " mirrors"
            + (removed.isEmpty() ? "" : " • Replaced " + removed.getFirst().name);
    }

    private static Portal find(UUID id) {
        for (Portal portal : portals) if (portal.id.equals(id)) return portal;
        return null;
    }

    private static ServerLevel level(MinecraftServer server, Portal portal) {
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(portal.dimension)));
    }

    private static void spawn(ServerLevel level, Portal portal) {
        Vec3 at = portal.position();
        var art = BrushPowers.createArt(level, null, new BrushDrawing(portal.name, portal.pixels),
            BrushDrawing.Kind.MIRROR_PORTAL, at, portal.yaw, 0);
        if (art == null) return;
        var hitbox = PaintedCreation.TYPE.create(level, EntitySpawnReason.TRIGGERED);
        if (hitbox == null) { art.discard(); return; }
        hitbox.configure(null, WIDTH, HEIGHT, 20);
        hitbox.snapTo(at, portal.yaw, 0);
        if (!level.addFreshEntity(hitbox)) { art.discard(); return; }
        visuals.put(portal.id, new View(art, hitbox));
        hitboxes.put(hitbox.getUUID(), portal.id);
    }

    private static void drop(UUID id) {
        View view = visuals.remove(id);
        if (view != null) {
            hitboxes.remove(view.hitbox.getUUID());
            view.discard();
        }
    }

    private static boolean sameLevel(Portal source, ServerLevel level) {
        return source.dimension.equals(level.dimension().identifier().toString());
    }

    private static boolean canUse(ServerPlayer player, Portal portal) {
        if (portal.owner.equals(player.getUUID())) return true;
        if (!portal.teammates || player.getTeam() == null) return false;
        ServerPlayer owner = player.level().getServer().getPlayerList().getPlayer(portal.owner);
        String name = owner == null ? portal.ownerName : owner.getScoreboardName();
        return player.getTeam() == player.level().getScoreboard().getPlayersTeam(name);
    }

    private static boolean nearby(ServerPlayer player, Portal portal, double distance) {
        return player.isAlive() && !player.isSpectator() && sameLevel(portal, player.level())
            && player.position().distanceToSqr(portal.position()) <= distance * distance;
    }

    private static List<Portal> destinations(ServerPlayer player, Portal source) {
        return portals.stream().filter(portal -> portal.owner.equals(source.owner)
            && portal.dimension.equals(source.dimension) && !portal.id.equals(source.id) && canUse(player, portal)).toList();
    }

    static boolean interact(ServerPlayer player, Entity entity) {
        Portal portal = find(hitboxes.get(entity.getUUID()));
        if (portal == null) return false;
        if (portal.owner.equals(player.getUUID()) && nearby(player, portal, 6)) editMenu(player, portal);
        return true;
    }

    private static void editMenu(ServerPlayer player, Portal portal) {
        pending.put(player.getUUID(), new Pending(portal.id, true, player.level().getGameTime() + 1200));
        MirrorPortalNetwork.open(player, new MirrorPortalNetwork.Menu(true, portal.id.toString(), portal.name,
            portal.teammates, owned(player).size(), capacity(BrushPowers.tier(player)), List.of()));
    }

    static void action(ServerPlayer player, MirrorPortalNetwork.Action action) {
        Pending request = pending.get(player.getUUID());
        if (request == null || !request.source.toString().equals(action.source())) return;
        pending.remove(player.getUUID());
        Portal source = find(request.source);
        if (source == null || request.expires < player.level().getGameTime() || !nearby(player, source, request.edit ? 6 : 3)) return;
        if (request.edit) {
            if (!source.owner.equals(player.getUUID())) return;
            if (action.operation() == 1) {
                remove(source);
                Creeperborn.say(player, "Deleted " + source.name + " • " + owned(player).size() + "/" + capacity(BrushPowers.tier(player)) + " mirrors");
            } else if (action.operation() == 0) {
                String name = action.value().strip();
                if (name.isBlank() || name.codePoints().anyMatch(Character::isISOControl)) return;
                var next = new ArrayList<>(portals);
                next.set(next.indexOf(source), source.edit(name, action.teammates()));
                save(next);
                Creeperborn.say(player, "Mirror saved as " + name + ".");
            }
        } else if (action.operation() == 2 && canUse(player, source)) {
            for (Portal candidate : destinations(player, source)) {
                if (candidate.id.toString().equals(action.value())) {
                    travel(player, candidate);
                    return;
                }
            }
        }
    }

    private static void remove(Portal portal) {
        var next = new ArrayList<>(portals);
        next.remove(portal);
        save(next);
        drop(portal.id);
    }

    static void reset(Player player) {
        List<Portal> removed = owned(player);
        if (removed.isEmpty()) return;
        var next = new ArrayList<>(portals);
        next.removeAll(removed);
        save(next);
        removed.forEach(portal -> drop(portal.id));
    }

    private static void enter(ServerPlayer player, Portal source) {
        if (!canUse(player, source)) return;
        var choices = destinations(player, source);
        cooldown.put(player.getUUID(), player.level().getGameTime() + REENTRY_TICKS);
        if (choices.isEmpty()) {
            Creeperborn.say(player, "This mirror has no linked destination in this dimension.");
        } else if (choices.size() == 1) {
            travel(player, choices.getFirst());
        } else {
            pending.put(player.getUUID(), new Pending(source.id, false, player.level().getGameTime() + 1200));
            player.setDeltaMovement(Vec3.ZERO);
            MirrorPortalNetwork.open(player, new MirrorPortalNetwork.Menu(false, source.id.toString(), source.name,
                false, 0, 0, choices.stream().map(p -> new MirrorPortalNetwork.Choice(p.id.toString(), p.name,
                    (int)Math.floor(p.x) + ", " + (int)Math.floor(p.y) + ", " + (int)Math.floor(p.z))).toList()));
        }
    }

    static Vec3 exitPosition(ServerLevel level, Player player, Portal portal) {
        Vec3 center = portal.position();
        for (double offset : new double[]{1.25, -1.25}) {
            Vec3 feet = center.add(portal.normal().scale(offset));
            BlockPos block = BlockPos.containing(feet);
            if (!level.getWorldBorder().isWithinBounds(block)) continue;
            level.getChunkAt(block);
            if (!player.getAbilities().flying) {
                var ground = TerrainSurface.below(level, player, feet.add(0, .6, 0), 1.8);
                if (ground == null) continue;
                feet = new Vec3(feet.x, ground.getLocation().y, feet.z);
            }
            var room = player.getBoundingBox().move(feet.subtract(player.position()));
            if (room.minY < level.getMinY() || room.maxY >= level.getMaxY() || !level.getWorldBorder().isWithinBounds(room)) continue;
            if (level.getFluidState(BlockPos.containing(feet)).isEmpty() && level.noBlockCollision(player, room)) return feet;
        }
        return null;
    }

    private static void travel(ServerPlayer player, Portal portal) {
        ServerLevel level = player.level();
        Vec3 feet = exitPosition(level, player, portal);
        if (feet == null) {
            Creeperborn.say(player, "Both exits at " + portal.name + " are blocked.");
            return;
        }
        if (player.teleportTo(level, feet.x, feet.y, feet.z, Set.of(), player.getYRot(), player.getXRot(), true)) {
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
            cooldown.put(player.getUUID(), level.getGameTime() + REENTRY_TICKS);
            previous.put(player.getUUID(), new Position(level, feet));
            Creeperborn.say(player, "Arrived at " + portal.name + ".");
        }
    }

    static boolean crossed(Portal portal, Vec3 before, Vec3 after, double playerHeight) {
        if (before.distanceToSqr(after) > 64) return false;
        Vec3 center = portal.position();
        Vec3 normal = portal.normal();
        double start = before.subtract(center).dot(normal);
        double end = after.subtract(center).dot(normal);
        if (start == end || start * end > 0 || end == 0) return false;
        Vec3 at = before.lerp(after, start / (start - end)).subtract(center);
        return Math.abs(at.x * normal.z - at.z * normal.x) <= WIDTH / 2
            && at.y < HEIGHT && at.y + playerHeight > 0;
    }

    private static void tickPlayer(ServerPlayer player) {
        ServerLevel level = player.level();
        Position prior = previous.put(player.getUUID(), new Position(level, player.position()));
        Pending request = pending.get(player.getUUID());
        long time = level.getGameTime();
        if (request != null) {
            Portal source = find(request.source);
            if (source == null || request.expires < time || !nearby(player, source, request.edit ? 6 : 3))
                pending.remove(player.getUUID());
            else return;
        }
        if (prior == null || prior.level != level || !player.isAlive() || player.isPassenger() || player.isSpectator()
                || time < cooldown.getOrDefault(player.getUUID(), 0L)) return;
        for (Portal portal : portals) {
            if (!sameLevel(portal, level) || !visuals.containsKey(portal.id) || !canUse(player, portal)) continue;
            if (crossed(portal, prior.feet, player.position(), player.getBbHeight())) {
                enter(player, portal);
                return;
            }
        }
    }

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 10 == 0) {
            for (Portal portal : portals) {
                ServerLevel level = level(server, portal);
                View view = visuals.get(portal.id);
                if (level == null || !level.hasChunkAt(BlockPos.containing(portal.position()))) {
                    drop(portal.id);
                } else if (view == null || !view.alive()) {
                    drop(portal.id);
                    spawn(level, portal);
                }
            }
        }
        if (!portals.isEmpty()) for (ServerPlayer player : server.getPlayerList().getPlayers()) tickPlayer(player);
    }

    static void disconnect(ServerPlayer player) {
        UUID id = player.getUUID();
        previous.remove(id);
        pending.remove(id);
        cooldown.remove(id);
    }

    static void clear() {
        visuals.values().forEach(View::discard);
        visuals.clear();
        hitboxes.clear();
        previous.clear();
        pending.clear();
        cooldown.clear();
        portals = List.of();
        path = null;
    }
}
