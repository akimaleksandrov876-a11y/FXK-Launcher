package com.fxk.skins.mixin;

import com.fxk.skins.SkinsRegistry;
import com.fxk.skins.TintUtil;
import net.minecraft.client.color.world.BiomeColors;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BiomeColors.class)
public abstract class BiomeColorsMixin {
    @Inject(method = "getGrassColor", at = @At("RETURN"), cancellable = true)
    private static void fxkskins$grass(BlockRenderView world, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        try {
            SkinsRegistry.Option opt = SkinsRegistry.activePreset("grass");
            if (opt == null || opt.color == 0) return;
            int orig = cir.getReturnValue();
            int out = TintUtil.lerpColor(0.72F, orig, opt.color);
            if (out != orig) cir.setReturnValue(out);
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "getFoliageColor", at = @At("RETURN"), cancellable = true)
    private static void fxkskins$foliage(BlockRenderView world, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        try {
            SkinsRegistry.Option opt = SkinsRegistry.activePreset("grass");
            if (opt == null || opt.color == 0) return;
            int orig = cir.getReturnValue();
            int out = TintUtil.lerpColor(0.62F, orig, opt.color);
            if (out != orig) cir.setReturnValue(out);
        } catch (Throwable ignored) {
        }
    }
}
