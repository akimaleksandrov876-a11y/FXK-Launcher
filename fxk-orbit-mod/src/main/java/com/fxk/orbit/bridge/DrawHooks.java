package com.fxk.orbit.bridge;

import com.fxk.orbit.OrbitClient;
import com.fxk.orbit.gpu.EffectMaterial;
import com.fxk.orbit.gpu.MeshStream;
import com.fxk.orbit.gpu.MeshStream.Attribute;
import com.fxk.orbit.gpu.MeshStream.Indexing;
import com.fxk.orbit.mixin.GuiAccess;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

import java.lang.ref.WeakReference;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Function;

/** Static entry points referenced by Routes. All GPU work happens on the client render thread. */
public final class DrawHooks {
    private static final Map<VertexFormat, MeshStream> streams = new IdentityHashMap<>();
    private static final Map<RenderLayer, WeakReference<Layer>> layers = new WeakHashMap<>();
    private static EffectMaterial solid, textured;
    private static BufferAllocator effects;
    private static ItemBatch items;
    private static boolean fallback;

    private DrawHooks() {}

    public static BufferBuilder begin(Tessellator original, VertexFormat.DrawMode mode, VertexFormat format) {
        var layout = EffectBatch.layout(format);
        if (fallback || layout == null || layout.stride != format.getVertexSizeByte()) return original.begin(mode, format);
        if (effects == null) effects = new BufferAllocator(256 * 1024);
        return new EffectBatch(effects, mode, format, layout);
    }

    public static void clear(Tessellator original) {
        if (effects != null) effects.clear();
        if (fallback) original.clear();
    }

    public static void draw(BuiltBuffer buffer) {
        if (!fallback) {
            try {
                submit(buffer);
            } catch (RuntimeException | LinkageError e) {
                fallback = true;
                OrbitClient.LOG.error("Orbit: switching FXK meshes to the compatibility renderer", e);
            }
        }
        // Exactly one owner closes the allocator's slices, including the sorted index slice.
        if (fallback) BufferRenderer.drawWithGlobalProgram(buffer);
        else buffer.close();
    }

    private static MeshStream stream(VertexFormat format) {
        var elements = format.getElements();
        var attributes = new Attribute[elements.size()];
        for (int i = 0; i < elements.size(); i++) {
            var e = elements.get(i);
            boolean normalized = switch (e.usage()) { case COLOR, NORMAL -> true; default -> false; };
            boolean integer = e.usage() == VertexFormatElement.Usage.UV && e.type() != VertexFormatElement.ComponentType.FLOAT;
            attributes[i] = new Attribute(e.count(), e.type().getGlType(), format.getOffset(e), normalized, integer);
        }
        return new MeshStream(format.getVertexSizeByte(), attributes);
    }

    private static void submit(BuiltBuffer buffer) {
        RenderSystem.assertOnRenderThread();
        var program = RenderSystem.getShader();
        if (program == null) return;
        var client = MinecraftClient.getInstance();
        var params = buffer.getDrawParameters();
        var format = params.format();
        var mesh = streams.computeIfAbsent(format, DrawHooks::stream);
        var sorted = buffer.getSortedBuffer();
        Indexing indexing = sorted != null ? Indexing.SORTED : switch (params.mode()) {
            case QUADS -> Indexing.QUADS;
            case LINES -> Indexing.LINES;
            default -> Indexing.NONE;
        };
        Runnable issue = () -> mesh.draw(buffer.getBuffer(), params.mode().glMode, params.indexCount(),
                indexing, sorted, params.indexType().glType);
        var view = RenderSystem.getModelViewMatrix();
        var projection = RenderSystem.getProjectionMatrix();
        var loader = client.getShaderLoader();
        if (format == VertexFormats.POSITION_COLOR && (program == loader.getOrCreateProgram(ShaderProgramKeys.POSITION_COLOR)
                || program == loader.getOrCreateProgram(ShaderProgramKeys.RENDERTYPE_GUI))) {
            if (solid == null) solid = new EffectMaterial(false);
            solid.render(view, projection, RenderSystem.getShaderColor(), 0, issue);
        } else if (format == VertexFormats.POSITION_TEXTURE_COLOR && program == loader.getOrCreateProgram(ShaderProgramKeys.POSITION_TEX_COLOR)) {
            if (textured == null) textured = new EffectMaterial(true);
            textured.render(view, projection, RenderSystem.getShaderColor(), RenderSystem.getShaderTexture(0), issue);
        } else {
            // Keep the uniforms set by FXK's MSDF, blur, ESP and other custom materials,
            // and the game's light map, overlay and fog for entity layers.
            program.initializeUniforms(params.mode(), view, projection, client.getWindow());
            program.bind();
            try {
                issue.run();
            } finally {
                program.unbind();
            }
        }
    }

