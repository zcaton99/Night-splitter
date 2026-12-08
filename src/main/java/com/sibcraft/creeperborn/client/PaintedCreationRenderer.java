package com.sibcraft.creeperborn.client;

import com.sibcraft.creeperborn.PaintedCreation;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** BrushPowers sends the artwork through the paired block display. */
final class PaintedCreationRenderer extends EntityRenderer<PaintedCreation, EntityRenderState> {
    PaintedCreationRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public EntityRenderState createRenderState() {
        return new EntityRenderState();
    }
}
