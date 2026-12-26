package com.fxk.skins.mixin;

import com.fxk.skins.SkinsRegistry;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BackgroundRenderer.class)
public abstract class BackgroundRendererMixin {
    @Inject(method = "getFogColor", at = @At("RETURN"))
    private static void fxkskins$fogColor(Camera camera, float tickDelta, ClientWorld world, int i, float f,
                                          CallbackInfoReturnable<Vector4f> cir) {
        try {
            if (camera == null || world == null) return;
            if (camera.getSubmersionType() != CameraSubmersionType.NONE) return;
            SkinsRegistry.Option opt = SkinsRegistry.activePreset("sky");
            if (opt == null || opt.style == null) return;
            Vector4f v = cir.getReturnValue();
            if (v == null) return;
            float c = MathHelper.cos(world.getSkyAngle(tickDelta) * ((float) Math.PI * 2F));
            float day = MathHelper.clamp(c * 2.0F + 0.5F, 0.0F, 1.0F);
            float mix = 0.18F + 0.42F * day;
            int target = opt.color2;
            v.x = MathHelper.lerp(mix, v.x, ((target >> 16) & 0xFF) / 255.0F);
            v.y = MathHelper.lerp(mix, v.y, ((target >> 8) & 0xFF) / 255.0F);
            v.z = MathHelper.lerp(mix, v.z, (target & 0xFF) / 255.0F);
        } catch (Throwable ignored) {
        }
    }
}
