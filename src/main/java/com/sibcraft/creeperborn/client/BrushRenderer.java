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
        if (descriptor.endsWith("|skin")) return true;
        var data = attachment(descriptor);
        var client = Minecraft.getInstance();
        if (data != null && data.kind.headwear() && client.player != null
                && data.owner.equals(client.player.getUUID()) && client.options.getCameraType().isFirstPerson()) return true;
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

    enum Weapon { SWORD, SEMI_AUTO, AUTO }

    private record Attachment(BrushDrawing.Kind kind, UUID owner, boolean automatic, int foot, boolean muzzleLeft) {}

    private static Attachment attachment(String descriptor) {
        if (descriptor == null || !descriptor.startsWith(BrushPowers.ART_PREFIX)) return null;
        String[] parts = descriptor.split("\\|", 6);
        if (parts.length < 5) return null;
        try {
            var kind = BrushDrawing.Kind.valueOf(parts[1]);
            if (!BrushPowers.followsOwner(kind)) return null;
            String option = parts.length == 6 ? parts[5] : "";
            return new Attachment(kind, UUID.fromString(parts[4]), option.startsWith("auto"),
                option.equals("left") ? -1 : option.equals("right") ? 1 : 0, option.endsWith("-left"));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    static Weapon heldWeapon(Minecraft client) {
        if (client.player == null || client.level == null || !client.player.getMainHandItem().isEmpty()) return null;
        for (var entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof Display.BlockDisplay) || entity.getCustomName() == null) continue;
            var data = attachment(entity.getCustomName().getString());
            if (data == null || !data.kind.held() || !data.owner.equals(client.player.getUUID())) continue;
            return data.kind.melee() ? Weapon.SWORD : data.automatic ? Weapon.AUTO : Weapon.SEMI_AUTO;
        }
        return null;
    }

    public static void followOwner(String descriptor, BlockDisplayEntityRenderState state, float partial) {
        var data = attachment(descriptor);
        var client = Minecraft.getInstance();
        if (data == null || client.level == null || state.renderState == null) return;
        var player = client.level.getPlayerByUUID(data.owner);
        if (player == null) return;
        if (data.kind.waterRide() && !(player.getVehicle() instanceof AbstractBoat)) return;
        var at = data.kind.footwear() ? BrushPowers.footPosition(player, partial, data.foot)
            : BrushPowers.attachedPosition(data.kind, player, partial);
        state.x = at.x;
        state.y = at.y;
        state.z = at.z;
        float yaw = data.kind.waterRide() ? player.getVehicle().getViewYRot(partial) : player.getViewYRot(partial);
        float pitch = data.kind.held() || data.kind.headwear() || data.kind.shield() ? player.getViewXRot(partial) : 0;
        if (data.kind.footwear()) {
            yaw = player.getPreciseBodyRotation(partial);
            pitch = BrushPowers.footPitch(player, partial, data.foot);
        }
        float scale = 1;
        if (data.kind.ranged() && player == client.player && client.options.getCameraType().isFirstPerson()) {
            scale = .80f;
            state.y -= .02;
        }
        if (data.kind.melee()) {
            float progress = player.getSwingAnimation(partial);
            float swing = (float)Math.sin(Math.sqrt(Math.clamp(progress, 0, 1)) * Math.PI);
            int side = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT ? -1 : 1;
            if (data.kind == BrushDrawing.Kind.SPEAR) {
                var thrust = player.getViewVector(partial).scale(.7 * swing);
                state.x += thrust.x;
                state.y += thrust.y;
                state.z += thrust.z;
                pitch += 65 * swing;
            } else {
                yaw -= side * 68 * swing;
                pitch += 56 * swing;
            }
        }
        var transform = BrushPowers.artTransform(data.kind, yaw, pitch, 0, data.muzzleLeft, scale);
        var original = state.renderState;
        state.renderState = new Display.RenderState(Display.GenericInterpolator.constant(transform),
            original.billboardConstraints(), original.brightnessOverride(), original.shadowRadius(),
            original.shadowStrength(), original.glowColorOverride());
    }

    private record PixelScale(float x, float y) {}

    private static PixelScale pixelScale(BrushDrawing.Kind kind, BrushDrawing.Bounds bounds) {
        return switch (kind) {
            case FIGHTER, SCULPTURE, DISGUISE, BLASTER, GUN, ASSAULT, SNIPER, LAUNCHER, SWORD, KNIFE, SPEAR, FLIGHT, JETPACK, HAT, FLYING_HAT, MASK, SCUBA -> {
                float uniform = 16f / Math.max(bounds.width(), bounds.height());
                yield new PixelScale(uniform, uniform);
            }
            default -> new PixelScale(16f / bounds.width(), 16f / bounds.height());
        };
    }

    public static void validateProportions() {
        var strip = new BrushDrawing.Bounds(3, 10, 15, 11);
        PixelScale scale = pixelScale(BrushDrawing.Kind.FIGHTER, strip);
        if (scale.x != scale.y || strip.height() * scale.y > 3) {
            throw new AssertionError("Two-row snake sketch was stretched vertically");
        }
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

        BrushDrawing.Bounds b = new BrushDrawing("", pixels).bounds();
        BrushDrawing.Kind drawingKind;
        try { drawingKind = BrushDrawing.Kind.valueOf(kind); }
        catch (IllegalArgumentException ignored) { return List.of(); }
        boolean horizontal = drawingKind.horizontal();
        var scale = pixelScale(drawingKind, b);
        float xSize = scale.x, ySize = scale.y;
        float centerX = b.width() * xSize / 2, centerY = b.height() * ySize / 2;
        CubeListBuilder[] colors = new CubeListBuilder[BrushDrawing.COLORS.length];
        for (int y = b.minY(); y <= b.maxY(); y++) {
            for (int x = b.minX(); x <= b.maxX();) {
                int ink = pixels[y * BrushDrawing.SIZE + x];
                int end = x + 1;
                while (end <= b.maxX() && pixels[y * BrushDrawing.SIZE + end] == ink) end++;
                if (ink > 0 && ink < colors.length) {
                    if (colors[ink] == null) colors[ink] = CubeListBuilder.create().texOffs(0, 0);
                    float left = (x - b.minX()) * xSize - centerX;
                    float row = (b.maxY() - y) * ySize;
                    if (drawingKind.footwear()) {
                        float height = row < centerY ? 16 : 9;
                        colors[ink].addBox(left, 0, row - centerY, (end - x) * xSize, height, ySize);
                    } else if (horizontal) colors[ink].addBox(left, 0, row - centerY, (end - x) * xSize, 16, ySize);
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
