package com.sibcraft.creeperborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sibcraft.creeperborn.BrushDrawing;
import com.sibcraft.creeperborn.BrushFootwearData;
import com.sibcraft.creeperborn.BrushPowers;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.player.Player;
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
        if (data != null && data.kind.footwear() && (client.player == null
                || !data.owner.equals(client.player.getUUID()) || !client.options.getCameraType().isFirstPerson())) return true;
        submitPainting(descriptor, poses, nodes);
        return true;
    }

    private static void submitPainting(String descriptor, PoseStack poses, SubmitNodeCollector nodes) {
        List<Pigment> mesh = MESHES.get(descriptor);
        if (mesh == null) {
            mesh = bake(descriptor);
            MESHES.put(descriptor, mesh);
            if (MESHES.size() > 32) MESHES.remove(MESHES.keySet().iterator().next());
        }
        for (Pigment pigment : mesh) nodes.submitModelPart(pigment.model, poses, RenderTypes.entityCutout(TEXTURE),
            0xF000F0, OverlayTexture.NO_OVERLAY, null, pigment.color);
    }

    public static void submitShoes(AvatarRenderState avatar, PlayerModel model, PoseStack poses, SubmitNodeCollector nodes) {
        var client = Minecraft.getInstance();
        if (avatar.isInvisibleToPlayer || avatar.isSpectator || client.level == null
                || !(client.level.getEntity(avatar.id) instanceof Player player)) return;
        if (player == client.player && client.options.getCameraType().isFirstPerson()) return;
        var shoes = (BrushFootwearData)player;
        submitShoe(shoes.creeperborn$leftShoe(), model.leftLeg, poses, nodes);
        submitShoe(shoes.creeperborn$rightShoe(), model.rightLeg, poses, nodes);
    }

    public static void submitShoe(String descriptor, ModelPart leg, PoseStack poses, SubmitNodeCollector nodes) {
        if (descriptor.isEmpty()) return;
        poses.pushPose();
        leg.translateAndRotate(poses);
        poses.translate(0, 12 / 16.0, 0);
        poses.scale(.33f, -.34f, -.45f);
        submitPainting(descriptor, poses, nodes);
        poses.popPose();
    }

    enum Weapon { SWORD, SEMI_AUTO, AUTO }

    private record Attachment(BrushDrawing.Kind kind, UUID owner, boolean automatic, int foot, boolean muzzleLeft, int scopeLength) {}

    private static Attachment attachment(String descriptor) {
        if (descriptor == null || !descriptor.startsWith(BrushPowers.ART_PREFIX)) return null;
        String[] parts = descriptor.split("\\|", 7);
        if (parts.length < 5) return null;
        try {
            var kind = BrushDrawing.Kind.valueOf(parts[1]);
            if (!BrushPowers.followsOwner(kind)) return null;
            String option = parts.length >= 6 ? parts[5] : "";
            int scope = parts.length == 7 ? Math.clamp(Integer.parseInt(parts[6]), 0, 9) : 0;
            return new Attachment(kind, UUID.fromString(parts[4]), option.startsWith("auto"),
                option.equals("left") ? -1 : option.equals("right") ? 1 : 0, option.endsWith("-left"), scope);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    static Weapon heldWeapon(Minecraft client) {
        var data = heldAttachment(client);
        if (data == null) return null;
        return data.kind.melee() ? Weapon.SWORD : data.automatic ? Weapon.AUTO : Weapon.SEMI_AUTO;
    }

    static int heldScope(Minecraft client) {
        var data = heldAttachment(client);
        return data == null ? 0 : data.scopeLength;
    }

    private static Attachment heldAttachment(Minecraft client) {
        if (client.player == null || client.level == null || !client.player.getMainHandItem().isEmpty()) return null;
        for (var entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof Display.BlockDisplay) || entity.getCustomName() == null) continue;
            var data = attachment(entity.getCustomName().getString());
            if (data != null && data.kind.held() && data.owner.equals(client.player.getUUID())) return data;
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
            state.y += .025;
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
            case FIGHTER, SCULPTURE, DISGUISE, BLASTER, GUN, SHOTGUN, ASSAULT, SNIPER, LAUNCHER, SWORD, KNIFE, SPEAR, FLIGHT, JETPACK, HAT, FLYING_HAT, MASK, SCUBA -> {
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

        var drawing = new BrushDrawing("", pixels);
        BrushDrawing.Bounds b = drawing.bounds();
        BrushDrawing.Kind drawingKind;
        try { drawingKind = BrushDrawing.Kind.valueOf(kind); }
        catch (IllegalArgumentException ignored) { return List.of(); }
        boolean horizontal = drawingKind.horizontal();
        var scale = pixelScale(drawingKind, b);
        float xSize = scale.x, ySize = scale.y;
        float centerX = b.width() * xSize / 2, centerY = b.height() * ySize / 2;
        CubeListBuilder[] colors = new CubeListBuilder[BrushDrawing.COLORS.length];
        if (drawingKind.footwear()) {
            paintShoe(pixels, b, colors);
            return bakePigments(colors);
        }
        var grip = drawingKind.ranged() ? drawing.grip() : new BrushDrawing.Grip(0, 0);
        for (int y = b.minY(); y <= b.maxY(); y++) {
            for (int x = b.minX(); x <= b.maxX();) {
                int ink = pixels[y * BrushDrawing.SIZE + x];
                int end = x + 1;
                while (end <= b.maxX() && pixels[y * BrushDrawing.SIZE + end] == ink) end++;
                if (ink > 0 && ink < colors.length) {
                    if (colors[ink] == null) colors[ink] = CubeListBuilder.create().texOffs(0, 0);
                    float left = (x - b.minX() - grip.x()) * xSize - centerX;
                    float row = (b.maxY() - y - grip.y()) * ySize;
                    if (horizontal) colors[ink].addBox(left, 0, row - centerY, (end - x) * xSize, 16, ySize);
                    else colors[ink].addBox(left, row, -8, (end - x) * xSize, ySize, 16);
                }
                x = end;
            }
        }
        return bakePigments(colors);
    }

    private static void paintShoe(byte[] pixels, BrushDrawing.Bounds bounds, CubeListBuilder[] colors) {
        int[] counts = new int[colors.length];
        for (byte pixel : pixels) if (pixel > 0 && pixel < counts.length) counts[pixel]++;
        int base = 1;
        for (int i = 2; i < counts.length; i++) if (counts[i] > counts[base]) base = i;
        int sole = bounds.maxY(), longest = 0;
        for (int y = (bounds.minY() + bounds.maxY()) / 2; y <= bounds.maxY(); y++) {
            int run = 0;
            for (int x = bounds.minX(); x <= bounds.maxX(); x++) {
                run = pixels[y * BrushDrawing.SIZE + x] == base ? run + 1 : 0;
                if (run > 0 && run >= longest) {
                    sole = y;
                    longest = run;
                }
            }
        }
        float ankleSum = 0;
        int anklePixels = 0;
        for (int y = bounds.minY(); y < bounds.minY() + Math.max(1, bounds.height() / 4); y++) {
            for (int x = bounds.minX(); x <= bounds.maxX(); x++) {
                if (pixels[y * BrushDrawing.SIZE + x] == 0) continue;
                ankleSum += x + .5f;
                anklePixels++;
            }
        }
        float ankle = anklePixels == 0 ? (float)bounds.centerX() + .5f : ankleSum / anklePixels;
        boolean toeRight = bounds.centerX() + .5 >= ankle;
        float stepZ = 16f / bounds.width();
        float stepY = 16f / Math.max(5, sole - bounds.minY() + 1);
        colors[base] = CubeListBuilder.create().texOffs(0, 0);
        // Fill the foot and ankle inside the profile, leaving its painted outer rows visible.
        colors[base].addBox(-7, 0, -5, 14, 9, 11);
        for (int y = bounds.minY(); y <= bounds.maxY(); y++) {
            for (int x = bounds.minX(); x <= bounds.maxX(); x++) {
                int ink = pixels[y * BrushDrawing.SIZE + x];
                if (ink <= 0 || ink >= colors.length) continue;
                if (colors[ink] == null) colors[ink] = CubeListBuilder.create().texOffs(0, 0);
                float z = (toeRight ? x - ankle : ankle - x - 1) * stepZ;
                float row = Math.max(-12, (sole - y) * stepY);
                float halfWidth = y > sole ? 4 : 8;
                colors[ink].addBox(-halfWidth, row, z, halfWidth * 2, stepY, stepZ);
            }
        }
    }

    private static List<Pigment> bakePigments(CubeListBuilder[] colors) {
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
