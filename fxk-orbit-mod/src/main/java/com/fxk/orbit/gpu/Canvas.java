package com.fxk.orbit.gpu;

import com.fxk.orbit.gpu.MeshStream.Attribute;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL32C.*;

/** One ordered batch for the entire screen, including glyphs, paths, shadows and clipped lists. */
public final class Canvas implements AutoCloseable {
    private static final int STRIDE = 52;
    private final Program shader;
    private final MeshStream stream;
    private final FontAtlas atlas;
    private final int layout, opacity, clock, font;
    private ByteBuffer vertices;
    private float left, top, right, bottom;

    public Canvas() {
        shader = new Program("canvas", "", "Position", "Local", "Shape", "Bounds", "Color");
        layout = shader.uniform("Layout");
        opacity = shader.uniform("Opacity");
        clock = shader.uniform("Clock");
        font = shader.uniform("Font");
        try {
            stream = new MeshStream(STRIDE,
                    new Attribute(2, GL_FLOAT, 0, false, false),
                    new Attribute(2, GL_FLOAT, 8, false, false),
                    new Attribute(4, GL_FLOAT, 16, false, false),
                    new Attribute(4, GL_FLOAT, 32, false, false),
                    new Attribute(4, GL_UNSIGNED_BYTE, 48, true, false));
            try {
                vertices = MemoryUtil.memAlloc(STRIDE * 4 * 2048);
                atlas = new FontAtlas();
            } catch (RuntimeException | Error e) {
                MemoryUtil.memFree(vertices);
                stream.close();
                throw e;
            }
        } catch (RuntimeException | Error e) {
            shader.close();
            throw e;
        }
    }

    public void begin() {
        vertices.clear();
        unclip();
    }

    public void clip(float x, float y, float w, float h) {
        left = x;
        top = y;
        right = x + w;
        bottom = y + h;
    }

    public void unclip() { clip(-65536, -65536, 131072, 131072); }

