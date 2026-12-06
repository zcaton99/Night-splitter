package com.sibcraft.creeperborn.client;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import com.mojang.blaze3d.vertex.PoseStack;
import com.sibcraft.creeperborn.TerrainSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Builds one textured mesh from exposed terrain near the viewer, including floors under ledges. */
public final class TerrainFieldRenderer {
    private static final int VIEW_RADIUS = 26;
    private static final double OFFSET = .013;
    private static final Set<Direction> EXTERIOR = EnumSet.complementOf(EnumSet.of(Direction.DOWN));
    private static final Identifier ICE = Identifier.withDefaultNamespace("textures/block/packed_ice.png");
    private static final Identifier MAGMA = Identifier.withDefaultNamespace("textures/block/magma.png");
    private static final AABB FULL_BLOCK = new AABB(0, 0, 0, 1, 1, 1);

    private record Key(Vec3 center, int kind) {}
    private record Mesh(ModelPart model, BlockPos viewer, int radius, long built) {}
    private static final Map<Key, Mesh> meshes = new HashMap<>();
    private static ClientLevel lastLevel;

    private TerrainFieldRenderer() {}

    public static int radius(String name) {
        int delimiter = name.indexOf('|');
        if (delimiter < 0) return 0;
        try {
            return Math.clamp(Integer.parseInt(name.substring(delimiter + 1)), 0, 90);
        } catch (NumberFormatException invalid) {
            return 0;
        }
    }

    public static void submit(int kind, int radius, Vec3 center, PoseStack poses, SubmitNodeCollector nodes) {
        var client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (lastLevel != level) {
            meshes.clear();
            lastLevel = level;
        }
        var viewer = client.getCameraEntity();
        if (radius == 0 || level == null || viewer == null) return;
        Vec3 offset = viewer.position().subtract(center);
        double reaches = radius + VIEW_RADIUS + 2;
        if (offset.horizontalDistanceSqr() > reaches * reaches || Math.abs(offset.y) > TerrainSurface.HEIGHT + 48) return;

        long now = level.getGameTime();
        var key = new Key(center, kind);
        var observer = viewer.blockPosition();
        var mesh = meshes.get(key);
        if (mesh == null || now - mesh.built() >= 16
                || now - mesh.built() >= 4 && (mesh.radius() != radius || !observer.closerThan(mesh.viewer(), 4))) {
            meshes.values().removeIf(candidate -> now - candidate.built() >= 60);
            mesh = new Mesh(bake(level, center, observer, radius), observer.immutable(), radius, now);
            meshes.put(key, mesh);
        }
        boolean ice = kind == 5;
        nodes.submitModelPart(mesh.model(), poses, RenderTypes.entityTranslucent(ice ? ICE : MAGMA),
            0xF000F0, OverlayTexture.NO_OVERLAY, null, ice ? 0xB0BDEAFF : 0xD0FFCF94);
    }

    private static ModelPart bake(ClientLevel level, Vec3 center, BlockPos observer, int radius) {
        var boxes = CubeListBuilder.create();
        var at = new BlockPos.MutableBlockPos();
        var neighbor = new BlockPos.MutableBlockPos();
        int bottom = Math.max(Math.max(level.getMinY(), observer.getY() - 22),
            (int)Math.floor(center.y - TerrainSurface.HEIGHT) - 1);
        int top = Math.min(Math.min(level.getMaxY(), observer.getY() + 22),
            (int)Math.ceil(center.y + TerrainSurface.HEIGHT) - 1);
        int minX = Math.max(observer.getX() - VIEW_RADIUS, (int)Math.floor(center.x - radius));
        int maxX = Math.min(observer.getX() + VIEW_RADIUS, (int)Math.floor(center.x + radius));
        int minZ = Math.max(observer.getZ() - VIEW_RADIUS, (int)Math.floor(center.z - radius));
        int maxZ = Math.min(observer.getZ() + VIEW_RADIUS, (int)Math.floor(center.z + radius));

        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            double dx = x + .5 - center.x, dz = z + .5 - center.z;
            if (dx * dx + dz * dz > radius * radius || !level.hasChunkAt(at.set(x, bottom, z))) continue;
            for (int y = bottom; y <= top; y++) {
                at.set(x, y, z);
                var block = level.getBlockState(at);
                if (block.isAir()) continue;
                boolean full = block.isCollisionShapeFullBlock(level, at);
                if (full) {
                    int mask = exposed(level, at, neighbor);
                    if (mask != 0) add(boxes, FULL_BLOCK, x, y, z, center, faces(mask));
                } else {
                    var shape = block.getCollisionShape(level, at);
                    if (shape.isEmpty()) continue;
                    var faces = faces(exposed(level, at, neighbor));
                    for (AABB box : shape.toAabbs()) {
                        var partial = EnumSet.copyOf(faces);
                        if (box.maxY < 1) partial.add(Direction.UP);
                        if (box.minX > 0) partial.add(Direction.WEST);
                        if (box.maxX < 1) partial.add(Direction.EAST);
                        if (box.minZ > 0) partial.add(Direction.NORTH);
                        if (box.maxZ < 1) partial.add(Direction.SOUTH);
                        if (!partial.isEmpty()) add(boxes, box, x, y, z, center, partial);
                    }
                }
            }
        }

        var mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("surfaces", boxes, PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    private static int exposed(ClientLevel level, BlockPos at, BlockPos.MutableBlockPos neighbor) {
        int mask = 0;
        for (Direction direction : EXTERIOR) {
            neighbor.setWithOffset(at, direction);
            if (!level.getBlockState(neighbor).isCollisionShapeFullBlock(level, neighbor)) mask |= 1 << direction.ordinal();
        }
        return mask;
    }

    private static EnumSet<Direction> faces(int mask) {
        var faces = EnumSet.noneOf(Direction.class);
        for (Direction direction : EXTERIOR) {
            if ((mask & (1 << direction.ordinal())) != 0) faces.add(direction);
        }
        return faces;
    }

    private static void add(CubeListBuilder boxes, AABB box, int x, int y, int z,
                            Vec3 center, Set<Direction> faces) {
        // A thin offset clears the terrain face without leaving a floating sheet.
        boxes.texOffs(0, 0).addBox(
            (float)((x + box.minX - center.x - OFFSET) * 16),
            (float)((y + box.minY - center.y - OFFSET) * 16),
            (float)((z + box.minZ - center.z - OFFSET) * 16),
            (float)((box.getXsize() + OFFSET * 2) * 16),
            (float)((box.getYsize() + OFFSET * 2) * 16),
            (float)((box.getZsize() + OFFSET * 2) * 16), faces);
    }
}
