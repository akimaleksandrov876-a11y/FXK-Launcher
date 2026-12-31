package com.fxk.orbit.gpu;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL32C.*;

/** Owns the GPU buffers for one vertex layout. All methods run on the GL thread. */
public final class MeshStream implements AutoCloseable {
    public enum Indexing { NONE, QUADS, LINES, SORTED }

    public record Attribute(int size, int type, int offset, boolean normalized, boolean integer) {
        private void bind(int slot, int stride) {
            glEnableVertexAttribArray(slot);
            if (integer) glVertexAttribIPointer(slot, size, type, stride, (long)offset);
            else glVertexAttribPointer(slot, size, type, normalized, stride, (long)offset);
        }
    }

    private final int vao = glGenVertexArrays();
    private final int vertices = glGenBuffers();
    private final int indices = glGenBuffers();
    private Indexing resident = Indexing.NONE;
    private int capacity;

    public MeshStream(int stride, Attribute... attributes) {
        int previousVao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        int previousBuffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        try {
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vertices);
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, indices);
            for (int i = 0; i < attributes.length; i++) attributes[i].bind(i, stride);
        } catch (RuntimeException | Error e) {
            close();
            throw e;
        } finally {
            glBindVertexArray(previousVao);
            glBindBuffer(GL_ARRAY_BUFFER, previousBuffer);
        }
    }

    public void draw(ByteBuffer data, int mode, int count, Indexing indexing, ByteBuffer sorted, int indexType) {
        if (count == 0) return;
        int previousVao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        int previousBuffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        try {
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vertices);
            glBufferData(GL_ARRAY_BUFFER, data, GL_STREAM_DRAW);
            if (indexing == Indexing.NONE) {
                glDrawArrays(mode, 0, count);
            } else if (indexing == Indexing.SORTED) {
                glBufferData(GL_ELEMENT_ARRAY_BUFFER, sorted, GL_STREAM_DRAW);
                resident = Indexing.SORTED;
                glDrawElements(mode, count, indexType, 0L);
            } else {
                if (indexing != resident || count > capacity) buildIndices(indexing, count);
                glDrawElements(mode, count, GL_UNSIGNED_INT, 0L);
            }
        } finally {
            glBindVertexArray(previousVao);
            glBindBuffer(GL_ARRAY_BUFFER, previousBuffer);
        }
    }

    private void buildIndices(Indexing style, int count) {
        int blocks = Math.max(256, Integer.highestOneBit(Math.max(1, count / 6 - 1)) * 2);
        var buffer = MemoryUtil.memAllocInt(blocks * 6);
        try {
            for (int i = 0; i < blocks * 4; i += 4) {
                buffer.put(i).put(i + 1).put(i + 2);
                if (style == Indexing.LINES) buffer.put(i + 3).put(i + 2).put(i + 1);
                else buffer.put(i + 2).put(i + 3).put(i);
            }
            glBufferData(GL_ELEMENT_ARRAY_BUFFER, buffer.flip(), GL_STATIC_DRAW);
            capacity = blocks * 6;
            resident = style;
        } finally {
            MemoryUtil.memFree(buffer);
        }
    }

    @Override public void close() {
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vertices);
        glDeleteBuffers(indices);
    }
}
