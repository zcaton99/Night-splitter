package com.sibcraft.creeperborn;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import java.util.List;

public final class MirrorPortalNetwork {
    private MirrorPortalNetwork() {}

    public record Choice(String id, String name, String coordinates) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Choice> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(36), Choice::id, ByteBufCodecs.stringUtf8(40), Choice::name,
            ByteBufCodecs.stringUtf8(48), Choice::coordinates, Choice::new);
    }

    public record Menu(boolean edit, String source, String name, boolean teammates, int count, int limit,
                       List<Choice> choices) implements CustomPacketPayload {
        public static final Type<Menu> TYPE = new Type<>(Identifier.fromNamespaceAndPath("creeperborn", "mirror_menu"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Menu> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, Menu::edit, ByteBufCodecs.stringUtf8(36), Menu::source,
            ByteBufCodecs.stringUtf8(40), Menu::name, ByteBufCodecs.BOOL, Menu::teammates,
            ByteBufCodecs.VAR_INT, Menu::count, ByteBufCodecs.VAR_INT, Menu::limit,
            Choice.CODEC.apply(ByteBufCodecs.list(8)), Menu::choices, Menu::new);
        public Type<Menu> type() { return TYPE; }
    }

    public record Action(String source, int operation, String value, boolean teammates) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(Identifier.fromNamespaceAndPath("creeperborn", "mirror_action"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(36), Action::source, ByteBufCodecs.VAR_INT, Action::operation,
            ByteBufCodecs.stringUtf8(40), Action::value, ByteBufCodecs.BOOL, Action::teammates, Action::new);
        public Type<Action> type() { return TYPE; }
    }

    static void init() {
        PayloadTypeRegistry.clientboundPlay().register(Menu.TYPE, Menu.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Action.TYPE, Action.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Action.TYPE, (payload, context) -> {
            if (CombatNetwork.allow(context.player())) MirrorPortals.action(context.player(), payload);
        });
    }

    static void open(ServerPlayer player, Menu menu) {
        if (player.connection != null && ServerPlayNetworking.canSend(player, Menu.TYPE))
            ServerPlayNetworking.send(player, menu);
        else Creeperborn.say(player, "Install the matching Creeperborn client to open the mirror menu.");
    }
}
