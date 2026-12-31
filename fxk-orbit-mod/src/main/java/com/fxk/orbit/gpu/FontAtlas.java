package com.fxk.orbit.gpu;

import org.lwjgl.stb.STBTTPackContext;
import org.lwjgl.stb.STBTTPackedchar;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL32C.*;
import static org.lwjgl.stb.STBTruetype.*;

/** Inter comes from the original mod. One single-channel texture for both weights. */
final class FontAtlas implements AutoCloseable {
    private static final int W = 2048, H = 1024;
    private static final float EM = 44;
    private static final int[][] RANGES = {{32, 224}, {0x400, 256}, {0x2000, 64}, {0x2190, 4}};
    private final Glyph[][] fonts = new Glyph[2][0x2194];
    final int texture;

    record Glyph(float x, float y, float w, float h, float advance, float u, float v, float u2, float v2) {}

    FontAtlas() {
        var pixels = MemoryUtil.memCalloc(W * H);
        try (var pack = STBTTPackContext.calloc()) {
            if (!stbtt_PackBegin(pack, pixels, W, H, W, 4)) throw new IllegalStateException("STB font pack");
            try {
                add(pack, 0, "regular");
                add(pack, 1, "semibold");
            } finally {
                stbtt_PackEnd(pack);
            }
            texture = upload(pixels);
        } finally {
            MemoryUtil.memFree(pixels);
        }
    }

    private void add(STBTTPackContext pack, int weight, String name) {
        String path = "/assets/fxkclickgui/font/inter_" + name + ".ttf";
        try (var stream = FontAtlas.class.getResourceAsStream(path)) {
            if (stream == null) throw new IOException("Missing " + path);
            byte[] bytes = stream.readAllBytes();
            ByteBuffer ttf = MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
            try {
                for (int[] range : RANGES) {
                    try (var chars = STBTTPackedchar.calloc(range[1])) {
                        if (!stbtt_PackFontRange(pack, ttf, 0, -EM, range[0], chars)) {
                            throw new IOException("Could not pack " + name + " U+" + Integer.toHexString(range[0]));
                        }
                        for (int j = 0; j < range[1]; j++) {
                            var c = chars.get(j);
                            fonts[weight][range[0] + j] = new Glyph(c.xoff() / EM, c.yoff() / EM,
                                    (c.xoff2() - c.xoff()) / EM, (c.yoff2() - c.yoff()) / EM, c.xadvance() / EM,
                                    (float)c.x0() / W, (float)c.y0() / H, (float)c.x1() / W, (float)c.y1() / H);
                        }
                    }
                }
            } finally {
                MemoryUtil.memFree(ttf);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int upload(ByteBuffer pixels) {
        int old = glGetInteger(GL_TEXTURE_BINDING_2D);
        int row = glGetInteger(GL_UNPACK_ROW_LENGTH), skip = glGetInteger(GL_UNPACK_SKIP_ROWS);
        int left = glGetInteger(GL_UNPACK_SKIP_PIXELS), buffer = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        int id = glGenTextures();
        try {
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
            glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
            glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0);
            glBindTexture(GL_TEXTURE_2D, id);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, W, H, 0, GL_RED, GL_UNSIGNED_BYTE, pixels);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 3);
            glGenerateMipmap(GL_TEXTURE_2D);
            return id;
        } catch (RuntimeException | Error e) {
            glDeleteTextures(id);
            throw e;
        } finally {
            glBindTexture(GL_TEXTURE_2D, old);
            glPixelStorei(GL_UNPACK_ROW_LENGTH, row);
            glPixelStorei(GL_UNPACK_SKIP_ROWS, skip);
            glPixelStorei(GL_UNPACK_SKIP_PIXELS, left);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, buffer);
        }
    }

    Glyph get(int code, boolean bold) {
        Glyph[] face = fonts[bold ? 1 : 0];
        var glyph = code < face.length ? face[code] : null;
        return glyph == null ? face['?'] : glyph;
    }

    @Override public void close() { glDeleteTextures(texture); }
}