    /** Preserve batching and translucency sorting, with a distinct key for FXK-owned vertices. */
    private static final class Layer extends RenderLayer {
        private final RenderLayer source;

        Layer(RenderLayer source) {
            super("fxkorbit", source.getVertexFormat(), source.getDrawMode(), source.getExpectedBufferSize(),
                    source.hasCrumbling(), source.isTranslucent(), source::startDrawing, source::endDrawing);
            this.source = source;
        }

        @Override public boolean isOutline() { return source.isOutline(); }
        @Override public Optional<RenderLayer> getAffectedOutline() {
            return source.getAffectedOutline().map(DrawHooks::layer);
        }

        @Override public void draw(BuiltBuffer buffer) {
            if (fallback) {
                source.draw(buffer);
                return;
            }
            startDrawing();
            try {
                DrawHooks.draw(buffer);
            } finally {
                endDrawing();
            }
        }
    }

    static RenderLayer layer(RenderLayer source) {
        if (source instanceof Layer || fallback) return source;
        var ref = layers.get(source);
        var value = ref == null ? null : ref.get();
        if (value == null) {
            value = new Layer(source);
            layers.put(source, new WeakReference<>(value));
        }
        return value;
    }

    public static VertexConsumer buffer(VertexConsumerProvider provider, RenderLayer original) {
        // Custom consumers (notably Glow's bounds collector) inspect the original layer.
        // Glow's own final getBuffer call is independently routed by the indexer.
        if (provider instanceof VertexConsumerProvider.Immediate || provider instanceof OutlineVertexConsumerProvider) {
            return provider.getBuffer(layer(original));
        }
        return provider.getBuffer(original);
    }

    private static VertexConsumerProvider routed(VertexConsumerProvider provider) {
        if (fallback || !(provider instanceof VertexConsumerProvider.Immediate || provider instanceof OutlineVertexConsumerProvider)) {
            return provider;
        }
        // Vanilla keeps glint buffers open while streaming the base model. The shared
        // provider needs the exact keys for these four dedicated allocators.
        return source -> provider.getBuffer(ItemBatch.isGlint(source) ? source : layer(source));
    }

    public static void entity(EntityRenderDispatcher dispatcher, Entity entity, double x, double y, double z,
                              float delta, MatrixStack matrices, VertexConsumerProvider provider, int light) {
        dispatcher.render(entity, x, y, z, delta, matrices, routed(provider), light);
    }

    public static int text(TextRenderer font, String text, float x, float y, int color, boolean shadow, Matrix4f matrix,
                           VertexConsumerProvider provider, TextRenderer.TextLayerType type, int background, int light) {
        return font.draw(text, x, y, color, shadow, matrix, routed(provider), type, background, light);
    }

    public static int text(TextRenderer font, Text text, float x, float y, int color, boolean shadow, Matrix4f matrix,
                           VertexConsumerProvider provider, TextRenderer.TextLayerType type, int background, int light) {
        return font.draw(text, x, y, color, shadow, matrix, routed(provider), type, background, light);
    }

