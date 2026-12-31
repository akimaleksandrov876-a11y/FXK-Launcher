package com.fxk.orbit.bridge;

import com.fxk.orbit.gpu.EffectVertices;
import com.fxk.orbit.gpu.EffectVertices.Layout;
import net.minecraft.client.render.*;
import net.minecraft.client.util.BufferAllocator;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

/** FXK methods and lambdas take a concrete BufferBuilder. Keep that ABI and use Orbit's
 * vertex writer, with one isolated arena whose slices also work in the fallback renderer. */
final class EffectBatch extends BufferBuilder {
    private final BufferAllocator storage;
    private final VertexFormat format;
    private final VertexFormat.DrawMode mode;
    private final EffectVertices vertices;

    static Layout layout(VertexFormat format) {
        if (format == VertexFormats.POSITION_COLOR) return Layout.SOLID;
        if (format == VertexFormats.POSITION_TEXTURE_COLOR) return Layout.TEXTURED;
        if (format == VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL) return Layout.LIT;
        return null;
    }

    EffectBatch(BufferAllocator storage, VertexFormat.DrawMode mode, VertexFormat format, Layout layout) {
        super(storage, mode, format);
        this.storage = storage;
        this.mode = mode;
        this.format = format;
        boolean doubled = mode == VertexFormat.DrawMode.LINES || mode == VertexFormat.DrawMode.LINE_STRIP;
        vertices = new EffectVertices(layout, doubled, bytes -> MemoryUtil.memByteBuffer(storage.allocate(bytes), bytes));
    }

    @Override public VertexConsumer vertex(Matrix4f matrix, float x, float y, float z) {
        vertices.vertex(matrix, x, y, z);
        return this;
    }

    @Override public VertexConsumer vertex(float x, float y, float z) { vertices.vertex(null, x, y, z); return this; }
    @Override public VertexConsumer color(int argb) { vertices.color(argb); return this; }
    @Override public VertexConsumer color(int r, int g, int b, int a) {
        return color(a << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255));
    }
    @Override public VertexConsumer texture(float u, float v) { vertices.texture(u, v); return this; }
    @Override public VertexConsumer overlay(int value) { vertices.overlay(value); return this; }
    @Override public VertexConsumer overlay(int u, int v) { return overlay((u & 65535) | v << 16); }
    @Override public VertexConsumer light(int value) { vertices.light(value); return this; }
    @Override public VertexConsumer light(int u, int v) { return light((u & 65535) | v << 16); }
    @Override public VertexConsumer normal(float x, float y, float z) { vertices.normal(x, y, z); return this; }

    @Override public void vertex(float x, float y, float z, int argb, float u, float v, int overlay, int light,
                                 float nx, float ny, float nz) {
        vertex(x, y, z).color(argb).texture(u, v).overlay(overlay).light(light).normal(nx, ny, nz);
    }

    @Override public BuiltBuffer endNullable() {
        int count = vertices.finish();
        if (count == 0) return null;
        return new BuiltBuffer(storage.getAllocated(), new BuiltBuffer.DrawParameters(format, count,
                mode.getIndexCount(count), mode, VertexFormat.IndexType.smallestFor(count)));
    }

    @Override public BuiltBuffer end() {
        var result = endNullable();
        if (result == null) throw new IllegalStateException("Empty FXK effect");
        return result;
    }
}
