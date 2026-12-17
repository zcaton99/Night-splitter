package com.sibcraft.creeperborn;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Starts the Stone Guard pose on the caster and clients tracking them. */
public record EarthLiftPayload(int entityId, boolean crushing) implements CustomPacketPayload {
    public static final Type<EarthLiftPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("creeperborn", "earth_lift"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EarthLiftPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, EarthLiftPayload::entityId, ByteBufCodecs.BOOL, EarthLiftPayload::crushing, EarthLiftPayload::new);

    @Override
    public Type<EarthLiftPayload> type() { return TYPE; }

    static void playWall(Player caster) {
        play(caster, false);
    }

    static void playCrush(Player caster) {
        play(caster, true);
    }

    private static void play(Player caster, boolean crushing) {
        if (!(caster instanceof ServerPlayer player) || player.connection == null) return;
        var packet = new EarthLiftPayload(player.getId(), crushing);
        send(player, packet);
        for (ServerPlayer viewer : PlayerLookup.tracking(player)) {
            if (viewer != player) send(viewer, packet);
        }
    }

    private static void send(ServerPlayer player, EarthLiftPayload packet) {
        if (ServerPlayNetworking.canSend(player, TYPE)) ServerPlayNetworking.send(player, packet);
    }
}
