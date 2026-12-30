package com.shadowclaws.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Records the vertices an entity renderer produces instead of drawing them. */
class Recorder implements MultiBufferSource {
    final Map<RenderType, Buffer> buffers = new LinkedHashMap<>();

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        return buffers.computeIfAbsent(type, t -> new Buffer());
    }

    static class Buffer implements VertexConsumer {
        final List<Slicer.Vertex> vertices = new ArrayList<>();
        private float x, y, z, u, v, nx, ny, nz;
        private int r = 255, g = 255, b = 255, a = 255, light;
        private boolean fixedColor;

        @Override
        public VertexConsumer vertex(double px, double py, double pz) {
            x = (float) px; y = (float) py; z = (float) pz;
            return this;
        }

        @Override
        public VertexConsumer color(int cr, int cg, int cb, int ca) {
            if (!fixedColor) { r = cr; g = cg; b = cb; a = ca; }
            return this;
        }

        @Override
        public VertexConsumer uv(float tu, float tv) { u = tu; v = tv; return this; }

        @Override
        public VertexConsumer overlayCoords(int ou, int ov) { return this; }

        @Override
        public VertexConsumer uv2(int lu, int lv) { light = lu | (lv << 16); return this; }

        @Override
        public VertexConsumer normal(float a1, float a2, float a3) { nx = a1; ny = a2; nz = a3; return this; }

        @Override
        public void endVertex() {
            vertices.add(new Slicer.Vertex(x, y, z, u, v, nx, ny, nz, r, g, b, a, light));
        }

        @Override
        public void defaultColor(int cr, int cg, int cb, int ca) {
            fixedColor = true; r = cr; g = cg; b = cb; a = ca;
        }

        @Override
        public void unsetDefaultColor() { fixedColor = false; }
    }
}
