package com.fxk.orbit.mixin;

import com.fxk.orbit.weather.WeatherScene;
import net.minecraft.client.color.world.BiomeColors;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BiomeColors.class)
abstract class SeasonMixin {
    @Inject(method="getFoliageColor",at=@At("RETURN"),cancellable=true)
    private static void fxkorbit$leaves(BlockRenderView world, BlockPos pos, CallbackInfoReturnable<Integer> ci) {
        if (WeatherScene.autumn()) ci.setReturnValue(WeatherScene.leaves(pos));
    }
}
