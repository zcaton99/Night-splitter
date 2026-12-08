package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.Punches;
import com.sibcraft.creeperborn.client.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.BlockDisplayEntityRenderState;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DisplayRenderer.BlockDisplayRenderer.class)
public abstract class PunchDisplayRendererMixin {
    @Inject(method="extractRenderState(Lnet/minecraft/world/entity/Display$BlockDisplay;Lnet/minecraft/client/renderer/entity/state/BlockDisplayEntityRenderState;F)V",at=@At("TAIL"))
    private void creeperborn$extractSkin(Display.BlockDisplay display,BlockDisplayEntityRenderState state,float partial,CallbackInfo ci){
        String artName = display.getCustomName() == null ? "" : display.getCustomName().getString();
        BrushRenderer.followOwner(artName, state, partial);
        ((BrushRenderer.State)state).creeperborn$brushArt(artName.startsWith(com.sibcraft.creeperborn.BrushPowers.ART_PREFIX) ? artName : null);
        ((BoltVisualState)state).creeperborn$gasKind(GasRenderer.kind(display.getCustomName()==null?"":display.getCustomName().getString()));
        ((BoltVisualState)state).creeperborn$time(TimeRenderer.extract(display));ZoanRenderer.followClaw(display,state,partial);RasenganRenderer.follow(display,state,partial);
        var luffyClient=Minecraft.getInstance();String luffyName=display.getCustomName()==null?"":display.getCustomName().getString();boolean rearWindup=LuffyRenderer.hideWindup(luffyName,luffyClient.player==null?null:luffyClient.player.getUUID(),luffyClient.options.getCameraType().isFirstPerson());((BoltVisualState)state).creeperborn$celestialKind(rearWindup?-1:CelestialRenderer.kind(luffyName));
        String natureName=display.getCustomName()==null?"":display.getCustomName().getString();((BoltVisualState)state).creeperborn$natureKind(NatureRenderer.kind(natureName));((BoltVisualState)state).creeperborn$naturePalette(NatureRenderer.palette(natureName));
        NatureRenderer.followOwner(display,state,partial);
        int azure=AzureRenderer.kind(display.getCustomName()==null?"":display.getCustomName().getString());var cameraClient=Minecraft.getInstance();if((azure==2||azure==7||azure==14||azure==15)&&cameraClient.player!=null&&(AzureVisuals.flags(cameraClient.player.getId())&3)==2&&display.getCustomName()!=null&&display.getCustomName().getString().endsWith("|"+cameraClient.player.getUUID())&&AzureVisuals.cameraPosition()!=null&&display.position().distanceToSqr(AzureVisuals.cameraPosition())<64)azure=17;((BoltVisualState)state).creeperborn$azureKind(azure);
        String climateName = display.getCustomName() == null ? "" : display.getCustomName().getString();
        int climate = ClimateRenderer.kind(climateName);
        ((BoltVisualState)state).creeperborn$climateKind(climate);
        if (climate == 5 || climate == 10) ((BoltVisualState)state).creeperborn$field(TerrainFieldRenderer.field(climateName));
        ClimateRenderer.followOwner(display,state,partial);
        String waterName=display.getCustomName()==null?"":display.getCustomName().getString();((BoltVisualState)state).creeperborn$waterKind(WaterRenderer.kind(waterName));((BoltVisualState)state).creeperborn$waterLength(WaterRenderer.length(waterName));WaterRenderer.followOwner(display,state,partial);
        ((BoltVisualState)state).creeperborn$fireKind(FireRenderer.kind(waterName));((BoltVisualState)state).creeperborn$fireballLength(FireRenderer.length(waterName));
        ((BoltVisualState)state).creeperborn$pairKind(PairRenderer.kind(display.getCustomName()==null?"":display.getCustomName().getString()));
        ((BoltVisualState)state).creeperborn$tremorKind(TremorRenderer.kind(display.getCustomName()==null?"":display.getCustomName().getString()));
        ((BoltVisualState)state).creeperborn$pawKind(PawRenderer.kind(display.getCustomName()==null?"":display.getCustomName().getString()));
        ((BoltVisualState)state).creeperborn$stringKind(StringRenderer.kind(display.getCustomName()==null?"":display.getCustomName().getString()));
        String gravityName=display.getCustomName()==null?"":display.getCustomName().getString();
        ((BoltVisualState)state).creeperborn$gravity(gravityName.equals("cb_gravity_meteor")?1:gravityName.equals("cb_gravity_rock")?2:0);
        ((BoltVisualState)state).creeperborn$opRoom(display.getCustomName()!=null&&display.getCustomName().getString().equals("cb_op_room"));
        ((BoltVisualState)state).creeperborn$darkGround(display.getCustomName()!=null&&display.getCustomName().getString().startsWith("cb_dark_ground|")?display.getCustomName().getString():"");
        ((BoltVisualState)state).creeperborn$darkVoid(display.getCustomName()!=null&&display.getCustomName().getString().equals("cb_dark_void"));
        PunchVisualState visual=(PunchVisualState)state;visual.creeperborn$punch(null);
        ((BoltVisualState)state).creeperborn$bolt(display.getCustomName()==null?-1:com.sibcraft.creeperborn.LightningBolts.variant(display.getCustomName().getString()));
        ((BoltVisualState)state).creeperborn$boltLength(display.getCustomName()==null?1:com.sibcraft.creeperborn.LightningBolts.length(display.getCustomName().getString()));
        var tag=display.getCustomName()==null?null:Punches.visual(display.getCustomName().getString());
        if(tag==null)return;
        var client=Minecraft.getInstance();
        var owner=client.level==null?null:client.level.getPlayerByUUID(tag.owner());
        PunchRenderer.SkinData data=new PunchRenderer.SkinData(null,tag.left(),tag.fist(),false,false);
        if(owner instanceof AbstractClientPlayer player){
            var skin=player.getSkin();
            data=new PunchRenderer.SkinData(skin.body().texturePath(),tag.left(),tag.fist(),skin.model().getSerializedName().equals("slim"),
                player.isModelPartShown(tag.left()?PlayerModelPart.LEFT_SLEEVE:PlayerModelPart.RIGHT_SLEEVE));
        }
        visual.creeperborn$punch(data);
    }
    @Inject(method="submitInner(Lnet/minecraft/client/renderer/entity/state/BlockDisplayEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IF)V",at=@At("HEAD"),cancellable=true)
    private void creeperborn$submitArm(BlockDisplayEntityRenderState state,PoseStack poses,SubmitNodeCollector collector,int light,float partial,CallbackInfo ci){
        if (BrushRenderer.submit(((BrushRenderer.State)state).creeperborn$brushArt(), poses, collector)) { ci.cancel(); return; }
        int gas=((BoltVisualState)state).creeperborn$gasKind();if(gas>0){GasRenderer.submit(gas,state.ageInTicks,poses,collector);ci.cancel();return;}
        var time=((BoltVisualState)state).creeperborn$time();if(time!=null){TimeRenderer.submit(time,state.ageInTicks,poses,collector);ci.cancel();return;}
        int celestial=((BoltVisualState)state).creeperborn$celestialKind();if(celestial<0){ci.cancel();return;}if(celestial>0){CelestialRenderer.submit(celestial,state.ageInTicks,poses,collector);ci.cancel();return;}
        int natureKind=((BoltVisualState)state).creeperborn$natureKind();if(natureKind>0){NatureRenderer.submit(natureKind,((BoltVisualState)state).creeperborn$naturePalette(),state.ageInTicks,poses,collector);ci.cancel();return;}
        int fireKind=((BoltVisualState)state).creeperborn$fireKind();if(fireKind>0){if(fireKind==1)FireRenderer.submit(((BoltVisualState)state).creeperborn$fireballLength(),state.ageInTicks,poses,collector);else FireRenderer.submitRing(((BoltVisualState)state).creeperborn$fireballLength(),state.ageInTicks,poses,collector);ci.cancel();return;}
        int waterKind=((BoltVisualState)state).creeperborn$waterKind();if(waterKind>0){WaterRenderer.submit(waterKind,((BoltVisualState)state).creeperborn$waterLength(),state.ageInTicks,poses,collector);ci.cancel();return;}
        int azureKind=((BoltVisualState)state).creeperborn$azureKind();if(azureKind>0){AzureRenderer.submit(azureKind,poses,collector,state.ageInTicks);ci.cancel();return;}
        int climateKind = ((BoltVisualState)state).creeperborn$climateKind();
        if (climateKind > 0) {
            if (climateKind == 5 || climateKind == 10) {
                TerrainFieldRenderer.submit(climateKind, ((BoltVisualState)state).creeperborn$field(),
                    new net.minecraft.world.phys.Vec3(state.x, state.y, state.z), poses, collector);
            } else {
                ClimateRenderer.submit(climateKind, poses, collector, state.ageInTicks);
            }
            ci.cancel();
            return;
        }
        int pairKind=((BoltVisualState)state).creeperborn$pairKind();if(pairKind>0){PairRenderer.submit(pairKind,poses,collector,state.ageInTicks);ci.cancel();return;}
        int tremorKind=((BoltVisualState)state).creeperborn$tremorKind();if(tremorKind>0){TremorRenderer.submit(tremorKind,poses,collector,state.ageInTicks);ci.cancel();return;}
        int pawKind=((BoltVisualState)state).creeperborn$pawKind();if(pawKind>0){PawRenderer.submit(pawKind,poses,collector,state.ageInTicks);ci.cancel();return;}
        int stringKind=((BoltVisualState)state).creeperborn$stringKind();if(stringKind>0){StringRenderer.submit(stringKind,poses,collector,state.ageInTicks);ci.cancel();return;}
        int gravity=((BoltVisualState)state).creeperborn$gravity();if(gravity>0){GravityRenderer.submit(gravity,poses,collector,state.ageInTicks);ci.cancel();return;}
        if(((BoltVisualState)state).creeperborn$opRoom()){RoomRenderer.submit(poses,collector);ci.cancel();return;}
        if(!((BoltVisualState)state).creeperborn$darkGround().isEmpty()){DarkGroundRenderer.submit(((BoltVisualState)state).creeperborn$darkGround(),poses,collector);ci.cancel();return;}
        if(((BoltVisualState)state).creeperborn$darkVoid()){VoidRenderer.submit(poses,collector,state.ageInTicks);ci.cancel();return;}
        int bolt=((BoltVisualState)state).creeperborn$bolt();
        if(bolt>=0){BoltRenderer.submit(bolt,((BoltVisualState)state).creeperborn$boltLength(),poses,collector);ci.cancel();return;}
        var data=((PunchVisualState)state).creeperborn$punch();
        if(data!=null){PunchRenderer.submit(data,poses,collector,light);ci.cancel();}
    }
}