    public static int text(DrawContext ctx, TextRenderer font, String text, int x, int y, int color, boolean shadow) {
        if (text == null) return 0;
        if (fallback || !(ctx instanceof GuiAccess access)) return ctx.drawText(font, text, x, y, color, shadow);
        return text(font, text, x, y, color, shadow, ctx.getMatrices().peek().getPositionMatrix(),
                access.fxkorbit$consumers(), TextRenderer.TextLayerType.NORMAL, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
    }

    public static void centered(DrawContext ctx, TextRenderer font, Text text, int x, int y, int color) {
        if (fallback || !(ctx instanceof GuiAccess access)) {
            ctx.drawCenteredTextWithShadow(font, text, x, y, color);
            return;
        }
        var ordered = text.asOrderedText();
        font.draw(ordered, x - font.getWidth(ordered) / 2, y, color, true, ctx.getMatrices().peek().getPositionMatrix(),
                routed(access.fxkorbit$consumers()), TextRenderer.TextLayerType.NORMAL, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
    }

    public static void item(DrawContext ctx, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) return;
        if (fallback) { ctx.drawItem(stack, x, y); return; }
        if (items == null) items = new ItemBatch();
        items.begin(ctx).drawItem(stack, x, y);
        items.draw();
    }

    public static void overlay(DrawContext ctx, TextRenderer font, ItemStack stack, int x, int y, String count) {
        if (stack.isEmpty()) return;
        if (fallback) { ctx.drawStackOverlay(font, stack, x, y, count); return; }
        if (items == null) items = new ItemBatch();
        items.begin(ctx).drawStackOverlay(font, stack, x, y, count);
        items.draw();
    }

    public static void flush(VertexConsumerProvider.Immediate provider, RenderLayer original) {
        var ref = layers.get(original);
        var wrapped = ref == null ? null : ref.get();
        if (wrapped != null) provider.draw(wrapped);
        provider.draw(original);
    }

    public static void fill(DrawContext ctx, int x, int y, int x2, int y2, int color) {
        gradient(ctx, Math.min(x, x2), Math.min(y, y2), Math.max(x, x2), Math.max(y, y2), color, color);
    }

    public static void gradient(DrawContext ctx, int x, int y, int x2, int y2, int top, int bottom) {
        if (fallback || !(ctx instanceof GuiAccess access)) {
            ctx.fillGradient(x, y, x2, y2, top, bottom);
            return;
        }
        var matrix = ctx.getMatrices().peek().getPositionMatrix();
        var batch = access.fxkorbit$consumers().getBuffer(layer(RenderLayer.getGui()));
        batch.vertex(matrix, x, y, 0).color(top);
        batch.vertex(matrix, x, y2, 0).color(bottom);
        batch.vertex(matrix, x2, y2, 0).color(bottom);
        batch.vertex(matrix, x2, y, 0).color(top);
    }

    public static void border(DrawContext ctx, int x, int y, int w, int h, int color) {
        fill(ctx, x, y, x + w, y + 1, color);
        fill(ctx, x, y + h - 1, x + w, y + h, color);
        fill(ctx, x, y + 1, x + 1, y + h - 1, color);
        fill(ctx, x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    public static void texture(DrawContext ctx, Function<Identifier, RenderLayer> layers, Identifier image,
                               int x, int y, float u, float v, int w, int h, int tw, int th, int color) {
        if (fallback || !(ctx instanceof GuiAccess access)) {
            ctx.drawTexture(layers, image, x, y, u, v, w, h, tw, th, color);
            return;
        }
        image(ctx, access, layers.apply(image), x, y, w, h, u/tw, v/th, (u+w)/tw, (v+h)/th, color);
    }

    public static void texture(DrawContext ctx, Function<Identifier, RenderLayer> layers, Identifier image,
                               int x, int y, float u, float v, int w, int h, int rw, int rh, int tw, int th) {
        if (fallback || !(ctx instanceof GuiAccess access)) {
            ctx.drawTexture(layers, image, x, y, u, v, w, h, rw, rh, tw, th);
            return;
        }
        image(ctx, access, layers.apply(image), x, y, w, h, u/tw, v/th, (u+rw)/tw, (v+rh)/th, -1);
    }

    public static void sprite(DrawContext ctx, Function<Identifier, RenderLayer> layers, Sprite sprite,
                              int x, int y, int w, int h, int color) {
        if (w == 0 || h == 0) return;
        if (fallback || !(ctx instanceof GuiAccess access)) {
            ctx.drawSpriteStretched(layers, sprite, x, y, w, h, color);
            return;
        }
        image(ctx, access, layers.apply(sprite.getAtlasId()), x, y, w, h,
                sprite.getMinU(), sprite.getMinV(), sprite.getMaxU(), sprite.getMaxV(), color);
    }

    private static void image(DrawContext ctx, GuiAccess access, RenderLayer source, int x, int y, int w, int h,
                              float u, float v, float u2, float v2, int tint) {
        var matrix = ctx.getMatrices().peek().getPositionMatrix();
        var batch = access.fxkorbit$consumers().getBuffer(layer(source));
        batch.vertex(matrix, x, y, 0).texture(u, v).color(tint);
        batch.vertex(matrix, x, y+h, 0).texture(u, v2).color(tint);
        batch.vertex(matrix, x+w, y+h, 0).texture(u2, v2).color(tint);
        batch.vertex(matrix, x+w, y, 0).texture(u2, v).color(tint);
    }

    public static void shutdown() {
        if (effects != null) effects.close();
        effects = null;
        if (items != null) items.close();
        items = null;
        streams.values().forEach(MeshStream::close);
        streams.clear();
        layers.clear();
        if (solid != null) solid.close();
        if (textured != null) textured.close();
        solid = textured = null;
    }
}
