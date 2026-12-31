package com.fxk.orbit.mixin;

import com.fxk.orbit.effects.SkyView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="com.fxk.clickgui.worldtweaks.sky.SkyTextures",remap=false)
abstract class SkyTexturesMixin {
    @Inject(method="startAsync",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$deferGeneration(CallbackInfo ci){if(SkyView.usable())ci.cancel();}
}
