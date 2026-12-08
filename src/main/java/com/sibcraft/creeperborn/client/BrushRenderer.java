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
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.BlockDisplayEntityRenderState;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import java.util.UUID;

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

    private record Attachment(BrushDrawing.Kind kind, UUID owner) {}

    private static Attachment attachment(String descriptor) {
        if (descriptor == null || !descriptor.startsWith(BrushPowers.ART_PREFIX)) return null;
        String[] parts = descriptor.split("\\|", 5);
        if (parts.length != 5) return null;
        try {
            var kind = BrushDrawing.Kind.valueOf(parts[1]);
            return BrushPowers.followsOwner(kind) ? new Attachment(kind, UUID.fromString(parts[4])) : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    static boolean holdingWeapon(Minecraft client) {
        if (client.player == null || client.level == null || !client.player.getMainHandItem().isEmpty()) return false;
        for (var entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof Display.BlockDisplay) || entity.getCustomName() == null) continue;
            var data = attachment(entity.getCustomName().getString());
            if (data != null && data.kind.held() && data.owner.equals(client.player.getUUID())) return true;
        }
        return false;
    }

    public static void followOwner(String descriptor, BlockDisplayEntityRenderState state, float partial) {
        var data = attachment(descriptor);
        var client = Minecraft.getInstance();
        if (data == null || client.level == null || state.renderState == null) return;
        var player = client.level.getPlayerByUUID(data.owner);
        if (player == null) return;
        if (data.kind.waterRide() && !(player.getVehicle() instanceof AbstractBoat)) return;
        var at = BrushPowers.attachedPosition(data.kind, player, partial);
        state.x = at.x;
        state.y = at.y;
        state.z = at.z;
        float yaw = data.kind.waterRide() ? player.getVehicle().getViewYRot(partial) : player.getViewYRot(partial);
        float pitch = data.kind.held() || data.kind == BrushDrawing.Kind.SHIELD ? player.getViewXRot(partial) : 0;
        var transform = BrushPowers.artTransform(data.kind, yaw, pitch, 0);
        var original = state.renderState;
        state.renderState = new Display.RenderState(Display.GenericInterpolator.constant(transform),
            original.billboardConstraints(), original.brightnessOverride(), original.shadowRadius(),
            original.shadowStrength(), original.glowColorOverride());
    }

    private static List<Pigment> bake(String descriptor) {
        int first = descriptor.indexOf('|', BrushPowers.ART_PREFIX.length());
        int second = descriptor.indexOf('|', first + 1);
        int endOfArt = second + 1 + 768;
        if (first < 0 || second < 0 || descriptor.length() < endOfArt) return List.of();
        byte[] pixels;
        try { pixels = Base64.getUrlDecoder().decode(descriptor.substring(second + 1, endOfArt)); }
        catch (IllegalArgumentException ignored) { return List.of(); }
        String kind = descriptor.substring(BrushPowers.ART_PREFIX.length(), first);
        boolean horizontal = kind.equals("BOARD") || kind.equals("BOOST_BOARD") || kind.equals("FLIGHT") || kind.equals("TRAMPOLINE");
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
