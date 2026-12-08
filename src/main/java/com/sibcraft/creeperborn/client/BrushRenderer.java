package com.sibcraft.creeperborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sibcraft.creeperborn.BrushDrawing;
import com.sibcraft.creeperborn.BrushPowers;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public final class BrushRenderer {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("creeperborn", "textures/entity/brush_white.png");
    private static final Map<String, List<Pigment>> MESHES = new LinkedHashMap<>(32, .75f, true);
    private record Pigment(ModelPart model, int color) {}

    public interface State {
        void creeperborn$brushArt(String art);
        String creeperborn$brushArt();
    }

    private BrushRenderer() {}

    public static boolean submit(String descriptor, PoseStack poses, SubmitNodeCollector nodes) {
        if (descriptor == null || !descriptor.startsWith(BrushPowers.ART_PREFIX)) return false;
        List<Pigment> mesh = MESHES.get(descriptor);
        if (mesh == null) {
            mesh = bake(descriptor);
            MESHES.put(descriptor, mesh);
            if (MESHES.size() > 32) MESHES.remove(MESHES.keySet().iterator().next());
        }
        for (Pigment pigment : mesh) nodes.submitModelPart(pigment.model, poses, RenderTypes.entityCutout(TEXTURE),
            0xF000F0, OverlayTexture.NO_OVERLAY, null, pigment.color);
        return true;
    }

    private static List<Pigment> bake(String descriptor) {
        int first = descriptor.indexOf('|', BrushPowers.ART_PREFIX.length());
        int second = descriptor.indexOf('|', first + 1);
        if (first < 0 || second < 0 || descriptor.length() != second + 1 + 768) return List.of();
        byte[] pixels;
        try { pixels = Base64.getUrlDecoder().decode(descriptor.substring(second + 1)); }
        catch (IllegalArgumentException ignored) { return List.of(); }
        String kind = descriptor.substring(BrushPowers.ART_PREFIX.length(), first);
        boolean horizontal = kind.equals("BOARD") || kind.equals("BOOST_BOARD") || kind.equals("FLIGHT");
        BrushDrawing.Bounds b = new BrushDrawing("", pixels).bounds();
        float xSize = 16f / b.width(), ySize = 16f / b.height();
        CubeListBuilder[] colors = new CubeListBuilder[BrushDrawing.COLORS.length];
        for (int y = b.minY(); y <= b.maxY(); y++) {
            for (int x = b.minX(); x <= b.maxX();) {
                int ink = pixels[y * BrushDrawing.SIZE + x];
                int end = x + 1;
                while (end <= b.maxX() && pixels[y * BrushDrawing.SIZE + end] == ink) end++;
                if (ink > 0 && ink < colors.length) {
                    if (colors[ink] == null) colors[ink] = CubeListBuilder.create().texOffs(0, 0);
                    float left = (x - b.minX()) * xSize - 8;
                    float row = (b.maxY() - y) * ySize;
                    if (horizontal) colors[ink].addBox(left, 0, row - 8, (end - x) * xSize, 16, ySize);
                    else colors[ink].addBox(left, row, -8, (end - x) * xSize, ySize, 16);
                }
                x = end;
            }
        }
        var result = new ArrayList<Pigment>();
        for (int ink = 1; ink < colors.length; ink++) if (colors[ink] != null) {
            MeshDefinition definition = new MeshDefinition();
            definition.getRoot().addOrReplaceChild("ink", colors[ink], PartPose.ZERO);
            ModelPart baked = LayerDefinition.create(definition, 64, 64).bakeRoot();
            result.add(new Pigment(baked, 0xFF000000 | BrushDrawing.COLORS[ink]));
        }
        return List.copyOf(result);
    }
}
