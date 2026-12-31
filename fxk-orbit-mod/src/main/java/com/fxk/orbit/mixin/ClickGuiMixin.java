package com.fxk.orbit.mixin;

import com.fxk.orbit.bridge.ScreenSession;
import com.fxk.orbit.ui.Menu;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Both FXKVisual screen implementations ship with intermediary method names. */
@Pseudo
@Mixin(targets = {"com.fxk.clickgui.FXKCardClickGuiScreen", "com.fxk.clickgui.FXKClickGui2Screen"}, remap = false)
abstract class ClickGuiMixin {
    @Unique private ScreenSession fxkorbit$session;

    @Inject(method = "method_25394", at = @At("HEAD"), cancellable = true)
    private void fxkorbit$render(DrawContext ctx, int x, int y, float delta, CallbackInfo ci) {
        if (fxkorbit$session == null) fxkorbit$session = new ScreenSession((Screen)(Object)this);
        if (fxkorbit$session.draw(ctx, x, y)) ci.cancel();
    }

    @Inject(method = "method_25402", at = @At("HEAD"), cancellable = true)
    private void fxkorbit$press(double x, double y, int button, CallbackInfoReturnable<Boolean> ci) {
        if (fxkorbit$session != null && fxkorbit$session.input(m -> m.press(x,y,button))) ci.setReturnValue(true);
    }

    @Inject(method = "method_25406", at = @At("HEAD"), cancellable = true)
    private void fxkorbit$release(double x, double y, int button, CallbackInfoReturnable<Boolean> ci) {
        if (fxkorbit$session != null && fxkorbit$session.input(m -> m.release(x,y,button))) ci.setReturnValue(true);
    }

    @Inject(method = "method_25403", at = @At("HEAD"), cancellable = true)
    private void fxkorbit$drag(double x, double y, int button, double dx, double dy, CallbackInfoReturnable<Boolean> ci) {
        if (fxkorbit$session != null && fxkorbit$session.input(m -> m.drag(x,y))) ci.setReturnValue(true);
    }

    @Inject(method = "method_25401", at = @At("HEAD"), cancellable = true)
    private void fxkorbit$scroll(double x, double y, double dx, double dy, CallbackInfoReturnable<Boolean> ci) {
        if (fxkorbit$session != null && fxkorbit$session.input(m -> m.wheel(x,y,dy))) ci.setReturnValue(true);
    }

    @Inject(method = "method_25404", at = @At("HEAD"), cancellable = true)
    private void fxkorbit$key(int key, int scan, int modifiers, CallbackInfoReturnable<Boolean> ci) {
        if (fxkorbit$session != null && fxkorbit$session.input(m -> m.key(key,modifiers))) ci.setReturnValue(true);
    }

    @Inject(method = "method_25400", at = @At("HEAD"), cancellable = true)
    private void fxkorbit$character(char ch, int modifiers, CallbackInfoReturnable<Boolean> ci) {
        if (fxkorbit$session != null && fxkorbit$session.input(m -> m.character(ch))) ci.setReturnValue(true);
    }

    @Inject(method = "method_25419", at = @At("HEAD"), cancellable = true)
    private void fxkorbit$close(CallbackInfo ci) {
        if (fxkorbit$session != null && fxkorbit$session.input(Menu::close)) ci.cancel();
    }
}
