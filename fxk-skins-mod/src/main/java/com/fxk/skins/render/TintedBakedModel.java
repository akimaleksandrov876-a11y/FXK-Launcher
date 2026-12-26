package com.fxk.skins.render;

import net.minecraft.block.BlockState;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.json.ModelTransformation;
import net.minecraft.client.texture.Sprite;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Wraps any BakedModel and forces every quad to use tint index 0,
 * so the item recolour themes can tint the whole model through layer tints.
 */
public final class TintedBakedModel implements BakedModel {
    private final BakedModel delegate;
    private final int color;

    public TintedBakedModel(BakedModel delegate, int color) {
        this.delegate = delegate;
        this.color = color;
    }

    public BakedModel getDelegate() {
        return delegate;
    }

    public int getColor() {
        return color;
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction face, Random random) {
        if (state != null) {
            return delegate.getQuads(state, face, random);
        }
        List<BakedQuad> source = delegate.getQuads(null, face, random);
        if (source == null || source.isEmpty()) return source == null ? Collections.emptyList() : source;
        List<BakedQuad> out = new ArrayList<>(source.size());
        for (BakedQuad q : source) {
            out.add(new BakedQuad(q.getVertexData(), 0, q.getFace(), q.getSprite(), q.hasShade(), q.getLightEmission()));
        }
        return out;
    }

    @Override
    public boolean useAmbientOcclusion() {
        return delegate.useAmbientOcclusion();
    }

    @Override
    public boolean hasDepth() {
        return delegate.hasDepth();
    }

    @Override
    public boolean isSideLit() {
        return delegate.isSideLit();
    }

    @Override
    public Sprite getParticleSprite() {
        return delegate.getParticleSprite();
    }

    @Override
    public ModelTransformation getTransformation() {
        return delegate.getTransformation();
    }
}
