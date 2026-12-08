package com.sibcraft.creeperborn.mixin;

import com.sibcraft.creeperborn.client.RoomSplitRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityRenderState.class)
public abstract class RoomSplitRenderStateMixin implements RoomSplitRenderState {
    @Unique private float creeperborn$offset = Float.NaN;
    @Unique private float creeperborn$plane = Float.NaN;
    public float creeperborn$cutOffset() { return creeperborn$offset; }
    public void creeperborn$cutOffset(float offset) { creeperborn$offset = offset; }
    public float creeperborn$cutPlane() { return creeperborn$plane; }
    public void creeperborn$cutPlane(float plane) { creeperborn$plane = plane; }
}
