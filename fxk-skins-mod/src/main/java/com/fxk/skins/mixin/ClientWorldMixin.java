package com.fxk.skins.mixin;

import com.fxk.skins.SkinsRegistry;
import com.fxk.skins.TintUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientWorld.class)
public abstract class ClientWorldMixin {
    private static float fxkskins$dayFactor(ClientWorld world, float tickDelta) {
        float c = MathHelper.cos(world.getSkyAngle(tickDelta) * ((float) Math.PI * 2F));
        return MathHelper.clamp(c * 2.0F + 0.5F, 0.0F, 1.0F);
    }

    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void fxkskins$skyColor(Vec3d cameraPos, float tickDelta, CallbackInfoReturnable<Integer> cir) {
        try {
            SkinsRegistry.Option opt = SkinsRegistry.activePreset("sky");
            if (opt == null || opt.style == null) return;
            int orig = cir.getReturnValue();
            float day = fxkskins$dayFactor((ClientWorld) (Object) this, tickDelta);
            float f = 0.40F + 0.60F * day;
            int out = TintUtil.lerpColor(f, orig, opt.color);
            if (out != orig) cir.setReturnValue(out);
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "getCloudsColor", at = @At("RETURN"), cancellable = true)
    private void fxkskins$cloudColor(float tickDelta, CallbackInfoReturnable<Integer> cir) {
        try {
            SkinsRegistry.Option opt = SkinsRegistry.activePreset("sky");
            if (opt == null || opt.style == null) return;
            int orig = cir.getReturnValue();
            float day = fxkskins$dayFactor((ClientWorld) (Object) this, tickDelta);
            float f = 0.35F + 0.55F * day;
            int out = TintUtil.lerpColor(f, orig, opt.color3);
            if (out != orig) cir.setReturnValue(out);
        } catch (Throwable ignored) {
        }
    }
}
