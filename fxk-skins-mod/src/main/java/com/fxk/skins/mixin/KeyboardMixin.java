package com.fxk.skins.mixin;

import com.fxk.skins.FxkSkinsClient;
import net.minecraft.client.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While FXKVisual's ClickGUI (a Screen) is open, vanilla does not deliver key bindings,
 * so we catch our menu key at the raw keyboard callback and open FXK Skins on top of it.
 */
@Mixin(Keyboard.class)
public abstract class KeyboardMixin {
    @Inject(method = "onKey(JIIII)V", at = @At("HEAD"), cancellable = true)
    private void fxkskins$rawKey(long window, int key, int scancode, int action, int modifiers, CallbackInfo ci) {
        try {
            if (FxkSkinsClient.handleRawKey(window, key, scancode, action)) {
                ci.cancel();
            }
        } catch (Throwable ignored) {
        }
    }
}
