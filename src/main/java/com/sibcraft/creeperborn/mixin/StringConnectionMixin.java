package com.sibcraft.creeperborn.mixin;
import com.sibcraft.creeperborn.StringFruit;
import com.sibcraft.creeperborn.Shackles;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class StringConnectionMixin {
    @Shadow public ServerPlayer player;
    @Inject(method="handleMovePlayer",at=@At("HEAD"),cancellable=true)
    private void creeperborn$stringControlMovement(ServerboundMovePlayerPacket packet,CallbackInfo ci){if(!player.level().getServer().isSameThread())return;
        if (Shackles.bound(player) || com.sibcraft.creeperborn.BrushSigils.rooted(player) || com.sibcraft.creeperborn.HarmonyMoves.rooted(player)) {
            Vec3 position = player.position();
            double x = packet.getX(position.x);
            double y = packet.getY(position.y);
            double z = packet.getZ(position.z);
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) { ci.cancel(); return; }
            if (position.distanceToSqr(x, y, z) > 1.0e-8) {
                float yaw = packet.getYRot(player.getYRot());
                float pitch = packet.getXRot(player.getXRot());
                player.connection.teleport(position.x, position.y, position.z,
                    Float.isFinite(yaw) ? yaw : player.getYRot(), Float.isFinite(pitch) ? pitch : player.getXRot());
                ci.cancel();
                return;
            }
        }
        if(com.sibcraft.creeperborn.CelestialPowers.connectionMove(player,packet)){ci.cancel();return;}if(com.sibcraft.creeperborn.NaturePowers.connectionMove(player,packet)){ci.cancel();return;}if(com.sibcraft.creeperborn.ClimatePowers.connectionMove(player,packet)){ci.cancel();return;}if(com.sibcraft.creeperborn.Azure.locked(player)){com.sibcraft.creeperborn.Azure.connectionMove(player,packet);ci.cancel();return;}if(com.sibcraft.creeperborn.CelestialPowers.rooted(player)||com.sibcraft.creeperborn.NaturePowers.rooted(player)||StringFruit.locked(player)||com.sibcraft.creeperborn.Paw.airborne(player)||com.sibcraft.creeperborn.Tremor.airborne(player)||com.sibcraft.creeperborn.PairPowers.rooted(player)||com.sibcraft.creeperborn.ClimatePowers.locked(player))ci.cancel();}
    @Inject(method="handleInteract",at=@At("HEAD"),cancellable=true)
    private void creeperborn$azureBasic(CallbackInfo ci){if(!player.level().getServer().isSameThread())return;if(com.sibcraft.creeperborn.WildPowers.selected(player)&&com.sibcraft.creeperborn.WildPowers.form(player)!=null||com.sibcraft.creeperborn.CelestialPowers.customMelee(player)||com.sibcraft.creeperborn.CelestialPowers.rooted(player)||com.sibcraft.creeperborn.NaturePowers.rooted(player)||com.sibcraft.creeperborn.NaturePowers.phased(player)||com.sibcraft.creeperborn.Azure.selected(player)||StringFruit.locked(player)||com.sibcraft.creeperborn.PairPowers.rooted(player)||com.sibcraft.creeperborn.ClimatePowers.rooted(player))ci.cancel();}
    @Inject(method={"handlePlayerAction","handleUseItem","handleUseItemOn","handleContainerClick","handleSetCreativeModeSlot"},at=@At("HEAD"),cancellable=true)
    private void creeperborn$stringNoBodyInteraction(CallbackInfo ci){if(!player.level().getServer().isSameThread())return;if(com.sibcraft.creeperborn.CelestialPowers.rooted(player)||com.sibcraft.creeperborn.NaturePowers.rooted(player)||com.sibcraft.creeperborn.NaturePowers.phased(player)||StringFruit.locked(player)||com.sibcraft.creeperborn.PairPowers.rooted(player)||com.sibcraft.creeperborn.ClimatePowers.rooted(player))ci.cancel();}
}
