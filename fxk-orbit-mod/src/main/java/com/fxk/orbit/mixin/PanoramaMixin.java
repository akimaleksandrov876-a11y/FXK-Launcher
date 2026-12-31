package com.fxk.orbit.mixin;

import com.fxk.orbit.effects.SkyView;
import net.minecraft.client.render.BufferBuilderStorage;
import net.minecraft.client.render.Fog;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="com.fxk.clickgui.sky.CustomSkyRenderer",remap=false)
abstract class PanoramaMixin {
    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private static void fxkorbit$panorama(BufferBuilderStorage storage,Fog fog,CallbackInfo ci){
        if(SkyView.render(storage.getEntityVertexConsumers(),null))ci.cancel();
    }
}
