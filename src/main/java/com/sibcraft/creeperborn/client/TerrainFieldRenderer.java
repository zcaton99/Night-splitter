package com.sibcraft.creeperborn.client;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import com.mojang.blaze3d.vertex.PoseStack;
import com.sibcraft.creeperborn.TerrainSurface;
import com.sibcraft.creeperborn.ClimatePowers;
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

/** Builds one textured mesh from exposed terrain in each tracked patch, including floors under ledges. */
public final class TerrainFieldRenderer {
    private static int builds;
    private static long buildTick = Long.MIN_VALUE;
    private static final double OFFSET = .013;
    private static final Set<Direction> EXTERIOR = EnumSet.complementOf(EnumSet.of(Direction.DOWN));
    private static final Identifier ICE = Identifier.withDefaultNamespace("textures/block/packed_ice.png");
    private static final Identifier MAGMA = Identifier.withDefaultNamespace("textures/block/magma.png");
    private static final AABB FULL_BLOCK = new AABB(0, 0, 0, 1, 1, 1);

    public record Field(int radius, double x, double z) {}
    private record Key(Vec3 anchor, Vec3 center, int kind) {}
    private record Mesh(ModelPart model, int radius, int chunks, long built) {}
    private static final Map<Key, Mesh> meshes = new HashMap<>();
    private static ClientLevel lastLevel;

    private TerrainFieldRenderer() {}

    public static int radius(String name) {
        Field field = field(name);
        return field == null ? 0 : field.radius();
    }

    public static Field field(String name) {
        String[] parts = name.split("\\|", 4);
        if (parts.length < 2) return null;
        try {
            int radius = Math.clamp(Integer.parseInt(parts[1]), 0, 90);
            double x = parts.length == 4 ? Double.parseDouble(parts[2]) : Double.NaN;
            double z = parts.length == 4 ? Double.parseDouble(parts[3]) : Double.NaN;
            return new Field(radius, x, z);
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    public static void submit(int kind, int radius, Vec3 anchor, PoseStack poses, SubmitNodeCollector nodes) {
        submit(kind, new Field(radius, anchor.x, anchor.z), anchor, poses, nodes);
    }

    public static void submit(int kind, Field field, Vec3 anchor, PoseStack poses, SubmitNodeCollector nodes) {
        var client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (lastLevel != level) {
            meshes.clear();
            lastLevel = level;
        }
        if (field == null || field.radius() == 0 || level == null || client.getCameraEntity() == null) return;
        Vec3 center = new Vec3(Double.isFinite(field.x()) ? field.x() : anchor.x, anchor.y,
            Double.isFinite(field.z()) ? field.z() : anchor.z);
        int minX = Math.floorDiv((int)Math.floor(anchor.x), ClimatePowers.FIELD_PATCH) * ClimatePowers.FIELD_PATCH;
        int minZ = Math.floorDiv((int)Math.floor(anchor.z), ClimatePowers.FIELD_PATCH) * ClimatePowers.FIELD_PATCH;
        int chunks = 0;
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
            if (level.hasChunkAt(BlockPos.containing(minX + x * 16, anchor.y, minZ + z * 16))) chunks |= 1 << (x * 2 + z);
        }
        if (chunks == 0) return;
        long now = level.getGameTime();
        if (buildTick != now) {
            buildTick = now;
            builds = 0;
            if (now % 20 == 0) meshes.values().removeIf(candidate -> now - candidate.built() >= 140);
        }
        var key = new Key(anchor, center, kind);
        var mesh = meshes.get(key);
        int radius = field.radius();
        double farX = Math.max(Math.abs(minX - center.x), Math.abs(minX + ClimatePowers.FIELD_PATCH - center.x));
        double farZ = Math.max(Math.abs(minZ - center.z), Math.abs(minZ + ClimatePowers.FIELD_PATCH - center.z));
        boolean changedExtent = mesh != null && (radius < mesh.radius()
            || radius > mesh.radius() && farX * farX + farZ * farZ > mesh.radius() * mesh.radius());
        if ((mesh == null || mesh.chunks() != chunks || changedExtent || now - mesh.built() >= 100) && builds < 4) {
            builds++;
            mesh = new Mesh(bake(level, center, anchor, minX, minZ, radius, chunks), radius, chunks, now);
            meshes.put(key, mesh);
        }
        if (mesh == null || mesh.radius() > radius || (mesh.chunks() & ~chunks) != 0) return;
        boolean ice = kind == 5;
        nodes.submitModelPart(mesh.model(), poses, RenderTypes.entityTranslucent(ice ? ICE : MAGMA),
            0xF000F0, OverlayTexture.NO_OVERLAY, null, ice ? 0xB0BDEAFF : 0xD0FFCF94);
    }

    private static ModelPart bake(ClientLevel level, Vec3 center, Vec3 anchor, int minX, int minZ, int radius, int chunks) {
        var boxes = CubeListBuilder.create();
        var at = new BlockPos.MutableBlockPos();
        var neighbor = new BlockPos.MutableBlockPos();
        int bottom = Math.max(level.getMinY(), (int)Math.floor(center.y - TerrainSurface.HEIGHT) - 1);
        int top = Math.min(level.getMaxY(), (int)Math.ceil(center.y + TerrainSurface.HEIGHT) - 1);
        int maxX = minX + ClimatePowers.FIELD_PATCH - 1;
        int maxZ = minZ + ClimatePowers.FIELD_PATCH - 1;

        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            double dx = x + .5 - center.x, dz = z + .5 - center.z;
            int chunk = ((x - minX) / 16) * 2 + (z - minZ) / 16;
            if (dx * dx + dz * dz > radius * radius || (chunks & (1 << chunk)) == 0) continue;
            for (int y = bottom; y <= top; y++) {
                at.set(x, y, z);
                var block = level.getBlockState(at);
                if (block.isAir()) continue;
                boolean full = block.isCollisionShapeFullBlock(level, at);
                if (full) {
                    int mask = exposed(level, at, neighbor);
                    if (mask != 0) add(boxes, FULL_BLOCK, x, y, z, anchor, faces(mask));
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
                        if (!partial.isEmpty()) add(boxes, box, x, y, z, anchor, partial);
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
