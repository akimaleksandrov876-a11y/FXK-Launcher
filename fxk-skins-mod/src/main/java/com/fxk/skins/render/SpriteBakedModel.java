package com.fxk.skins.render;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.json.ModelTransformation;
import net.minecraft.client.texture.Sprite;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;

import java.util.Collections;
import java.util.List;

/**
 * A flat 16x16 generated-item-style baked model that samples a standalone (non-atlas) texture.
 * Vertex layout matches vanilla BakedQuad vertex data: 8 ints per vertex
 * [x, y, z, color, u, v, 0, 0].
 */
public final class SpriteBakedModel implements BakedModel {
    private static final float FRONT_Z = 7.5f / 16.0f;
    private static final float BACK_Z = 8.5f / 16.0f;

    private final Identifier texture;
    private final ModelTransformation transformation;
    private final List<BakedQuad> quads;
    private final List<BakedQuad> empty = Collections.emptyList();

    public SpriteBakedModel(Identifier texture, ModelTransformation transformation) {
        this.texture = texture;
        this.transformation = transformation;
        this.quads = buildQuads();
    }

    public Identifier getTexture() {
        return texture;
    }

    private static int[] putVertex(int[] data, int vertex, float x, float y, float z, float u, float v) {
        int o = vertex * 8;
        data[o] = Float.floatToRawIntBits(x);
        data[o + 1] = Float.floatToRawIntBits(y);
        data[o + 2] = Float.floatToRawIntBits(z);
        data[o + 3] = -1;
        data[o + 4] = Float.floatToRawIntBits(u);
        data[o + 5] = Float.floatToRawIntBits(v);
        data[o + 6] = 0;
        data[o + 7] = 0;
        return data;
    }

    private static BakedQuad buildFront(Sprite sprite) {
        int[] data = new int[32];
        // NORTH face corners (vanilla CubeFace.NORTH order): (maxX,maxY) (maxX,minY) (minX,minY) (minX,maxY)
        putVertex(data, 0, 1f, 1f, FRONT_Z, 0f, 0f);
        putVertex(data, 1, 1f, 0f, FRONT_Z, 0f, 1f);
        putVertex(data, 2, 0f, 0f, FRONT_Z, 1f, 1f);
        putVertex(data, 3, 0f, 1f, FRONT_Z, 1f, 0f);
        return new BakedQuad(data, 0, Direction.NORTH, sprite, true, 0);
    }

    private static BakedQuad buildBack(Sprite sprite) {
        int[] data = new int[32];
        // SOUTH face corners: (minX,maxY) (minX,minY) (maxX,minY) (maxX,maxY)
        putVertex(data, 0, 0f, 1f, BACK_Z, 0f, 0f);
        putVertex(data, 1, 0f, 0f, BACK_Z, 0f, 1f);
        putVertex(data, 2, 1f, 0f, BACK_Z, 1f, 1f);
        putVertex(data, 3, 1f, 1f, BACK_Z, 1f, 0f);
        return new BakedQuad(data, 0, Direction.SOUTH, sprite, true, 0);
    }

    private List<BakedQuad> buildQuads() {
        Sprite sprite = particleSprite();
        return java.util.Arrays.asList(buildFront(sprite), buildBack(sprite));
    }

    public static Sprite particleSprite() {
        try {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.getBlockRenderManager() != null
                    && client.getBlockRenderManager().getModels() != null) {
                return client.getBlockRenderManager().getModels().getModelParticleSprite(Blocks.STONE.getDefaultState());
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @Override
    public List<BakedQuad> getQuads(net.minecraft.block.BlockState state, Direction face, Random random) {
        if (face == null) return quads;
        return empty;
    }

    @Override
    public boolean useAmbientOcclusion() {
        return false;
    }

    @Override
    public boolean hasDepth() {
        return false;
    }

    @Override
    public boolean isSideLit() {
        return false;
    }

    @Override
    public Sprite getParticleSprite() {
        return particleSprite();
    }

    @Override
    public ModelTransformation getTransformation() {
        return transformation;
    }
}