    public void end(float width, float height, float x, float y, float scale, float alpha, float time) {
        int count = vertices.position() / (STRIDE * 4);
        if (count == 0 || width <= 0 || height <= 0) return;
        int previous = glGetInteger(GL_CURRENT_PROGRAM);
        int unit = glGetInteger(GL_ACTIVE_TEXTURE);
        glActiveTexture(GL_TEXTURE0);
        int image = glGetInteger(GL_TEXTURE_BINDING_2D);
        int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
        int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        int eq = glGetInteger(GL_BLEND_EQUATION_RGB), eqAlpha = glGetInteger(GL_BLEND_EQUATION_ALPHA);
        boolean blend = glIsEnabled(GL_BLEND), depth = glIsEnabled(GL_DEPTH_TEST);
        boolean cull = glIsEnabled(GL_CULL_FACE), scissor = glIsEnabled(GL_SCISSOR_TEST);
        try {
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_CULL_FACE);
            glDisable(GL_SCISSOR_TEST);
            glEnable(GL_BLEND);
            glBlendEquation(GL_FUNC_ADD);
            glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            glBindTexture(GL_TEXTURE_2D, atlas.texture);
            shader.bind();
            glUniform4f(layout, 2 * scale / width, -2 * scale / height, 2 * x / width - 1, 1 - 2 * y / height);
            glUniform1f(opacity, alpha);
            glUniform1f(clock, time);
            glUniform1i(font, 0);
            stream.draw(vertices.flip(), GL_TRIANGLES, count * 6, MeshStream.Indexing.QUADS, null, 0);
        } finally {
            glUseProgram(previous);
            glBindTexture(GL_TEXTURE_2D, image);
            glActiveTexture(unit);
            glBlendFuncSeparate(src, dst, srcAlpha, dstAlpha);
            glBlendEquationSeparate(eq, eqAlpha);
            if (!blend) glDisable(GL_BLEND);
            if (depth) glEnable(GL_DEPTH_TEST);
            if (cull) glEnable(GL_CULL_FACE);
            if (scissor) glEnable(GL_SCISSOR_TEST);
        }
    }

    private void reserve() {
        if (vertices.remaining() < STRIDE * 4) vertices = MemoryUtil.memRealloc(vertices, vertices.capacity() * 2);
    }

    private void vertex(float x, float y, float u, float v, float hx, float hy, float r, float style, int color) {
        vertices.putFloat(x).putFloat(y).putFloat(u).putFloat(v)
                .putFloat(hx).putFloat(hy).putFloat(r).putFloat(style)
                .putFloat(left).putFloat(top).putFloat(right).putFloat(bottom)
                .put((byte)(color >> 16)).put((byte)(color >> 8)).put((byte)color).put((byte)(color >>> 24));
    }

    private void box(float x, float y, float w, float h, float radius, float style, int a, int b, boolean across) {
        if (w <= 0 || h <= 0) return;
        float margin = style < -3 ? -style * 2 : 1.5f;
        float x1 = x - margin, y1 = y - margin, x2 = x + w + margin, y2 = y + h + margin;
        if (x2 < left || y2 < top || x1 > right || y1 > bottom) return;
        float hx = w / 2, hy = h / 2, dx = hx + margin, dy = hy + margin;
        float r = Math.min(Math.min(hx, hy), radius);
        reserve();
        vertex(x1, y1, -dx, -dy, hx, hy, r, style, a);
        vertex(x2, y1, dx, -dy, hx, hy, r, style, across ? b : a);
        vertex(x2, y2, dx, dy, hx, hy, r, style, b);
        vertex(x1, y2, -dx, dy, hx, hy, r, style, across ? a : b);
    }

    public void rect(float x, float y, float w, float h, float r, int color) {
        box(x, y, w, h, r, 0, color, color, false);
    }

    /** Exact neighbours for pixel art, without antialiased seams. */
    public void tile(float x, float y, float w, float h, int color) {
        if (x+w < left || x > right || y+h < top || y > bottom || color >>> 24 == 0) return;
        reserve();
        vertex(x, y, 0, 0, 0, 0, 0, -2, color);
        vertex(x+w, y, 0, 0, 0, 0, 0, -2, color);
        vertex(x+w, y+h, 0, 0, 0, 0, 0, -2, color);
        vertex(x, y+h, 0, 0, 0, 0, 0, -2, color);
    }

    public void stroke(float x, float y, float w, float h, float r, float line, int color) {
        box(x, y, w, h, r, line, color, color, false);
    }

    public void gradient(float x, float y, float w, float h, float r, int a, int b, boolean across) {
        box(x, y, w, h, r, 0, a, b, across);
    }

    public void shadow(float x, float y, float w, float h, float r, float blur, int color) {
        box(x, y, w, h, r, -Math.max(4, blur), color, color, false);
    }

    public void sky(float x, float y, float w, float h, float r, int color) {
        box(x, y, w, h, r, -3, color, color, false);
    }

    public void dot(float x, float y, float r, int color) {
        rect(x - r, y - r, r * 2, r * 2, r, color);
    }

    public void ring(float x, float y, float r, float width, int color) {
        stroke(x - r, y - r, r * 2, r * 2, r, width, color);
    }

    public void line(float x1, float y1, float x2, float y2, float width, int color) {
        float dx = x2 - x1, dy = y2 - y1;
        float length = (float)Math.sqrt(dx * dx + dy * dy);
        if (length < 0.001f) return;
        float r = width / 2, hy = r + 1.25f, hx = length / 2 + hy;
        float u = dx * hy / length, v = dy * hy / length;
        reserve();
        vertex(x1-u+v, y1-v-u, -hx, -hy, length/2+r, r, r, 0, color);
        vertex(x2+u+v, y2+v-u, hx, -hy, length/2+r, r, r, 0, color);
        vertex(x2+u-v, y2+v+u, hx, hy, length/2+r, r, r, 0, color);
        vertex(x1-u-v, y1-v+u, -hx, hy, length/2+r, r, r, 0, color);
    }

    public void triangle(float x1, float y1, float x2, float y2, float x3, float y3, int color) {
        reserve();
        vertex(x1, y1, 0, 0, 0, 0, 0, -2, color);
        vertex(x2, y2, 0, 0, 0, 0, 0, -2, color);
        vertex(x3, y3, 0, 0, 0, 0, 0, -2, color);
        vertex(x3, y3, 0, 0, 0, 0, 0, -2, color);
    }

    public float width(String text, float size, boolean bold) {
        float value = 0;
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            value += atlas.get(cp, bold).advance();
        }
        return value * size;
    }

    public String fit(String text, float size, boolean bold, float maxWidth) {
        if (width(text, size, bold) <= maxWidth) return text;
        float room = maxWidth / size - atlas.get('…', bold).advance();
        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            room -= atlas.get(cp, bold).advance();
            if (room < 0) break;
            i += Character.charCount(cp);
        }
        return text.substring(0, i) + "…";
    }

    /** Text placement uses the visual center of capitals as the y coordinate. */
    public void text(String text, float x, float y, float size, boolean bold, int color) {
        float baseline = y + size * 0.36f;
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            var glyph = atlas.get(cp, bold);
            float x1 = x + glyph.x() * size, y1 = baseline + glyph.y() * size;
            float x2 = x1 + glyph.w() * size, y2 = y1 + glyph.h() * size;
            x += glyph.advance() * size;
            if (x1 == x2 || x2 < left || y2 < top || x1 > right || y1 > bottom) continue;
            reserve();
            vertex(x1, y1, glyph.u(), glyph.v(), 0, 0, 0, -1, color);
            vertex(x2, y1, glyph.u2(), glyph.v(), 0, 0, 0, -1, color);
            vertex(x2, y2, glyph.u2(), glyph.v2(), 0, 0, 0, -1, color);
            vertex(x1, y2, glyph.u(), glyph.v2(), 0, 0, 0, -1, color);
        }
    }

    public void center(String text, float x, float y, float size, boolean bold, int color) {
        text(text, x - width(text, size, bold) / 2, y, size, bold, color);
    }

    public void right(String text, float x, float y, float size, boolean bold, int color) {
        text(text, x - width(text, size, bold), y, size, bold, color);
    }

    @Override public void close() {
        MemoryUtil.memFree(vertices);
        atlas.close();
        stream.close();
        shader.close();
    }
}
