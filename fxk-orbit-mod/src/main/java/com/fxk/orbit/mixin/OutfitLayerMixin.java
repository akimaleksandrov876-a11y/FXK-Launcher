package com.fxk.orbit.mixin;

import com.fxk.orbit.look.Outfit;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="com.fxk.clickgui.cosmetics.client.render.CosmeticsFeatureRenderer",remap=false)
abstract class OutfitLayerMixin {
    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private void fxkorbit$outfit(MatrixStack matrices,VertexConsumerProvider consumers,int light,
                                 PlayerEntityRenderState state,float angle,float distance,CallbackInfo ci){
        if(Outfit.replaceOriginal())ci.cancel();
    }
}
