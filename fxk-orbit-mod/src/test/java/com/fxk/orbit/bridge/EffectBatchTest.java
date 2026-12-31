package com.fxk.orbit.bridge;

import com.mojang.blaze3d.systems.VertexSorter;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormat.DrawMode;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import org.joml.Matrix4f;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Arrays;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Compare the renderer's wire format with the game, without opening a window or a GL context. */
class EffectBatchTest {
    static Stream<Arguments> batches() {
        return Stream.of(VertexFormats.POSITION_COLOR, VertexFormats.POSITION_TEXTURE_COLOR,
                        VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL)
                .flatMap(format -> Arrays.stream(DrawMode.values()).map(mode -> Arguments.of(format, mode)));
    }

    @ParameterizedTest
    @MethodSource("batches")
    void matchesMinecraft(VertexFormat format, DrawMode mode) {
        var layout = EffectBatch.layout(format);
        assertNotNull(layout);
        assertEquals(format.getVertexSizeByte(), layout.stride);
        // Start small to force reallocation during both vertex and index generation.
        try (var vanilla = new BufferAllocator(64); var orbit = new BufferAllocator(64)) {
            assertNull(new EffectBatch(orbit, mode, format, layout).endNullable());
            var reference = new BufferBuilder(vanilla, mode, format);
            var batch = new EffectBatch(orbit, mode, format, layout);
            int count = mode == DrawMode.QUADS ? 65544 : 12;
            write(reference, format, count);
            write(batch, format, count);
            try (var expected = reference.end(); var actual = batch.end()) {
                assertEquals(expected.getDrawParameters(), actual.getDrawParameters());
                var a = expected.getBuffer();
                var b = actual.getBuffer();
                assertEquals(a.remaining(), b.remaining());
                // The byte after each packed normal is alignment padding, undefined in Minecraft.
                boolean padded = format == VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL;
                for (int i = 0; i < a.remaining(); i++) {
                    if (padded && i % layout.stride == layout.stride - 1) continue;
                    if (a.get(i) != b.get(i)) fail("Vertex " + i / layout.stride + ", byte " + i % layout.stride);
                }
                if (mode == DrawMode.QUADS) {
                    expected.sortQuads(vanilla, VertexSorter.BY_DISTANCE);
                    actual.sortQuads(orbit, VertexSorter.BY_DISTANCE);
                    assertNotNull(actual.getSortedBuffer());
                    assertEquals(expected.getSortedBuffer(), actual.getSortedBuffer());
                }
            }
            assertThrows(IllegalStateException.class, batch::endNullable);
        }
    }

    private static void write(BufferBuilder batch, VertexFormat format, int count) {
        var matrix = new Matrix4f().translation(0.1f, 5.62f, 3.33f).rotateXYZ(-0.2f, 0.57f, 1.492f);
        for (int i = 0; i < count; i++) {
            var vertex = batch.vertex(matrix, 0.3f * i, i + 0.4f, (i % 4) * 0.7f);
            if (i % 2 == 0) vertex.color(0x7fafe501 + i);
            else vertex.color(32, 85, 134, 181);
            if (format != VertexFormats.POSITION_COLOR) vertex.texture(i / 3f, i / 4f);
            if (format == VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL) {
                vertex.overlay(1256, i).light(-1, 321).normal(0.41f, -1.0f, 1.56f);
            }
        }
    }
}
