package com.fxk.orbit.gpu;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.ByteBuffer;
import java.util.function.IntFunction;

/** Interleaved FXK effect geometry. The destination owns the memory until submission. */
public final class EffectVertices {
    public enum Layout {
        SOLID(16), TEXTURED(24), LIT(36);
        public final int stride;
        Layout(int stride) { this.stride = stride; }
    }

    private final IntFunction<ByteBuffer> reserve;
    private final Layout layout;
    private final boolean doubleLines;
    private final Vector3f position = new Vector3f();
    private boolean pending, finished;
    private int count, rgba, overlay, light;
    private float u, v;
    private byte nx, ny, nz;

    public EffectVertices(Layout layout, boolean doubleLines, IntFunction<ByteBuffer> reserve) {
        this.layout = layout;
        this.doubleLines = doubleLines;
        this.reserve = reserve;
    }

    public void vertex(Matrix4f matrix, float x, float y, float z) {
        if (finished) throw new IllegalStateException("Vertex stream already submitted");
        if (pending) emit();
        if (matrix == null) position.set(x, y, z);
        else matrix.transformPosition(x, y, z, position);
        pending = true;
        rgba = -1;
        u = v = 0;
        overlay = light = 0;
        nx = ny = nz = 0;
    }

    public void color(int argb) { rgba = argb; }
    public void texture(float u, float v) { this.u = u; this.v = v; }
    public void overlay(int value) { overlay = value; }
    public void light(int value) { light = value; }

    public void normal(float x, float y, float z) {
        nx = (byte)(127 * Math.clamp(x, -1f, 1f));
        ny = (byte)(127 * Math.clamp(y, -1f, 1f));
        nz = (byte)(127 * Math.clamp(z, -1f, 1f));
    }

    private void emit() {
        // Reserve both line endpoints together. Growing the arena can invalidate earlier views.
        int copies = doubleLines ? 2 : 1;
        ByteBuffer out = reserve.apply(layout.stride * copies);
        for (int i = 0; i < copies; i++) {
            out.putFloat(position.x).putFloat(position.y).putFloat(position.z);
            if (layout == Layout.TEXTURED) out.putFloat(u).putFloat(v);
            out.put((byte)(rgba >>> 16)).put((byte)(rgba >>> 8)).put((byte)rgba).put((byte)(rgba >>> 24));
            if (layout == Layout.LIT) {
                out.putFloat(u).putFloat(v);
                out.putShort((short)overlay).putShort((short)(overlay >>> 16));
                out.putShort((short)light).putShort((short)(light >>> 16));
                out.put(nx).put(ny).put(nz).put((byte)0);
            }
        }
        count += copies;
    }

    public int finish() {
        if (finished) throw new IllegalStateException("Vertex stream already submitted");
        finished = true;
        if (pending) emit();
        return count;
    }
}
