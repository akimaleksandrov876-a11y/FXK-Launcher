package com.fxk.orbit.bridge;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;

import java.util.LinkedHashMap;
import java.util.List;

/** Isolate FXK HUD items from the game's ongoing batch. Keep model selection and GUI lighting. */
final class ItemBatch extends VertexConsumerProvider.Immediate implements AutoCloseable {
    private static final List<RenderLayer> GLINT = List.of(RenderLayer.getGlint(), RenderLayer.getGlintTranslucent(),
            RenderLayer.getEntityGlint(), RenderLayer.getArmorEntityGlint());
    private final DrawContext context = new DrawContext(MinecraftClient.getInstance(), this);

    ItemBatch() {
        super(new BufferAllocator(64 * 1024), new LinkedHashMap<>());
        for (var pass : GLINT) layerBuffers.put(DrawHooks.layer(pass), new BufferAllocator(4096));
    }

    static boolean isGlint(RenderLayer layer) { return GLINT.contains(layer); }

    DrawContext begin(DrawContext source) {
        source.draw();
        var from = source.getMatrices().peek();
        var to = context.getMatrices().peek();
        to.getPositionMatrix().set(from.getPositionMatrix());
        to.getNormalMatrix().set(from.getNormalMatrix());
        return context;
    }

    @Override public VertexConsumer getBuffer(RenderLayer source) {
        return super.getBuffer(DrawHooks.layer(source));
    }

    @Override public void close() {
        allocator.close();
        layerBuffers.values().forEach(BufferAllocator::close);
    }
}
