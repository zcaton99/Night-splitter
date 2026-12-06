package com.sibcraft.creeperborn.mixin;
import com.sibcraft.creeperborn.client.PhoenixVisuals;
import com.sibcraft.creeperborn.client.LightningVisuals;
import com.sibcraft.creeperborn.client.DarkVisuals;
import com.sibcraft.creeperborn.client.ShadowRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class PhoenixHandsMixin{
    @Inject(method="submitHandsWithItems",at=@At("HEAD"),cancellable=true)
    private void creeperborn$birdHands(float partial,PoseStack poses,SubmitNodeCollector nodes,PlayerRenderState player,FirstPersonHandsAndItemsRenderState hands,CallbackInfo ci){
        var local = net.minecraft.client.Minecraft.getInstance().player;
        if (local != null && com.sibcraft.creeperborn.WildPowers.form(local) != null) { ci.cancel(); return; }
        if(player.avatarRenderState!=null&&com.sibcraft.creeperborn.client.ZoanRenderer.full(com.sibcraft.creeperborn.client.ZoanVisuals.flags(player.avatarRenderState.id))){ci.cancel();return;}
        if(player.avatarRenderState!=null&&(com.sibcraft.creeperborn.client.NatureVisuals.flags(player.avatarRenderState.id)&20)!=0){ci.cancel();return;}
        if(player.avatarRenderState!=null){int celestial=com.sibcraft.creeperborn.client.CelestialVisuals.flags(player.avatarRenderState.id);if((celestial&8192)!=0){com.sibcraft.creeperborn.client.SolarRenderer.hands(poses,nodes,celestial,net.minecraft.client.Minecraft.getInstance().player==null?0:net.minecraft.client.Minecraft.getInstance().player.tickCount+partial);ci.cancel();return;}if(((celestial&7)==5||(celestial&7)==6||(celestial&9)==9)&&!(net.minecraft.client.Minecraft.getInstance().player!=null&&com.sibcraft.creeperborn.CelestialPowers.lightSword(net.minecraft.client.Minecraft.getInstance().player.getMainHandItem()))){ci.cancel();return;}}
        if(player.avatarRenderState!=null){int azure=com.sibcraft.creeperborn.client.AzureVisuals.flags(player.avatarRenderState.id);if((azure&3)==2){ci.cancel();return;}}
        if(player.avatarRenderState!=null&&(DarkVisuals.flags(player.avatarRenderState.id)&3)!=0){if((DarkVisuals.flags(player.avatarRenderState.id)&2)==0)ShadowRenderer.submitHand(poses,nodes);ci.cancel();return;}
        if(player.avatarRenderState!=null&&((PhoenixVisuals.flags(player.avatarRenderState.id)&2)!=0||(LightningVisuals.flags(player.avatarRenderState.id)&1)!=0))ci.cancel();
    }
}
