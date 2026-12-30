package com.sibcraft.creeperborn.client;
import com.sibcraft.creeperborn.LightningBolts;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Quaternionf;

/** A branching white core with a blue corona; segment thickness stays constant at every range. */
public final class BoltRenderer{
    private static final Identifier WHITE=Identifier.withDefaultNamespace("textures/block/white_concrete.png");
    private static final Identifier BLUE=Identifier.withDefaultNamespace("textures/block/light_blue_concrete.png");
    private static final ModelPart UNIT=unit();
    private static ModelPart unit(){
        MeshDefinition mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("segment",CubeListBuilder.create().texOffs(0,0).addBox(-8,0,-8,16,16,16),PartPose.ZERO);
        return LayerDefinition.create(mesh,16,16).bakeRoot();
    }
    private static void layer(PoseStack poses,SubmitNodeCollector nodes,Identifier texture,float width,float length){
        poses.pushPose();poses.scale(width,length,width);
        nodes.submitModelPart(UNIT,poses,RenderTypes.eyes(texture),0xF000F0,OverlayTexture.NO_OVERLAY,null);
        poses.popPose();
    }
    private static void segment(PoseStack poses,SubmitNodeCollector nodes,float x,float y,float z,float tx,float ty,float tz,float width){
        float dx=tx-x,dy=ty-y,dz=tz-z,length=(float)Math.sqrt(dx*dx+dy*dy+dz*dz);
        if(length<.001f)return;
        poses.pushPose();poses.translate(x,y,z);
        poses.rotate(new Quaternionf().rotationTo(0,1,0,dx/length,dy/length,dz/length));
        layer(poses,nodes,BLUE,width*2.8f,length);layer(poses,nodes,WHITE,width,length);
        poses.popPose();
    }
    public static void submit(int variant,float length,PoseStack poses,SubmitNodeCollector nodes){
        if(!Float.isFinite(length)||length<.01f||length>128)return;
        boolean wake = variant >= LightningBolts.WAKE_VARIANT;
        int phase = wake ? variant - LightningBolts.WAKE_VARIANT : variant;
        int segments = wake ? Math.clamp((int)Math.ceil(length * 4), 3, 12) : 12;
        float amplitude = wake ? Math.min(.24f, length * .18f) : .24f;
        float width = wake ? .047f - phase * .011f : .035f;
        float branchReach = wake ? Math.min(.7f, length * .32f) : .7f;
        poses.pushPose();poses.scale(1,1/length,1);
        float px=0,py=0,pz=0;
        for (int i = 1; i <= segments; i++) {
            float x = i == segments ? 0 : (float)Math.sin(i * 2.1 + phase * 2) * amplitude;
            float y = i * length / segments;
            float z = i == segments ? 0 : (float)Math.cos(i * 1.8 + phase) * amplitude * (.14f / .24f);
            segment(poses, nodes, px, py, pz, x, y, z, width);
            if (i == segments / 3 || i == segments * 2 / 3) {
                float side = i == segments / 3 ? -branchReach : branchReach;
                segment(poses, nodes, x, y, z, x + side, y + Math.min(1.5f, length * .08f),
                    z + branchReach * (.3f / .7f), width * (.022f / .035f));
            }
            px=x;py=y;pz=z;
        }
        poses.popPose();
    }
    public static void validate(){UNIT.getChild("segment");}
}
