package com.fxk.sync.fxk.mixin;

import com.fxk.clickgui.CosmeticsModule;
import com.fxk.clickgui.cosmetics.config.CosmeticsConfig;
import com.fxk.clickgui.module.Module;
import com.fxk.clickgui.module.ModuleCategory;
import com.fxk.sync.fxk.RemoteProfile;
import com.fxk.sync.fxk.RemoteRenderContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Redirects FXKVisual's private static config() to the remote profile while a remote player is
 * being rendered. Every CosmeticsModule getter goes through config(), so all of them (.enabled(),
 * wingMode(), headMode(), capeTexture(), scales...) automatically read the synced values.
 */
@Mixin(value = CosmeticsModule.class, remap = false)
public abstract class CosmeticsModuleMixin extends Module {
    protected CosmeticsModuleMixin(String name, String description, ModuleCategory category,
                                   BooleanSupplier enabledGetter, Consumer<Boolean> enabledSetter) {
        super(name, description, category, enabledGetter, enabledSetter);
    }

    @Inject(method = "config", at = @At("HEAD"), cancellable = true, remap = false)
    private static void fxksync$overrideConfig(CallbackInfoReturnable<CosmeticsConfig> cir) {
        try {
            RemoteProfile profile = RemoteRenderContext.cosmetics();
            if (profile != null && profile.cosmetics != null) {
                cir.setReturnValue(profile.cosmetics);
            }
        } catch (Throwable ignored) {
        }
    }
}
