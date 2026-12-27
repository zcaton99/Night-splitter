package com.sibcraft.creeperborn;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class MirrorPortalRegression {
    private MirrorPortalRegression() {}

    static void run(MinecraftServer server) {
        var level = server.overworld();
        var owner = player(level, "PortalPainter");
        var guest = player(level, "PortalGuest");
        check(MirrorPortals.capacity(1) == 2 && MirrorPortals.capacity(2) == 4
            && MirrorPortals.capacity(3) == 8, "Tier limits are two, four, and eight");
        check(BrushPowers.consume(owner, Relics.brushFruit()), "The painter learns Brush");
        BrushPowers.grant(owner, 2);

        int x = 34, y = 146, z = 8;
        for (int dx = -2; dx <= 13; dx++) for (int dz = -4; dz <= 4; dz++) {
            level.setBlockAndUpdate(new BlockPos(x + dx, y - 1, z + dz), Blocks.STONE.defaultBlockState());
            for (int dy = 0; dy < 4; dy++)
                level.setBlockAndUpdate(new BlockPos(x + dx, y + dy, z + dz), Blocks.AIR.defaultBlockState());
        }
        var art = BrushRegression.ladder().pixels();
        owner.snapTo(x + .5, y, z - 1.5, 0, 47);
        var hall = new BrushDrawing("Mirror Portal: Hall", art);
        check(hall.kind() == BrushDrawing.Kind.MIRROR_PORTAL
            && new BrushDrawing("Mirror", art).kind() == BrushDrawing.Kind.MIRROR,
            "A portal and a reflecting mirror use separate sketch cues");
        check(BrushBook.save(owner, BrushBook.get(owner).revision(), -1, hall).isEmpty()
                && BrushBook.equip(owner, BrushBook.get(owner).revision(), 0, 0).isEmpty()
                && BrushPowers.summon(owner, 0).contains("1/4 mirrors"), "Summoning a saved painting places the first mirror");

        for (int i = 1; i <= 3; i++)
            place(owner, level, x + i * 3, y, z, "Base " + i);
        var original = MirrorPortals.owned(owner).getFirst();
        manage(owner, original, 0, "Renamed Hall", false);
        check(MirrorPortals.owned(owner).getFirst().id().equals(original.id())
            && MirrorPortals.owned(owner).getFirst().name().equals("Renamed Hall"), "Renaming keeps a mirror's original placement order");

        var result = place(owner, level, x + 12, y, z, "Base 4");
        check(result.contains("4/4 mirrors") && result.contains("Replaced Renamed Hall")
            && MirrorPortals.owned(owner).stream().map(MirrorPortals.Portal::name).toList()
                .equals(List.of("Base 1", "Base 2", "Base 3", "Base 4")),
            "The fifth tier-two mirror replaces only the oldest placement");

        var first = MirrorPortals.owned(owner).getFirst();
        var second = MirrorPortals.owned(owner).get(1);
        check(!MirrorPortals.crossed(first, first.position().add(2, 0, -1), first.position().add(2, 0, 1), 1.8)
            && MirrorPortals.crossed(first, first.position().add(0, 1.6, -1), first.position().add(0, 1.6, 1), 1.8),
            "The crossing check accepts airborne entries inside the glass and ignores entries beside it");

        cross(guest, first);
        check(guest.getX() < second.x(), "A private mirror does not transport another player");
        var scoreboard = level.getScoreboard();
        var team = scoreboard.addPlayerTeam("portal_regression");
        scoreboard.addPlayerToTeam(owner.getScoreboardName(), team);
        scoreboard.addPlayerToTeam(guest.getScoreboardName(), team);
        manage(owner, first, 0, first.name(), true);
        manage(owner, second, 0, second.name(), true);
        MirrorPortals.disconnect(guest);
        cross(guest, first);
        check(Math.abs(guest.getX() - second.x()) < .01
            && Math.abs(guest.getZ() - second.z()) > 1, "One eligible destination instantly transports a teammate");
        cross(guest, second);
        check(Math.abs(guest.getX() - second.x()) < .01, "The re-entry cooldown prevents an immediate round trip");

        cross(owner, first);
        MirrorPortals.action(owner, new MirrorPortalNetwork.Action(first.id().toString(), 2, second.id().toString(), false));
        check(Math.abs(owner.getX() - second.x()) < .01, "The destination menu can select a named mirror when more than one is available");

        manage(owner, second, 1, "", false);
        check(MirrorPortals.owned(owner).size() == 3, "Deleting a mirror frees a counter slot");
        MirrorPortals.load(server);
        check(MirrorPortals.owned(owner).stream().map(MirrorPortals.Portal::name).toList().equals(List.of("Base 1", "Base 3", "Base 4"))
            && MirrorPortals.owned(owner).getFirst().teammates(), "Locations, placement order and access settings survive a ledger reload");

        MirrorPortals.reset(owner);
        MirrorPortals.disconnect(owner);
        MirrorPortals.disconnect(guest);
        FruitClaims.releaseOnDeath(owner);
        scoreboard.removePlayerTeam(team);
    }

    private static String place(ServerPlayer painter, ServerLevel level, int x, int y, int z, String name) {
        var sketch = new BrushDrawing("Mirror portal: " + name, BrushRegression.ladder().pixels());
        String result = MirrorPortals.place(painter, level, sketch, new Vec3(x + .5, y, z + .5), 0);
        check(result.startsWith("Placed " + name), "Place " + name + ": " + result);
        return result;
    }

    private static void manage(ServerPlayer player, MirrorPortals.Portal portal, int operation, String value, boolean teammates) {
        player.snapTo(portal.x(), portal.y(), portal.z() - 1.5, 0, 0);
        var hitbox = player.level().getEntitiesOfClass(PaintedCreation.class, player.getBoundingBox().inflate(2.5)).stream()
            .filter(entity -> entity.position().distanceToSqr(portal.position()) < .01)
            .findFirst().orElseThrow();
        check(MirrorPortals.interact(player, hitbox), "Right-click reaches the mirror management action");
        MirrorPortals.action(player, new MirrorPortalNetwork.Action(portal.id().toString(), operation, value, teammates));
    }

    private static void cross(ServerPlayer player, MirrorPortals.Portal portal) {
        player.snapTo(portal.x(), portal.y(), portal.z() - 1, 0, 0);
        MirrorPortals.tickPlayer(player);
        player.snapTo(portal.x(), portal.y(), portal.z() + .40, 0, 0);
        MirrorPortals.tickPlayer(player);
    }

    private static ServerPlayer player(ServerLevel level, String name) {
        return new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), name), ClientInformation.createDefault()) {
            @Override public GameType gameMode() { return GameType.SURVIVAL; }
            @Override public void onUpdateAbilities() {}
            @Override public void sendOverlayMessage(Component message) {}
            @Override public void sendSystemMessage(Component message) {}
            @Override public boolean teleportTo(ServerLevel dest, double x, double y, double z,
                                                Set<Relative> relative, float yaw, float pitch, boolean resetCamera) {
                check(dest == level, "Portal destination stays in the same dimension");
                snapTo(x, y, z, yaw, pitch);
                return true;
            }
        };
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        System.out.println("MIRROR_CHECK " + message);
    }
}
