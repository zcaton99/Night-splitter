package com.sibcraft.creeperborn.client;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Clips the textured model quads at the impact height and lifts the upper section. */
public final class RoomSplitMesh implements VertexConsumer {
    private record Point(float x, float y, float z, float u, float v) {
        Point at(float height, Point next) {
            float t = (height - y) / (next.y - y);
            return new Point(x + t * (next.x - x), height, z + t * (next.z - z),
                    u + t * (next.u - u), v + t * (next.v - v));
        }
    }

    private final VertexConsumer output;
    private final float cut;
    private final Point[] quad = new Point[4];
    private final Point[] clipped = new Point[5];
    private int count;

    public RoomSplitMesh(VertexConsumer output, float cut) {
        this.output = output;
        this.cut = cut;
    }

    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                          float nx, float ny, float nz) {
        quad[count++] = new Point(x, y, z, u, v);
        if (count < 4) return;
        count = 0;
        emit(false, color, overlay, light, nx, ny, nz);
        emit(true, color, overlay, light, nx, ny, nz);
    }

    private void emit(boolean upper, int color, int overlay, int light, float nx, float ny, float nz) {
        int size = 0;
        Point previous = quad[3];
        boolean previousInside = upper ? previous.y >= cut : previous.y < cut;
        for (Point point : quad) {
            boolean inside = upper ? point.y >= cut : point.y < cut;
            if (inside != previousInside) clipped[size++] = previous.at(cut, point);
            if (inside) clipped[size++] = point;
            previous = point;
            previousInside = inside;
        }
        if (size < 3) return;
        float lift = upper ? .22f : 0;
        if (size == 4) {
            for (int i = 0; i < size; i++) vertex(clipped[i], lift, color, overlay, light, nx, ny, nz);
        } else {
            // Model render types accept quads. Repeating the last vertex encodes each triangle.
            for (int i = 1; i < size - 1; i++) {
                vertex(clipped[0], lift, color, overlay, light, nx, ny, nz);
                vertex(clipped[i], lift, color, overlay, light, nx, ny, nz);
                vertex(clipped[i + 1], lift, color, overlay, light, nx, ny, nz);
                vertex(clipped[i + 1], lift, color, overlay, light, nx, ny, nz);
            }
        }
    }

    private void vertex(Point p, float lift, int color, int overlay, int light, float nx, float ny, float nz) {
        output.addVertex(p.x, p.y + lift, p.z, color, p.u, p.v, overlay, light, nx, ny, nz);
    }

    // Non-cuboid features can still write through the regular vertex API.
    @Override public VertexConsumer addVertex(float x, float y, float z) { return output.addVertex(x, y, z); }
    @Override public VertexConsumer setColor(int r, int g, int b, int a) { return output.setColor(r, g, b, a); }
    @Override public VertexConsumer setColor(int color) { return output.setColor(color); }
    @Override public VertexConsumer setUv(float u, float v) { return output.setUv(u, v); }
    @Override public VertexConsumer setUv1(int u, int v) { return output.setUv1(u, v); }
    @Override public VertexConsumer setUv2(int u, int v) { return output.setUv2(u, v); }
    @Override public VertexConsumer setUv3(float u, float v) { return output.setUv3(u, v); }
    @Override public VertexConsumer setNormal(float x, float y, float z) { return output.setNormal(x, y, z); }
    @Override public VertexConsumer setLineWidth(float width) { return output.setLineWidth(width); }
}
