package com.sibcraft.creeperborn;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class BrushNetwork {
    private BrushNetwork() {}

    public record Save(int revision, int index, BrushDrawing drawing) implements CustomPacketPayload {
        public static final Type<Save> TYPE = typeOf("brush_save");
        static final StreamCodec<RegistryFriendlyByteBuf, Save> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Save::revision, ByteBufCodecs.VAR_INT, Save::index, BrushDrawing.CODEC, Save::drawing, Save::new);
        public Type<Save> type() { return TYPE; }
    }

    public record Equip(int revision, int slot, int drawing) implements CustomPacketPayload {
        public static final Type<Equip> TYPE = typeOf("brush_equip");
        static final StreamCodec<RegistryFriendlyByteBuf, Equip> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Equip::revision, ByteBufCodecs.VAR_INT, Equip::slot, ByteBufCodecs.VAR_INT, Equip::drawing, Equip::new);
        public Type<Equip> type() { return TYPE; }
    }

    public record Delete(int revision, int index) implements CustomPacketPayload {
        public static final Type<Delete> TYPE = typeOf("brush_delete");
        static final StreamCodec<RegistryFriendlyByteBuf, Delete> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Delete::revision, ByteBufCodecs.VAR_INT, Delete::index, Delete::new);
        public Type<Delete> type() { return TYPE; }
    }

    public record View(int screen, int tier, BrushBook book, String notice) implements CustomPacketPayload {
        public static final Type<View> TYPE = typeOf("brush_view");
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, View::screen, ByteBufCodecs.VAR_INT, View::tier,
            BrushBook.CODEC, View::book, ByteBufCodecs.stringUtf8(128), View::notice, View::new);
        public Type<View> type() { return TYPE; }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String path) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("creeperborn", path));
    }

    static void init() {
        PayloadTypeRegistry.serverboundPlay().register(Save.TYPE, Save.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Equip.TYPE, Equip.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Delete.TYPE, Delete.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(View.TYPE, View.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Delete.TYPE, (data, ctx) -> {
            ServerPlayer player = ctx.player();
            if (!BrushPowers.canEdit(player) || !CombatNetwork.allow(player)) return;
            String error = BrushBook.delete(player, data.revision, data.index);
            send(player, 0, error.isEmpty() ? "Painting deleted." : error);
        });
        ServerPlayNetworking.registerGlobalReceiver(Save.TYPE, (data, ctx) -> {
            ServerPlayer player = ctx.player();
            if (!BrushPowers.canEdit(player) || !CombatNetwork.allow(player)) return;
            String error = BrushBook.save(player, data.revision, data.index, data.drawing);
            send(player, 0, error.isEmpty() ? "Painting saved. Hold Z to set its summon key." : error);
        });
        ServerPlayNetworking.registerGlobalReceiver(Equip.TYPE, (data, ctx) -> {
            ServerPlayer player = ctx.player();
            if (!BrushPowers.canEdit(player) || !CombatNetwork.allow(player)) return;
            String error = BrushBook.equip(player, data.revision, data.slot, data.drawing);
            send(player, 0, error.isEmpty() ? "Summon slot updated." : error);
        });
    }

    static void send(Player player, int screen, String notice) {
        if (player instanceof ServerPlayer server && server.connection != null && ServerPlayNetworking.canSend(server, View.TYPE))
            ServerPlayNetworking.send(server, new View(screen, BrushPowers.tier(player), BrushBook.get(player), notice));
    }
}
