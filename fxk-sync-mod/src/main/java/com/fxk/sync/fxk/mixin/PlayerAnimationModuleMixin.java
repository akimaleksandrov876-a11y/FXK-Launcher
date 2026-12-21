package com.fxk.sync.fxk.mixin;

import com.fxk.clickgui.PlayerAnimationModule;
import com.fxk.sync.fxk.FxkBridge;
import com.fxk.sync.fxk.RemoteProfile;
import com.fxk.sync.fxk.RemoteRenderContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets FXKVisual's player animations play for synced remote players. shouldAnimate() is extended
 * to accept remote profiles, and mode()/speed() read the remote values while a remote player is
 * being animated.
 */
@Mixin(value = PlayerAnimationModule.class, remap = false)
public abstract class PlayerAnimationModuleMixin {
    @Inject(method = "shouldAnimate", at = @At("HEAD"), cancellable = true, remap = false)
    private static void fxksync$shouldAnimate(PlayerEntityRenderState state, CallbackInfoReturnable<Boolean> cir) {
        if (state == null) return;
        try {
            RemoteProfile profile = FxkBridge.resolveRemote(state);
            if (profile != null) {
                cir.setReturnValue(FxkBridge.canAnimateRemote(state, profile));
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "mode", at = @At("HEAD"), cancellable = true, remap = false)
    private static void fxksync$mode(CallbackInfoReturnable<String> cir) {
        try {
            RemoteProfile profile = RemoteRenderContext.animation();
            if (profile != null) {
                cir.setReturnValue(profile.animMode);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "speed", at = @At("HEAD"), cancellable = true, remap = false)
    private static void fxksync$speed(CallbackInfoReturnable<Double> cir) {
        try {
            RemoteProfile profile = RemoteRenderContext.animation();
            if (profile != null) {
                cir.setReturnValue(profile.animSpeed);
            }
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "animateModel", at = @At("HEAD"), remap = false)
    private static void fxksync$enterModel(PlayerEntityModel model, PlayerEntityRenderState state, CallbackInfo ci) {
        try {
            RemoteRenderContext.setAnimation(FxkBridge.resolveRemote(state));
        } catch (Throwable ignored) {
            RemoteRenderContext.clearAnimation();
        }
    }

    @Inject(method = "animateModel", at = @At("RETURN"), remap = false)
    private static void fxksync$exitModel(PlayerEntityModel model, PlayerEntityRenderState state, CallbackInfo ci) {
        RemoteRenderContext.clearAnimation();
    }

    @Inject(method = "animateBody", at = @At("HEAD"), remap = false)
    private static void fxksync$enterBody(MatrixStack matrices, PlayerEntityRenderState state, CallbackInfo ci) {
        try {
            RemoteRenderContext.setAnimation(FxkBridge.resolveRemote(state));
        } catch (Throwable ignored) {
            RemoteRenderContext.clearAnimation();
        }
    }

    @Inject(method = "animateBody", at = @At("RETURN"), remap = false)
    private static void fxksync$exitBody(MatrixStack matrices, PlayerEntityRenderState state, CallbackInfo ci) {
        RemoteRenderContext.clearAnimation();
    }
}
