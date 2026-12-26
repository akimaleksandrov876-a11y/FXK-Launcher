package com.fxk.skins.mixin;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.item.model.special.SpecialModelRenderer;
import net.minecraft.client.render.model.BakedModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.render.item.ItemRenderState$LayerRenderState")
public interface LayerRenderStateAccessor {
    @Accessor("model")
    BakedModel fxkskins$getModel();

    @Accessor("model")
    void fxkskins$setModel(BakedModel model);

    @Accessor("renderLayer")
    RenderLayer fxkskins$getRenderLayer();

    @Accessor("renderLayer")
    void fxkskins$setRenderLayer(RenderLayer renderLayer);

    @Accessor("specialModelType")
    SpecialModelRenderer<?> fxkskins$getSpecialModelType();

    @Accessor("specialModelType")
    void fxkskins$setSpecialModelType(SpecialModelRenderer<?> renderer);
}
