package com.fxk.sync.fxk.mixin;

import com.fxk.clickgui.cosmetics.client.render.CosmeticsFeatureRenderer;
import com.fxk.sync.fxk.FxkBridge;
import com.fxk.sync.fxk.RemoteRenderContext;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While FXKVisual renders a remote player's cosmetics, swap the cosmetics config it reads to the
 * synced profile of that player.
 */
@Mixin(value = CosmeticsFeatureRenderer.class, remap = false)
public abstract class CosmeticsFeatureRendererMixin {
    @Inject(method = "render", at = @At("HEAD"), remap = false)
    private void fxksync$enterRender(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                     PlayerEntityRenderState state, float limbAngle, float limbDistance, CallbackInfo ci) {
        try {
            RemoteRenderContext.setCosmetics(FxkBridge.resolveRemote(state));
        } catch (Throwable ignored) {
            RemoteRenderContext.clearCosmetics();
        }
    }

    @Inject(method = "render", at = @At("RETURN"), remap = false)
    private void fxksync$exitRender(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                    PlayerEntityRenderState state, float limbAngle, float limbDistance, CallbackInfo ci) {
        RemoteRenderContext.clearCosmetics();
    }
}
